package gwint;

import gwint.engine.Ability;
import gwint.engine.BattleRow;
import gwint.engine.CardChoice;
import gwint.engine.CardKind;
import gwint.engine.ChoiceRequest;
import gwint.engine.GameEngine;
import gwint.engine.GameState;
import gwint.engine.IllegalPlayException;
import gwint.engine.InstanceIdSource;
import gwint.engine.PlayComplete;
import gwint.engine.PlayOutcome;
import gwint.engine.PlayPending;
import gwint.engine.RowChoice;
import gwint.engine.RowModifiers;
import gwint.engine.RowPurpose;
import gwint.engine.SequentialIds;
import gwint.engine.SideState;
import gwint.engine.StrengthBreakdown;
import gwint.engine.StrengthCalculator;
import gwint.engine.WeatherType;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * Drives one complete match: pregame setup, mulligan, and up to three rounds.
 * Players are controlled through {@link PlayerController}, so the engine has
 * no dependency on the console or on Swing.
 */
public final class Match {

    public static final class PrebuiltSetup {
        public final Karta.Faction faction;
        public final DeckList deck;
        public final Leader leader;
        public PrebuiltSetup(Karta.Faction faction, DeckList deck, Leader leader) {
            this.faction = faction; this.deck = deck; this.leader = leader;
        }
    }

    private final CardCatalog catalog;
    private final LeaderCatalog leaders;
    private final Random random;
    private final PrintStream out;
    private final Player[] players;
    private final MatchListener listener;
    private final InstanceIdSource ids;
    private final GameState state;
    private final GameEngine engine;
    private final PrebuiltSetup[] prebuilt;

    private int round = 1;
    private Player turn;
    private boolean finished;
    private String result = "";
    private String lastActionDescription = "";

    public Match(CardCatalog catalog, LeaderCatalog leaders,
                 PlayerController playerOne, PlayerController playerTwo,
                 Random random, PrintStream out) {
        this(catalog, leaders, playerOne, playerTwo, random, out, null);
    }

    public Match(CardCatalog catalog, LeaderCatalog leaders,
                 PlayerController playerOne, PlayerController playerTwo,
                 Random random, PrintStream out, MatchListener listener) {
        this(catalog, leaders, playerOne, playerTwo, random, out, listener, null);
    }

    public Match(CardCatalog catalog, LeaderCatalog leaders,
                 PlayerController playerOne, PlayerController playerTwo,
                 Random random, PrintStream out, MatchListener listener,
                 PrebuiltSetup[] prebuilt) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.leaders = Objects.requireNonNull(leaders, "leaders");
        this.random = Objects.requireNonNull(random, "random");
        this.out = Objects.requireNonNull(out, "out");
        this.listener = listener;
        this.ids = new SequentialIds();
        this.players = new Player[]{
            new Player(playerOne.name(), playerOne, ids),
            new Player(playerTwo.name(), playerTwo, ids)
        };
        this.state = new GameState(players[0].side(), players[1].side(), catalog, ids);
        this.engine = new GameEngine(state);
        this.prebuilt = prebuilt;
        players[0].attach(state);
        players[1].attach(state);
    }

    public void play() {
        out.println("=== Gwent ===");
        for (Player p : players) {
            setup(p);
        }
        for (Player p : players) {
            dealAndMulligan(p);
        }
        out.println("\n=== Match begins ===");
        turn = players[0];
        while (!finished) {
            playRound();
        }
        out.println("\n" + result);
    }

    private void setup(Player player) {
        PlayerController controller = player.getController();
        PrebuiltSetup preset = prebuiltFor(player);
        Karta.Faction faction;
        DeckList deck;
        Leader leader;
        if (preset != null) {
            faction = preset.faction;
            deck = preset.deck;
            leader = preset.leader;
            // inform controller for UI state if it cares
            try { controller.chooseFaction(catalog); } catch (Exception ignored) {}
        } else {
            faction = controller.chooseFaction(catalog);
            deck = controller.buildDeck(catalog, faction);
            int attempts = 0;
            while (!deck.isValid() && attempts++ < 10) {
                out.println(player.getName() + " submitted an invalid deck: " + deck.validationErrors());
                deck = controller.buildDeck(catalog, faction);
            }
            if (!deck.isValid()) {
                throw new IllegalStateException("Cannot build a legal deck for " + player.getName());
            }
            leader = controller.chooseLeader(leaders, faction);
        }
        player.setLeader(leader);
        player.setDeck(deck.toInstances(random, ids));
        out.println(player.getName() + ": " + faction + ", leader "
                + player.getLeader().getName() + ", " + deck.size() + " cards");
    }

    private PrebuiltSetup prebuiltFor(Player player) {
        if (prebuilt == null) return null;
        if (player == players[0] && prebuilt.length > 0) return prebuilt[0];
        if (player == players[1] && prebuilt.length > 1) return prebuilt[1];
        return null;
    }

    private void dealAndMulligan(Player player) {
        player.draw(GameRules.HAND_SIZE);
        List<CardInstance> requested = player.getController()
                .chooseMulligan(new ArrayList<>(player.getHand()));
        List<CardInstance> exchange = new ArrayList<>();
        if (requested != null) {
            for (CardInstance card : requested) {
                if (card != null && player.getHand().contains(card) && !exchange.contains(card)) {
                    exchange.add(card);
                    if (exchange.size() == GameRules.MAX_MULLIGAN) {
                        break;
                    }
                }
            }
        }
        player.removeFromHand(exchange);
        player.returnToDeck(exchange, random);
        player.draw(exchange.size());
        out.println(player.getName() + " exchanged " + exchange.size() + " card(s) at the start");
        applyPassiveStartOfMatch(player);
    }

    private void applyPassiveStartOfMatch(Player player) {
        Leader leader = player.getLeader();
        if (leader == null || player.side().isLeaderAbilityCancelled()) {
            return;
        }
        if (leader.ability() == LeaderAbility.ST_FRANCESCA_DAISY_PASSIVE) {
            int drawn = player.draw(1);
            if (drawn > 0) {
                lastActionDescription = player.getName() + " draws 1 extra card (Daisy of the Valley).";
                out.println(lastActionDescription);
            }
        }
    }

    private void playRound() {
        out.println("\n--- Round " + round + " of " + GameRules.MAX_ROUNDS + " ---");
        while (!finished) {
            if (bothPassed()) {
                endRound();
                return;
            }
            render();
            if (turn.isPassed()) {
                out.println(turn.getName() + " has already passed, skipping turn.");
                turn = other(turn);
                continue;
            }
            Actions.Action action = turn.getController().chooseAction(this, turn);
            boolean consumesTurn = apply(action, turn);
            notifyEvent(MatchListener.Event.ACTION);
            if (finished) {
                return;
            }
            if (bothPassed()) {
                endRound();
                return;
            }
            if (consumesTurn) {
                turn = other(turn);
            }
        }
    }

    private boolean apply(Actions.Action action, Player player) {
        if (action instanceof Actions.Play play) {
            List<CardInstance> hand = player.getHand();
            if (play.handIndex < 0 || play.handIndex >= hand.size()) {
                lastActionDescription = "Invalid card index - " + player.getName()
                        + " keeps the turn.";
                out.println(lastActionDescription);
                return false;
            }
            CardInstance card = hand.get(play.handIndex);
            PlayEffects effects = new PlayEffects(player);
            try {
                resolve(engine.playFromHand(player.side(), card), player);
            } catch (IllegalPlayException | IllegalArgumentException e) {
                lastActionDescription = "Cannot play " + card.card().getName() + ": "
                        + e.getMessage() + " - " + player.getName() + " keeps the turn.";
                out.println(lastActionDescription);
                return false;
            }
            lastActionDescription = player.getName() + " plays " + card.card().getName()
                    + " (" + engine.effectiveStrength(card) + ")" + effects.describe(card);
            out.println(lastActionDescription);
            return true;
        }
        if (action instanceof Actions.Pass) {
            player.setPassed(true);
            lastActionDescription = player.getName() + " passes.";
            out.println(lastActionDescription);
            return true;
        }
        if (action instanceof Actions.Leader) {
            Leader leader = player.getLeader();
            if (leader == null) {
                lastActionDescription = "No leader selected.";
                out.println(lastActionDescription);
                return false;
            }
            if (!leader.isActive()) {
                lastActionDescription = leader.getName() + " is passive and cannot be activated manually.";
                out.println(lastActionDescription);
                return false;
            }
            if (player.side().isLeaderAbilityCancelled()) {
                lastActionDescription = leader.getName() + "'s ability was cancelled.";
                out.println(lastActionDescription);
                return false;
            }
            if (player.isLeaderUsed()) {
                lastActionDescription = "Leader ability already used.";
                out.println(lastActionDescription);
                return false;
            }
            String result = useLeaderAbility(player);
            if (result != null) {
                player.useLeader();
                lastActionDescription = player.getName() + " uses leader " + leader.getName() + ": " + result;
            } else {
                lastActionDescription = "Leader ability had no valid target.";
            }
            out.println(lastActionDescription);
            return false;
        }
        lastActionDescription = "Unknown action from " + player.getName() + "; passing.";
        out.println(lastActionDescription);
        player.setPassed(true);
        return true;
    }

    private final class PlayEffects {

        private final SideState actor;
        private final SideState opponent;
        private final Set<Integer> actorBoard;
        private final Set<Integer> opponentBoard;
        private final int actorHand;
        private final int actorDiscard;
        private final int totalDiscard;
        private final Set<WeatherType> weather;
        private final Set<Integer> transformed;

        private PlayEffects(Player player) {
            actor = player.side();
            opponent = other(player).side();
            actorBoard = uids(actor.allUnits());
            opponentBoard = uids(opponent.allUnits());
            actorHand = actor.hand().size();
            actorDiscard = actor.discard().size();
            totalDiscard = actorDiscard + opponent.discard().size();
            weather = EnumSet.noneOf(WeatherType.class);
            weather.addAll(state.weather());
            transformed = transformedUids();
        }

        private String describe(CardInstance card) {
            StringBuilder sb = new StringBuilder();
            Set<Ability> abilities = card.definition().abilities();
            List<CardInstance> actorUnits = actor.allUnits();
            List<CardInstance> opponentUnits = opponent.allUnits();
            int placed = StrengthCalculator.isUnitLike(card) ? 1 : 0;
            int boardLoss = actorBoard.size() + opponentBoard.size() + placed
                    - actorUnits.size() - opponentUnits.size();
            int spentCardDiscard = placed == 0 ? 1 : 0;
            int destroyed = Math.max(boardLoss,
                    actor.discard().size() + opponent.discard().size() - totalDiscard - spentCardDiscard);

            if (abilities.contains(Ability.SPY) && actor.hand().size() > actorHand
                    && uids(opponentUnits).contains(card.uid())) {
                sb.append(" [Spy: drew cards, placed on opponent board]");
            }
            if (abilities.contains(Ability.CLEAR_WEATHER) && !weather.isEmpty()
                    && state.weather().isEmpty()) {
                sb.append(" [weather cleared]");
            }
            for (Ability ability : abilities) {
                for (WeatherType type : WeatherType.forAbility(ability)) {
                    if (state.weather().contains(type) && !weather.contains(type)) {
                        sb.append(" [").append(type.displayName()).append(']');
                    }
                }
            }
            String scorch = null;
            if (abilities.contains(Ability.SCORCH_GLOBAL)) {
                scorch = "Scorch: strongest non-hero units destroyed";
            } else if (abilities.contains(Ability.SCORCH_MELEE)) {
                scorch = "Scorch: strongest enemy Melee unit destroyed";
            } else if (abilities.contains(Ability.SCORCH_RANGED)) {
                scorch = "Scorch: strongest enemy Ranged unit destroyed";
            } else if (abilities.contains(Ability.SCORCH_SIEGE)) {
                scorch = "Scorch: strongest enemy Siege unit destroyed";
            }
            if (scorch != null && destroyed > 0) {
                sb.append(" [").append(scorch).append(']');
            }
            if (abilities.contains(Ability.MARDROEME) && transformedAny()) {
                sb.append(" [Mardroeme transforms Berserkers into Bears!]");
            }
            if (abilities.contains(Ability.COMMANDERS_HORN) && card.row() != null) {
                sb.append(" [Commander's Horn doubles ").append(UiTheme.rowName(card.row().toKarta())).append(" strength!]");
            }
            if (abilities.contains(Ability.MUSTER) && actorUnits.size() > actorBoard.size() + placed) {
                sb.append(" [Muster: matching cards summoned]");
            }
            if (abilities.contains(Ability.MEDIC) && actor.discard().size() < actorDiscard) {
                sb.append(" [Medic: unit revived]");
            }
            if (abilities.contains(Ability.DECOY) && containsAny(actorBoard, actor.hand())) {
                sb.append(" [Decoy: unit returned to hand]");
            }

            BattleRow row = card.row();
            SideState owner = row == null ? null : state.ownerOf(card);
            if (owner != null) {
                RowModifiers modifiers = engine.rowModifiers(owner, row);
                if (modifiers.hasEffects()) {
                    sb.append(" | ").append(row).append(": ").append(modifiers.describe());
                }
            }
            return sb.toString();
        }

        private boolean transformedAny() {
            for (int uid : transformedUids()) {
                if (!transformed.contains(uid)) {
                    return true;
                }
            }
            return false;
        }

        private Set<Integer> transformedUids() {
            Set<Integer> result = new HashSet<>();
            for (CardInstance unit : actor.allUnits()) {
                if (unit.isTransformed()) {
                    result.add(unit.uid());
                }
            }
            return result;
        }

        private static Set<Integer> uids(List<CardInstance> cards) {
            Set<Integer> result = new HashSet<>();
            for (CardInstance card : cards) {
                result.add(card.uid());
            }
            return result;
        }

        private static boolean containsAny(Set<Integer> candidateUids, List<CardInstance> cards) {
            for (CardInstance card : cards) {
                if (candidateUids.contains(card.uid())) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Drives every outstanding target prompt to completion. */
    private void resolve(PlayOutcome outcome, Player player) {
        while (outcome instanceof PlayPending pending) {
            Object answer = askChoice(pending.request(), player);
            outcome = pending.session().answer(answer);
        }
        if (!(outcome instanceof PlayComplete)) {
            throw new IllegalStateException("Play resolution did not complete");
        }
    }

    private Object askChoice(ChoiceRequest request, Player player) {
        PlayerController controller = player.getController();
        if (request instanceof RowChoice row) {
            return row.purpose() == RowPurpose.SPECIAL
                    ? controller.chooseSpecialRow(this, player, row.card(), row.options())
                    : controller.chooseRow(this, player, row.card(), row.options());
        }
        if (request instanceof CardChoice card) {
            if (card.purpose() == gwint.engine.CardPurpose.REVIVE
                    && state.hasPassive(LeaderAbility.NG_EMHYR_INVADER_PASSIVE)) {
                // Invader of the North: restore a randomly-chosen unit instead. Affects both players.
                List<CardInstance> options = card.options();
                return options.get(random.nextInt(options.size()));
            }
            return switch (card.purpose()) {
                case REVIVE -> controller.chooseRevival(this, player, card.options());
                case DECOY -> controller.chooseDecoyTarget(this, player, card.options());
                case LEADER_DECK_WEATHER -> controller.chooseLeaderDeckCard(this, player, card.options(), card.prompt());
                case LEADER_REVIVE_HAND -> controller.chooseLeaderDiscardCard(this, player, card.options(), card.prompt());
                case LEADER_STEAL_DISCARD -> controller.chooseLeaderDiscardCard(this, player, card.options(), card.prompt());
                case LEADER_DISCARD_HAND -> controller.chooseLeaderHandCard(this, player, card.options(), card.prompt());
                case LEADER_DRAW_DECK -> controller.chooseLeaderDeckCard(this, player, card.options(), card.prompt());
            };
        }
        throw new IllegalStateException("Unknown choice request: " + request);
    }

    private String useLeaderAbility(Player player) {
        Leader leader = player.getLeader();
        if (leader == null) {
            return null;
        }
        LeaderAbility ability = leader.ability();
        if (ability.isAnyWeatherFromDeck()) {
            return playWeatherFromDeck(player, null);
        }
        if (ability.deckWeatherType().isPresent()) {
            return playWeatherFromDeck(player, ability.deckWeatherType().get());
        }
        BattleRow hornRow = ability.hornRow();
        if (hornRow != null) {
            return useLeaderHorn(player, hornRow);
        }
        BattleRow scorchRow = ability.scorchRow();
        if (scorchRow != null) {
            return useLeaderScorchRow(player, scorchRow);
        }
        return switch (ability) {
            case NR_FOLTEST_CLEAR_WEATHER -> {
                int cleared = state.clearWeather();
                yield cleared > 0 ? "Cleared weather." : "No weather to clear.";
            }
            case NG_EMHYR_LOOK_3 -> lookAtOpponentHand(player);
            case NG_EMHYR_CANCEL_LEADER -> {
                other(player).side().cancelLeaderAbility();
                yield "Opponent leader ability cancelled.";
            }
            case NG_EMHYR_STEAL_DISCARD -> stealFromOpponentDiscard(player);
            case MO_EREDIN_REVIVE_DISCARD -> reviveOwnDiscardToHand(player);
            case MO_EREDIN_DISCARD2_DRAW1 -> discardTwoDrawOne(player);
            case ST_FRANCESCA_OPTIMIZE_AGILE -> optimizeAgileUnits(player);
            case SK_CRACH_RESTORE_GRAVEYARDS -> restoreGraveyards();
            default -> null;
        };
    }

    private String playWeatherFromDeck(Player player, WeatherType onlyType) {
        List<CardInstance> options = new ArrayList<>();
        for (CardInstance card : player.getDeck()) {
            if (card.card().getType() != Karta.Type.SPECIAL) {
                continue;
            }
            Set<WeatherType> types = weatherTypesOf(card);
            if (types.isEmpty()) {
                continue;
            }
            if (onlyType == null || types.contains(onlyType)) {
                options.add(card);
            }
        }
        if (options.isEmpty()) {
            return "No matching weather card in deck.";
        }
        CardInstance picked = player.getController().chooseLeaderDeckCard(this, player, options,
                "Choose a weather card from your deck to play instantly");
        if (picked == null || !options.contains(picked)) {
            picked = options.get(0);
        }
        if (!player.side().removeFromDeck(picked)) {
            return "Selected card is no longer in deck.";
        }
        state.addWeatherCard(picked, player.side());
        return "Played " + picked.card().getName() + " from deck.";
    }

    private static Set<WeatherType> weatherTypesOf(CardInstance card) {
        Set<WeatherType> out = EnumSet.noneOf(WeatherType.class);
        for (Ability a : card.definition().abilities()) {
            out.addAll(WeatherType.forAbility(a));
        }
        return out;
    }

    private String useLeaderHorn(Player player, BattleRow row) {
        if (state.activeSpecial(player.side(), row) != null
                && state.activeSpecial(player.side(), row).definition().has(Ability.COMMANDERS_HORN)) {
            return "Commander's Horn already present on " + UiTheme.rowName(row.toKarta()) + ".";
        }
        // mark as used by setting a virtual effect via side marker: easiest is to place no card but record in side.
        // We model leader horn as a row horn flag on SideState.
        player.side().setLeaderHornRow(row);
        return "Doubled " + UiTheme.rowName(row.toKarta()) + " row.";
    }

    private String useLeaderScorchRow(Player player, BattleRow row) {
        SideState enemy = other(player).side();
        int total = 0;
        for (CardInstance unit : enemy.units(row)) {
            if (StrengthCalculator.isUnitLike(unit)) {
                total += engine.effectiveStrength(unit);
            }
        }
        if (total < 10) {
            return "Enemy " + UiTheme.rowName(row.toKarta()) + " total is below 10.";
        }
        int max = -1;
        for (CardInstance unit : enemy.units(row)) {
            if (unit.definition().isHero() || !StrengthCalculator.isUnitLike(unit)) continue;
            max = Math.max(max, engine.effectiveStrength(unit));
        }
        if (max < 0) {
            return "No valid target.";
        }
        List<CardInstance> toKill = new ArrayList<>();
        for (CardInstance unit : enemy.units(row)) {
            if (unit.definition().isHero() || !StrengthCalculator.isUnitLike(unit)) continue;
            if (engine.effectiveStrength(unit) == max) toKill.add(unit);
        }
        for (CardInstance unit : toKill) {
            state.removeUnitToDiscard(enemy, unit, GameState.RemovalReason.SCORCH);
        }
        return "Destroyed " + toKill.size() + " strongest enemy unit(s) on " + UiTheme.rowName(row.toKarta()) + ".";
    }

    private String lookAtOpponentHand(Player player) {
        Player opp = other(player);
        List<CardInstance> hand = new ArrayList<>(opp.getHand());
        if (hand.isEmpty()) {
            return "Opponent hand is empty.";
        }
        java.util.Collections.shuffle(hand, random);
        List<CardInstance> reveal = hand.subList(0, Math.min(3, hand.size()));
        player.getController().revealCards(this, player, new ArrayList<>(reveal),
                "Opponent's hand (3 random cards)");
        return "Looked at " + reveal.size() + " random card(s) from opponent's hand.";
    }

    private String stealFromOpponentDiscard(Player player) {
        if (state.hasPassive(LeaderAbility.NG_EMHYR_INVADER_PASSIVE)) {
            // Invader of the North changes medic/restore-to-battlefield; stealing to hand is not affected.
        }
        SideState enemy = other(player).side();
        List<CardInstance> options = new ArrayList<>();
        for (CardInstance card : enemy.discard()) {
            if (card.definition().cardKind() == CardKind.UNIT && !card.definition().isHero()) {
                options.add(card);
            }
        }
        if (options.isEmpty()) {
            return "Opponent discard has no non-hero unit.";
        }
        CardInstance chosen = player.getController().chooseLeaderDiscardCard(this, player, options,
                "Choose a card from opponent's discard pile (to your hand)");
        if (chosen == null || !options.contains(chosen)) chosen = options.get(0);
        if (!enemy.removeFromDiscard(chosen)) return "Selected card not in discard.";
        player.side().addToHand(chosen);
        return "Took " + chosen.card().getName() + " from opponent's discard.";
    }

    private String reviveOwnDiscardToHand(Player player) {
        List<CardInstance> options = new ArrayList<>();
        for (CardInstance card : player.side().discard()) {
            if (card.definition().cardKind() == CardKind.UNIT && !card.definition().isHero()) {
                options.add(card);
            }
        }
        if (options.isEmpty()) {
            return "No non-hero unit in discard.";
        }
        CardInstance chosen = player.getController().chooseLeaderDiscardCard(this, player, options,
                "Choose a card from your discard pile to restore to hand");
        if (chosen == null || !options.contains(chosen)) chosen = options.get(0);
        if (!player.side().removeFromDiscard(chosen)) return "Selected card not in discard.";
        player.side().addToHand(chosen);
        return "Restored " + chosen.card().getName() + " to hand.";
    }

    private String discardTwoDrawOne(Player player) {
        List<CardInstance> hand = new ArrayList<>(player.getHand());
        if (hand.isEmpty()) return "No cards in hand.";
        // discard up to 2
        List<CardInstance> toDiscard = new ArrayList<>();
        List<CardInstance> remaining = new ArrayList<>(hand);
        for (int i = 0; i < 2 && !remaining.isEmpty(); i++) {
            CardInstance pick = player.getController().chooseLeaderHandCard(this, player, remaining,
                    "Choose card " + (i + 1) + " of 2 to discard");
            if (pick == null || !remaining.contains(pick)) pick = remaining.get(0);
            toDiscard.add(pick);
            remaining.remove(pick);
            player.side().removeFromHand(pick);
            player.side().addToDiscard(pick);
        }
        List<CardInstance> deckOptions = new ArrayList<>(player.getDeck());
        if (deckOptions.isEmpty()) {
            return "Discarded " + toDiscard.size() + " card(s); deck is empty.";
        }
        CardInstance drawn = player.getController().chooseLeaderDeckCard(this, player, deckOptions,
                "Choose 1 card from your deck to draw");
        if (drawn == null || !deckOptions.contains(drawn)) drawn = deckOptions.get(0);
        player.side().removeFromDeck(drawn);
        player.side().addToHand(drawn);
        return "Discarded " + toDiscard.size() + " and drew " + drawn.card().getName() + ".";
    }

    private String optimizeAgileUnits(Player player) {
        int moved = 0;
        for (CardInstance unit : new ArrayList<>(player.side().allUnits())) {
            List<BattleRow> rows = unit.definition().playableRows();
            if (rows.size() < 2) continue; // only agile/multi-row
            BattleRow best = unit.row();
            int bestScore = projectedRowScoreForUnit(player, unit, best);
            for (BattleRow candidate : rows) {
                int score = projectedRowScoreForUnit(player, unit, candidate);
                if (score > bestScore) {
                    bestScore = score;
                    best = candidate;
                }
            }
            if (best != null && best != unit.row()) {
                player.side().removeUnit(unit);
                player.side().placeUnit(unit, best);
                moved++;
            }
        }
        return moved == 0 ? "No Agile units needed moving." : "Moved " + moved + " Agile unit(s) to optimal rows.";
    }

    private int projectedRowScoreForUnit(Player player, CardInstance unit, BattleRow targetRow) {
        if (targetRow == null) return Integer.MIN_VALUE;
        BattleRow original = unit.row();
        SideState side = player.side();
        // temporarily move
        if (original != null) side.removeUnit(unit);
        side.placeUnit(unit, targetRow);
        int score = engine.rowStrength(side, targetRow);
        // move back
        side.removeUnit(unit);
        if (original != null) side.placeUnit(unit, original);
        return score;
    }

    private String restoreGraveyards() {
        for (Player p : players) {
            List<CardInstance> discard = new ArrayList<>(p.side().discard());
            for (CardInstance c : discard) p.side().removeFromDiscard(c);
            p.side().returnToDeck(discard, random);
        }
        return "Shuffled both graveyards back into decks.";
    }

    private boolean bothPassed() {
        return players[0].isPassed() && players[1].isPassed();
    }

    private void endRound() {
        out.println("\nRound " + round + " final board (before scoring):");
        renderRoundBreakdown();
        GameEngine.RoundResult scores = engine.finishRound();
        lastActionDescription = "Round " + round + " scores: " + players[0].getName() + " "
                + scores.firstScore() + " - " + scores.secondScore() + " " + players[1].getName();
        out.println("\n" + lastActionDescription);

        Player winner = scores.winnerIndex() == null ? null : players[scores.winnerIndex()];
        if (winner != null) {
            winner.addRoundWin();
            out.println(winner.getName() + " wins the round.");
        } else {
            out.println("The round is a draw.");
        }

        for (Player p : players) {
            p.setPassed(false);
        }
        notifyEvent(MatchListener.Event.ROUND_END);

        if (players[0].getRoundWins() >= GameRules.ROUNDS_TO_WIN
                || players[1].getRoundWins() >= GameRules.ROUNDS_TO_WIN) {
            finish(winnerOfMatch().getName() + " wins the match "
                    + players[0].getRoundWins() + "-" + players[1].getRoundWins() + ".");
            return;
        }
        if (round >= GameRules.MAX_ROUNDS) {
            if (players[0].getRoundWins() == players[1].getRoundWins()) {
                finish("The match ends in a draw " + players[0].getRoundWins()
                        + "-" + players[1].getRoundWins() + ".");
            } else {
                finish(winnerOfMatch().getName() + " wins the match "
                        + players[0].getRoundWins() + "-" + players[1].getRoundWins() + ".");
            }
            return;
        }

        round++;
        engine.beginNextRound();
        turn = winner != null ? winner : other(turn);
    }

    /** Prints the exact per-row contribution to a round's final score. */
    private void renderRoundBreakdown() {
        for (Player p : players) {
            List<String> rows = new ArrayList<>();
            for (BattleRow row : BattleRow.values()) {
                RowModifiers modifiers = engine.rowModifiers(p.side(), row);
                if (modifiers.effectiveStrength() == 0 && !modifiers.hasEffects()) {
                    continue;
                }
                rows.add(row + " " + modifiers.describeWithStrength());
            }
            out.println("  " + p.getName() + ": "
                    + (rows.isEmpty() ? "0" : String.join(" | ", rows)));
        }
    }

    private Player winnerOfMatch() {
        return players[0].getRoundWins() >= players[1].getRoundWins() ? players[0] : players[1];
    }

    private void finish(String message) {
        finished = true;
        result = message;
        lastActionDescription = message;
        out.println("=== " + message + " ===");
        notifyEvent(MatchListener.Event.MATCH_END);
    }

    private void notifyEvent(MatchListener.Event event) {
        if (listener != null) {
            listener.onStateChanged(this, event);
        }
    }

    private void render() {
        out.println("Scores: " + players[0].getName() + " " + engine.totalStrength(players[0].side())
                + " | " + players[1].getName() + " " + engine.totalStrength(players[1].side())
                + "   (round wins " + players[0].getRoundWins() + "-"
                + players[1].getRoundWins() + ")");
        renderWeather();
        for (Player p : players) {
            out.println(p.getName() + " board (" + engine.totalStrength(p.side()) + "):");
            for (BattleRow row : BattleRow.values()) {
                renderRow(p, row);
            }
        }
        out.println("Turn: " + turn.getName()
                + (turn.isLeaderUsed() ? " (leader used)" : " (leader available)"));
    }

    private void renderWeather() {
        Set<WeatherType> active = engine.state().weather();
        if (active.isEmpty()) {
            out.println("Weather: clear");
            return;
        }
        List<String> names = new ArrayList<>();
        for (WeatherType type : WeatherType.values()) {
            if (active.contains(type)) {
                names.add(type.displayName());
            }
        }
        out.println("Weather: " + String.join(", ", names));
    }

    private void renderRow(Player player, BattleRow row) {
        SideState side = player.side();
        RowModifiers modifiers = engine.rowModifiers(side, row);
        List<CardInstance> cards = side.units(row);
        CardInstance special = side.special(row);
        if (cards.isEmpty() && special == null && !modifiers.hasEffects()) {
            return;
        }

        StringBuilder sb = new StringBuilder("  ").append(row).append(": ")
                .append(modifiers.describeWithStrength());
        if (special != null) {
            sb.append(" | row card: ").append(special.definition().name());
        }
        if (!cards.isEmpty()) {
            sb.append(" | ");
            for (CardInstance ci : cards) {
                StrengthBreakdown breakdown = engine.breakdown(ci);
                sb.append(ci.card().getName()).append('(').append(breakdown.finalStrength());
                if (breakdown.isModified()) {
                    sb.append('[').append(String.join("+", breakdown.tags())).append(']');
                }
                sb.append(") ");
            }
        }
        out.println(sb.toString().stripTrailing());
    }

    private Player other(Player player) {
        return player == players[0] ? players[1] : players[0];
    }

    public List<CardInstance> handOf(Player player) {
        return player.getHand();
    }

    public List<CardInstance> boardOf(Player player, Karta.Row row) {
        return player.getBoard(row);
    }

    public int scoreOf(Player player) {
        return engine.totalStrength(player.side());
    }

    public int round() {
        return round;
    }

    public Player currentPlayer() {
        return turn;
    }

    public Player opponentOf(Player player) {
        return other(player);
    }

    public boolean isFinished() {
        return finished;
    }

    public String result() {
        return result;
    }

    public String lastActionDescription() {
        return lastActionDescription;
    }

    public Player[] players() {
        return players.clone();
    }

    public CardCatalog catalog() {
        return catalog;
    }

    public LeaderCatalog leaders() {
        return leaders;
    }

    public Random random() {
        return random;
    }

    /** Exposed for engine-level integration tests. */
    public GameState gameState() {
        return state;
    }

    public GameEngine engine() {
        return engine;
    }

    public SideState sideOf(Player player) {
        return player.side();
    }
}

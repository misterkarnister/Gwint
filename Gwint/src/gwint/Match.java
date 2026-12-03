package gwint;

import gwint.engine.Ability;
import gwint.engine.BattleRow;
import gwint.engine.CardChoice;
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

    private final CardCatalog catalog;
    private final LeaderCatalog leaders;
    private final Random random;
    private final PrintStream out;
    private final Player[] players;
    private final MatchListener listener;
    private final InstanceIdSource ids;
    private final GameState state;
    private final GameEngine engine;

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
        Karta.Faction faction = controller.chooseFaction(catalog);
        DeckList deck = controller.buildDeck(catalog, faction);
        int attempts = 0;
        while (!deck.isValid() && attempts++ < 10) {
            out.println(player.getName() + " submitted an invalid deck: " + deck.validationErrors());
            deck = controller.buildDeck(catalog, faction);
        }
        if (!deck.isValid()) {
            throw new IllegalStateException("Cannot build a legal deck for " + player.getName());
        }
        player.setLeader(controller.chooseLeader(leaders, faction));
        player.setDeck(deck.toInstances(random, ids));
        out.println(player.getName() + ": " + faction + ", leader "
                + player.getLeader().getName() + ", " + deck.size() + " cards");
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
            if (player.useLeader()) {
                lastActionDescription = player.getName() + " uses leader "
                        + player.getLeader().getName() + " (no effect in power-only rules).";
            } else {
                lastActionDescription = "Leader ability already used.";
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
            return card.purpose() == gwint.engine.CardPurpose.REVIVE
                    ? controller.chooseRevival(this, player, card.options())
                    : controller.chooseDecoyTarget(this, player, card.options());
        }
        throw new IllegalStateException("Unknown choice request: " + request);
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

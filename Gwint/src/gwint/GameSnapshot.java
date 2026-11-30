package gwint;

import gwint.engine.BattleRow;
import gwint.engine.GameEngine;
import gwint.engine.GameState;
import gwint.engine.RowModifiers;
import gwint.engine.StrengthBreakdown;
import gwint.engine.WeatherType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class GameSnapshot {

    private final int round;
    private final String status;
    private final boolean finished;
    private final String result;
    private final Side player;
    private final Side opponent;
    private final List<WeatherRef> weather;
    private final Set<WeatherType> weatherTypes;

    private GameSnapshot(int round, String status, boolean finished, String result,
                         Side player, Side opponent, List<WeatherRef> weather,
                         Set<WeatherType> weatherTypes) {
        this.round = round;
        this.status = status;
        this.finished = finished;
        this.result = result;
        this.player = player;
        this.opponent = opponent;
        this.weather = weather;
        this.weatherTypes = weatherTypes;
    }

    static GameSnapshot of(Match match) {
        return of(match, "");
    }

    static GameSnapshot of(Match match, String status) {
        Player[] players = match.players();
        Player current = match.currentPlayer();
        int playerLives = Math.max(0, GameRules.ROUNDS_TO_WIN - players[1].getRoundWins());
        int opponentLives = Math.max(0, GameRules.ROUNDS_TO_WIN - players[0].getRoundWins());
        Side player = Side.of(match, players[0], current != null && current == players[0], playerLives,
                rowScores(match, players[0]));
        Side opponent = Side.of(match, players[1], current != null && current == players[1], opponentLives,
                rowScores(match, players[1]));
        return new GameSnapshot(match.round(), status == null ? "" : status,
                match.isFinished(), match.result(), player, opponent,
                weatherCards(match.gameState()), weatherTypes(match.gameState()));
    }

    private static Map<Karta.Row, Integer> rowScores(Match match, Player player) {
        Map<Karta.Row, Integer> scores = new EnumMap<>(Karta.Row.class);
        for (BattleRow row : BattleRow.values()) {
            scores.put(row.toKarta(), match.engine().rowStrength(match.sideOf(player), row));
        }
        scores.putIfAbsent(Karta.Row.OTHER, 0);
        return Collections.unmodifiableMap(scores);
    }

    private static List<WeatherRef> weatherCards(GameState state) {
        List<WeatherRef> result = new ArrayList<>();
        for (GameState.WeatherCard entry : state.weatherCards()) {
            result.add(new WeatherRef(CardRef.of(entry.card()), entry.owner().name()));
        }
        return Collections.unmodifiableList(result);
    }

    private static Set<WeatherType> weatherTypes(GameState state) {
        EnumSet<WeatherType> result = EnumSet.noneOf(WeatherType.class);
        result.addAll(state.weather());
        return Collections.unmodifiableSet(result);
    }

    int round() {
        return round;
    }

    String status() {
        return status;
    }

    boolean finished() {
        return finished;
    }

    String result() {
        return result;
    }

    Side player() {
        return player;
    }

    Side opponent() {
        return opponent;
    }

    List<WeatherRef> weather() {
        return weather;
    }

    Set<WeatherType> weatherTypes() {
        return weatherTypes;
    }

    static final class Side {

        private final String name;
        private final boolean active;
        private final boolean passed;
        private final int roundWins;
        private final int lives;
        private final int score;
        private final int deckCount;
        private final String leaderName;
        private final String leaderDescription;
        private final Karta.Faction faction;
        private final List<CardRef> hand;
        private final List<CardRef> board;
        private final List<CardRef> discard;
        private final Map<Karta.Row, List<CardRef>> rows;
        private final Map<Karta.Row, CardRef> specials;
        private final Map<Karta.Row, String> rowEffects;
        private final Map<Karta.Row, Integer> rowScores;

        private Side(String name, boolean active, boolean passed, int roundWins, int lives, int score,
                     int deckCount, String leaderName, String leaderDescription, Karta.Faction faction,
                     List<CardRef> hand, List<CardRef> board, List<CardRef> discard,
                     Map<Karta.Row, List<CardRef>> rows, Map<Karta.Row, CardRef> specials,
                     Map<Karta.Row, String> rowEffects, Map<Karta.Row, Integer> rowScores) {
            this.name = name;
            this.active = active;
            this.passed = passed;
            this.roundWins = roundWins;
            this.lives = lives;
            this.score = score;
            this.deckCount = deckCount;
            this.leaderName = leaderName;
            this.leaderDescription = leaderDescription;
            this.faction = faction;
            this.hand = hand;
            this.board = board;
            this.discard = discard;
            this.rows = rows;
            this.specials = specials;
            this.rowEffects = rowEffects;
            this.rowScores = rowScores;
        }

        static Side of(Match match, Player player, boolean active, int lives,
                       Map<Karta.Row, Integer> rowScores) {
            Map<Karta.Row, List<CardRef>> rows = new EnumMap<>(Karta.Row.class);
            for (Karta.Row row : Karta.Row.values()) {
                rows.put(row, new ArrayList<>());
            }
            List<CardRef> allBoard = new ArrayList<>();
            for (Karta.Row row : Karta.Row.values()) {
                Karta.Row shownRow = row == Karta.Row.OTHER ? Karta.Row.SRODEK : row;
                for (CardInstance instance : player.getBoard(row)) {
                    CardRef ref = CardRef.of(instance, match.engine(), match.sideOf(player));
                    rows.get(shownRow).add(ref);
                    allBoard.add(ref);
                }
            }

            Map<Karta.Row, CardRef> specials = new EnumMap<>(Karta.Row.class);
            Map<Karta.Row, String> rowEffects = new EnumMap<>(Karta.Row.class);
            for (BattleRow row : BattleRow.values()) {
                Karta.Row shownRow = row.toKarta();
                CardInstance special = match.gameState().activeSpecial(match.sideOf(player), row);
                if (special != null) {
                    specials.put(shownRow, CardRef.of(special, match.engine(), match.sideOf(player)));
                }
                RowModifiers modifiers = match.engine().rowModifiers(match.sideOf(player), row);
                if (modifiers.hasEffects()) {
                    rowEffects.put(shownRow, modifiers.describeWithStrength());
                }
            }

            Map<Karta.Row, List<CardRef>> immutableRows = new EnumMap<>(Karta.Row.class);
            for (Karta.Row row : Karta.Row.values()) {
                immutableRows.put(row, Collections.unmodifiableList(new ArrayList<>(rows.get(row))));
            }
            Leader leader = player.getLeader();
            return new Side(player.getName(), active, player.isPassed(), player.getRoundWins(),
                    lives, player.score(), player.getDeck().size(),
                    leader == null ? "" : leader.getName(),
                    leader == null ? "" : leader.getDescription(),
                    leader == null ? null : leader.getFaction(),
                    immutableList(player.getHand(), match.engine(), match.sideOf(player)),
                    Collections.unmodifiableList(allBoard),
                    immutableList(match.sideOf(player).discard(), match.engine(), match.sideOf(player)),
                    Collections.unmodifiableMap(immutableRows),
                    Collections.unmodifiableMap(specials),
                    Collections.unmodifiableMap(rowEffects),
                    rowScores);
        }

        String name() {
            return name;
        }

        boolean active() {
            return active;
        }

        boolean passed() {
            return passed;
        }

        int roundWins() {
            return roundWins;
        }

        int lives() {
            return lives;
        }

        int score() {
            return score;
        }

        int deckCount() {
            return deckCount;
        }

        int discardCount() {
            return discard.size();
        }

        String leaderName() {
            return leaderName;
        }

        String leaderDescription() {
            return leaderDescription;
        }

        Karta.Faction faction() {
            return faction;
        }

        List<CardRef> hand() {
            return hand;
        }

        List<CardRef> board() {
            return board;
        }

        List<CardRef> discard() {
            return discard;
        }

        List<CardRef> board(Karta.Row row) {
            return rows.get(row);
        }

        CardRef special(Karta.Row row) {
            return specials.get(row);
        }

        String rowEffects(Karta.Row row) {
            return rowEffects.get(row);
        }

        int rowScore(Karta.Row row) {
            Integer score = rowScores.get(row);
            return score == null ? 0 : score;
        }
    }

    static final class CardRef {

        private final int uid;
        private final Karta card;
        private final BattleRow battleRow;
        private final Karta.Row row;
        private final int baseStrength;
        private final int effectiveStrength;
        private final StrengthBreakdown breakdown;
        private final boolean hero;
        private final boolean buffed;
        private final boolean weathered;
        private final boolean transformed;
        private final boolean musterSummoned;
        private final boolean token;

        private CardRef(int uid, Karta card, BattleRow battleRow, Karta.Row row,
                        int baseStrength, int effectiveStrength, StrengthBreakdown breakdown,
                        boolean hero, boolean buffed, boolean weathered, boolean transformed,
                        boolean musterSummoned, boolean token) {
            this.uid = uid;
            this.card = card;
            this.battleRow = battleRow;
            this.row = row;
            this.baseStrength = baseStrength;
            this.effectiveStrength = effectiveStrength;
            this.breakdown = breakdown;
            this.hero = hero;
            this.buffed = buffed;
            this.weathered = weathered;
            this.transformed = transformed;
            this.musterSummoned = musterSummoned;
            this.token = token;
        }

        static CardRef of(CardInstance instance) {
            return of(instance, null, null);
        }

        static CardRef of(CardInstance instance, GameEngine engine, gwint.engine.SideState side) {
            Karta card = instance.card();
            BattleRow battleRow = instance.row() != null
                    ? instance.row() : card.preferredRow();
            Karta.Row displayRow = battleRow == null ? null : battleRow.toKarta();
            if (displayRow == null) {
                displayRow = card.getRow() == null ? Karta.Row.OTHER : card.getRow();
            }
            int base = card.baseStrength();
            StrengthBreakdown breakdown = engine != null && side != null && battleRow != null
                    ? engine.breakdown(instance) : null;
            int effective = breakdown == null ? base : breakdown.finalStrength();
            boolean hero = card.isHero();
            boolean weathered = breakdown != null && breakdown.weatherApplied() && !hero;
            boolean buffed = breakdown != null && !hero && effective > base;
            return new CardRef(instance.uid(), card, battleRow, displayRow, base, effective,
                    breakdown, hero, buffed, weathered, instance.isTransformed(),
                    instance.isSummonedByMuster(), instance.isSpawnedToken());
        }

        int uid() {
            return uid;
        }

        Karta card() {
            return card;
        }

        BattleRow battleRow() {
            return battleRow;
        }

        Karta.Row row() {
            return row;
        }

        int baseStrength() {
            return baseStrength;
        }

        int effectiveStrength() {
            return effectiveStrength;
        }

        StrengthBreakdown breakdown() {
            return breakdown;
        }

        boolean hero() {
            return hero;
        }

        boolean buffed() {
            return buffed;
        }

        boolean weathered() {
            return weathered;
        }

        boolean transformed() {
            return transformed;
        }

        boolean musterSummoned() {
            return musterSummoned;
        }

        boolean token() {
            return token;
        }
    }

    static final class WeatherRef {

        private final CardRef card;
        private final String owner;

        private WeatherRef(CardRef card, String owner) {
            this.card = card;
            this.owner = owner;
        }

        CardRef card() {
            return card;
        }

        String owner() {
            return owner;
        }
    }

    private static List<CardRef> immutableList(List<CardInstance> cards, GameEngine engine,
                                               gwint.engine.SideState side) {
        List<CardRef> result = new ArrayList<>();
        for (CardInstance instance : cards) {
            result.add(CardRef.of(instance, engine, side));
        }
        return Collections.unmodifiableList(result);
    }
}

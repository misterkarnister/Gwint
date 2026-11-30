package gwint;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import gwint.engine.Ability;
import gwint.engine.BattleRow;
import gwint.engine.SequentialIds;
import gwint.engine.WeatherType;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class GameSnapshotTest {

    private static final class ScriptedController implements PlayerController {

        private final String name;
        private final Karta.Faction faction;
        private final int seed;

        private ScriptedController(String name, Karta.Faction faction, int seed) {
            this.name = name;
            this.faction = faction;
            this.seed = seed;
        }

        @Override public String name() { return name; }

        @Override public Karta.Faction chooseFaction(CardCatalog catalog) { return faction; }

        @Override public DeckList buildDeck(CardCatalog catalog, Karta.Faction chosen) {
            return DeckList.randomDeck(catalog, chosen, new Random(seed));
        }

        @Override public Leader chooseLeader(LeaderCatalog leaders, Karta.Faction chosen) {
            return leaders.forFaction(chosen).get(0);
        }

        @Override public List<CardInstance> chooseMulligan(List<CardInstance> hand) {
            return new ArrayList<>();
        }

        @Override public Actions.Action chooseAction(Match match, Player self) {
            return self.getHand().isEmpty() ? new Actions.Pass() : new Actions.Play(0);
        }
    }

    @Test
    public void rowScoresUseEngineWeather() {
        CardCatalog catalog = CardCatalog.load();
        Karta unit = catalog.all().stream()
                .filter(card -> card.getRow() == Karta.Row.PRZOD && !card.isSpecial()
                        && !card.isHero() && card.getPower() > 2)
                .findFirst().orElseThrow();
        Karta frost = catalog.specials().stream()
                .filter(card -> card.abilities().contains(Ability.BITING_FROST))
                .findFirst().orElseThrow();
        PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        Match match = new Match(catalog, LeaderCatalog.load(),
                new ScriptedController("One", Karta.Faction.KROLESTWO_POLNOCY, 3),
                new ScriptedController("Two", Karta.Faction.POTWORY, 4),
                new Random(7), out);
        CardInstance placed = new CardInstance(unit, new SequentialIds());
        match.players()[0].side().placeUnit(placed, BattleRow.MELEE);

        GameSnapshot beforeWeather = GameSnapshot.of(match, "score test");
        assertEquals(placed.card().getPower(), beforeWeather.player().rowScore(Karta.Row.PRZOD));

        match.engine().state().addWeatherCard(
                new CardInstance(frost, new SequentialIds()), match.players()[1].side());
        GameSnapshot afterWeather = GameSnapshot.of(match, "score test");
        assertEquals(1, afterWeather.player().rowScore(Karta.Row.PRZOD));
    }

    @Test
    public void capturesWeatherSpecialsDiscardAndStrengthEffects() {
        CardCatalog catalog = CardCatalog.load();
        Karta unit = catalog.all().stream()
                .filter(card -> card.getRow() == Karta.Row.PRZOD && !card.isSpecial()
                        && !card.isHero() && card.getPower() > 2)
                .findFirst().orElseThrow();
        Karta horn = catalog.all().stream()
                .filter(card -> card.abilities().contains(Ability.COMMANDERS_HORN))
                .findFirst().orElseThrow();
        Karta frost = catalog.specials().stream()
                .filter(card -> card.abilities().contains(Ability.BITING_FROST))
                .findFirst().orElseThrow();
        PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        Match match = new Match(catalog, LeaderCatalog.load(),
                new ScriptedController("One", Karta.Faction.KROLESTWO_POLNOCY, 3),
                new ScriptedController("Two", Karta.Faction.POTWORY, 4),
                new Random(7), out);

        CardInstance placed = new CardInstance(unit, new SequentialIds());
        match.players()[0].side().placeUnit(placed, BattleRow.MELEE);
        match.players()[0].side().setSpecial(BattleRow.MELEE,
                new CardInstance(horn, new SequentialIds()));
        match.players()[0].side().addToDiscard(new CardInstance(unit, new SequentialIds()));
        match.engine().state().addWeatherCard(
                new CardInstance(frost, new SequentialIds()), match.players()[1].side());

        GameSnapshot snapshot = GameSnapshot.of(match, "ability test");
        assertEquals(1, snapshot.weather().size());
        assertTrue(snapshot.weatherTypes().contains(WeatherType.BITING_FROST));
        assertEquals("Two", snapshot.weather().get(0).owner());
        assertNotNull(snapshot.player().special(Karta.Row.PRZOD));
        assertEquals(horn, snapshot.player().special(Karta.Row.PRZOD).card());
        assertEquals(1, snapshot.player().discardCount());
        assertNotNull(snapshot.player().rowEffects(Karta.Row.PRZOD));
        assertTrue(snapshot.player().rowEffects(Karta.Row.PRZOD).contains("Horn"));
        assertEquals(1, snapshot.player().board(Karta.Row.PRZOD).get(0).effectiveStrength());
        assertTrue(snapshot.player().board(Karta.Row.PRZOD).get(0).breakdown().weatherApplied());
    }

    @Test
    public void copiesFinishedMatchIntoImmutableState() {
        PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        Match match = new Match(CardCatalog.load(), LeaderCatalog.load(),
                new ScriptedController("One", Karta.Faction.KROLESTWO_POLNOCY, 3),
                new ScriptedController("Two", Karta.Faction.POTWORY, 4),
                new Random(7), out);
        match.play();

        GameSnapshot snapshot = GameSnapshot.of(match, "test status");
        assertTrue(snapshot.finished());
        assertFalse(snapshot.result().isEmpty());
        assertEquals("test status", snapshot.status());
        assertTrue(snapshot.round() >= 1 && snapshot.round() <= GameRules.MAX_ROUNDS);
        assertEquals("One", snapshot.player().name());
        assertEquals("Two", snapshot.opponent().name());
        assertEquals("Seasoned commander", snapshot.player().leaderDescription());
        assertEquals("Primitive druid of the swamps", snapshot.opponent().leaderDescription());
        assertTrue(snapshot.player().roundWins() >= 0);
        assertTrue(snapshot.opponent().roundWins() >= 0);
        assertEquals(match.players()[0].getRoundWins(), snapshot.player().roundWins());
        assertEquals(match.players()[1].getRoundWins(), snapshot.opponent().roundWins());
        assertEquals(Math.max(0, GameRules.ROUNDS_TO_WIN - match.players()[1].getRoundWins()),
                snapshot.player().lives());
        assertEquals(Math.max(0, GameRules.ROUNDS_TO_WIN - match.players()[0].getRoundWins()),
                snapshot.opponent().lives());

        try {
            snapshot.player().board(Karta.Row.PRZOD).add(null);
            fail("Board rows must be immutable");
        } catch (UnsupportedOperationException expected) {
            assertTrue(true);
        }
        try {
            snapshot.player().hand().clear();
            fail("Hand must be immutable");
        } catch (UnsupportedOperationException expected) {
            assertTrue(true);
        }
    }
}

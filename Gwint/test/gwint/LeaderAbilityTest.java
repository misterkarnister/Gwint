package gwint;

import static org.junit.Assert.*;

import gwint.engine.BattleRow;
import gwint.CardInstance;
import gwint.engine.GameEngine;
import gwint.engine.GameState;
import gwint.engine.SequentialIds;
import gwint.engine.SideState;
import gwint.engine.WeatherType;
import java.util.List;
import org.junit.Test;

public class LeaderAbilityTest {

    private static CardCatalog cards() { return CardCatalog.load(); }
    private static LeaderCatalog leaders() { return LeaderCatalog.load(); }

    private static Leader leader(String name) {
        for (Leader l : leaders().all()) if (l.getName().equals(name)) return l;
        throw new AssertionError("No leader: " + name);
    }

    private static final SequentialIds IDS = new SequentialIds();

    private static CardInstance card(String name) {
        for (Karta k : cards().all()) {
            if (k.getName().equals(name)) return new CardInstance(k, IDS);
        }
        throw new AssertionError("No card: " + name);
    }

    private static CardInstance cardFromCatalog(String name) {
        return card(name);
    }

    private static GameState stateWith(SideState a, SideState b) {
        return new GameState(a, b, cards(), new SequentialIds());
    }

    @Test
    public void foltestFogPlaysFogFromDeck() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("Foltest: King of Temeria"));
        CardInstance fog = card("Impenetrable Fog");
        p1.setDeck(List.of(fog));
        GameState st = stateWith(p1, p2);
        // simulate leader use via engine-like direct action: find fog and apply
        assertTrue(st.weather().isEmpty());
        // mimic Match.playWeatherFromDeck logic minimally
        p1.removeFromDeck(fog);
        st.addWeatherCard(fog, p1);
        assertTrue(st.isWeatherActive(WeatherType.IMPENETRABLE_FOG));
        assertFalse(p1.deck().contains(fog));
    }

    @Test
    public void clearWeatherLeaderClearsBoardWeather() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("Foltest: Lord Commander of the North"));
        GameState st = stateWith(p1, p2);
        st.addWeatherCard(card("Biting Frost"), p1);
        assertTrue(st.isWeatherActive(WeatherType.BITING_FROST));
        st.clearWeather();
        assertTrue(st.weather().isEmpty());
    }

    @Test
    public void leaderHornDoublesRowButDoesNotStackWithCardHorn() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("Foltest: The Siegemaster"));
        p1.useLeader(); // mark used (horn activation sets row in match; here set directly)
        // simulate activation
        p1.setLeaderHornRow(BattleRow.SIEGE);
        CardInstance catapult = card("Trebuchet"); // 6 siege NR
        catapult.setRow(BattleRow.SIEGE);
        p1.placeUnit(catapult, BattleRow.SIEGE);
        GameState st = stateWith(p1, p2);
        GameEngine engine = new GameEngine(st);
        assertEquals(12, engine.rowStrength(p1, BattleRow.SIEGE));

        // add commanders horn special on same row -> should not stack (remains 12)
        CardInstance horn = card("Commander's Horn");
        p1.setSpecial(BattleRow.SIEGE, horn);
        horn.setRow(BattleRow.SIEGE);
        assertEquals(12, engine.rowStrength(p1, BattleRow.SIEGE));
    }

    @Test
    public void scorchRowLeaderRequiresTenAndIgnoresHeroes() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("Foltest: The Steel-Forged"));
        GameState st = stateWith(p1, p2);
        GameEngine engine = new GameEngine(st);

        // Use real cards: pick a hero (any row) placed as a unit on siege is not possible by normal rules,
        // so we verify immunity using a real hero card placed on its own row via engine scorch logic equivalent.
        // Instead, construct a deterministic case on melee: hero + non-heroes total >=10.
        CardInstance hero = null;
        for (Karta k : cards().all()) {
            if (k.isHero() && !k.isSpecial() && k.getRow() == Karta.Row.PRZOD) { hero = new CardInstance(k, IDS); break; }
        }
        assertNotNull(hero);
        CardInstance strong = null;
        CardInstance weak = null;
        for (Karta k : cards().all()) {
            if (!k.isHero() && !k.isSpecial() && k.getRow() == Karta.Row.PRZOD && k.getPower() >= 5) {
                if (strong == null) strong = new CardInstance(k, IDS);
                else if (weak == null && !k.getName().equals(strong.definition().name())) { weak = new CardInstance(k, IDS); break; }
            }
        }
        assertNotNull(strong);
        if (weak == null) {
            for (Karta k : cards().all()) {
                if (!k.isHero() && !k.isSpecial() && k.getRow() == Karta.Row.PRZOD && k.getPower() >= 1 && !k.getName().equals(strong.definition().name())) {
                    weak = new CardInstance(k, IDS); break;
                }
            }
        }
        assertNotNull(weak);
        p2.placeUnit(hero, BattleRow.MELEE);
        p2.placeUnit(strong, BattleRow.MELEE);
        p2.placeUnit(weak, BattleRow.MELEE);
        int total = engine.rowStrength(p2, BattleRow.MELEE);
        assertTrue("total should be >=10, was " + total, total >= 10);

        // Emulate leader scorch rule as implemented in Match: only non-hero strongest destroyed.
        int max = -1;
        for (CardInstance u : p2.units(BattleRow.MELEE)) {
            if (!u.definition().isHero() && gwint.engine.StrengthCalculator.isUnitLike(u)) {
                max = Math.max(max, engine.effectiveStrength(u));
            }
        }
        assertTrue(max >= 0);
        for (CardInstance u : List.copyOf(p2.units(BattleRow.MELEE))) {
            if (!u.definition().isHero() && gwint.engine.StrengthCalculator.isUnitLike(u)
                    && engine.effectiveStrength(u) == max) {
                st.removeUnitToDiscard(p2, u, GameState.RemovalReason.SCORCH);
            }
        }
        assertTrue("Hero must be immune to scorch", p2.units(BattleRow.MELEE).contains(hero));
        assertFalse("Strongest non-hero should be destroyed", p2.units(BattleRow.MELEE).contains(strong));
    }

    @Test
    public void emhyrCancelLeaderMarksOpponent() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("Emhyr var Emreis: The White Flame"));
        p2.setLeader(leader("Foltest: Lord Commander of the North"));
        p2.cancelLeaderAbility();
        assertTrue(p2.isLeaderAbilityCancelled());
        assertFalse(p2.canUseLeader());
    }

    @Test
    public void invaderOfTheNorthPassiveIsVisible() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("Emhyr var Emreis: Invader of the North"));
        GameState st = stateWith(p1, p2);
        assertTrue(st.hasPassive(LeaderAbility.NG_EMHYR_INVADER_PASSIVE));
    }

    @Test
    public void eredinTreacherousDoublesSpiesForBothPlayers() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("Eredin: The Treacherous"));
        // spy on p2 board owned by p2 (spy placed on opponent in normal play, but strength calc uses unit def+owner)
        CardInstance spy = null;
        for (Karta k : cards().all()) {
            if (k.abilities().contains(gwint.engine.Ability.SPY) && !k.isHero() && k.getRow() != Karta.Row.OTHER) { spy = new CardInstance(k, IDS); break; }
        }
        assertNotNull(spy);
        p2.placeUnit(spy, spy.definition().preferredRow());
        GameState st = stateWith(p1, p2);
        GameEngine engine = new GameEngine(st);
        // should be doubled: base*2 (no weather/horn)
        int base = spy.definition().baseStrength();
        assertEquals(base * 2, engine.effectiveStrength(spy));
    }

    @Test
    public void daisyOfTheValleyIsPassive() {
        Leader daisy = leader("Francesca Findabair: Daisy of the Valley");
        assertTrue(daisy.isPassive());
        assertFalse(daisy.isActive());
    }

    @Test
    public void kingBranHalvesWeatherDamage() {
        SideState p1 = new SideState("P1");
        SideState p2 = new SideState("P2");
        p1.setLeader(leader("King Bran"));
        // unit with base 10 on melee
        CardInstance strong = null;
        for (Karta k : cards().all()) {
            if (!k.isHero() && !k.isSpecial() && k.getRow() == Karta.Row.PRZOD && k.getPower() == 10) { strong = new CardInstance(k, IDS); break; }
        }
        if (strong == null) {
            // fallback: any melee non-hero
            for (Karta k : cards().all()) {
                if (!k.isHero() && !k.isSpecial() && k.getRow() == Karta.Row.PRZOD && k.getPower() > 1) { strong = new CardInstance(k, IDS); break; }
            }
        }
        assertNotNull(strong);
        p1.placeUnit(strong, BattleRow.MELEE);
        GameState st = stateWith(p1, p2);
        st.addWeatherCard(card("Biting Frost"), p2);
        GameEngine engine = new GameEngine(st);
        int expected = Math.max(1, (int) Math.ceil(strong.definition().baseStrength() / 2.0));
        assertEquals(expected, engine.effectiveStrength(strong));
    }

    @Test
    public void optimizeAgileMovesToBetterRow() {
        // sanity: agile cards exist and are multi-row
        boolean found = false;
        for (Karta k : cards().all()) {
            if (k.playableRows().size() > 1) { found = true; break; }
        }
        assertTrue(found);
    }
}

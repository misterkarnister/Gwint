package gwint;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import gwint.engine.BattleRow;
import gwint.engine.SequentialIds;
import gwint.engine.SideState;
import java.util.List;
import org.junit.Test;

public class SideStateTest {

    @Test
    public void removingUnitClearsItsRow() {
        Karta card = CardCatalog.load().all().get(0);
        CardInstance unit = new CardInstance(card, new SequentialIds());
        SideState side = new SideState("Test");
        side.placeUnit(unit, BattleRow.MELEE);

        assertTrue(side.removeUnit(unit));

        assertNull(unit.row());
        assertTrue(side.allUnits().isEmpty());
    }

    @Test
    public void cleanupClearsRowsOnReturnedUnits() {
        Karta card = CardCatalog.load().all().get(0);
        CardInstance unit = new CardInstance(card, new SequentialIds());
        SideState side = new SideState("Test");
        side.placeUnit(unit, BattleRow.RANGED);

        List<CardInstance> removed = side.takeUnitsForCleanup();

        assertEquals(1, removed.size());
        assertSame(unit, removed.get(0));
        assertNull(unit.row());
    }
}

package gwint;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GwintArgumentsTest {

    @Test
    public void defaultsToConsoleMode() {
        Gwint.Arguments args = Gwint.parseArguments(new String[0]);
        assertFalse(args.gui());
        assertFalse(args.preview());
        assertFalse(args.help());
    }

    @Test
    public void guiFlagEnablesSwingMode() {
        Gwint.Arguments args = Gwint.parseArguments(new String[]{"--gui", "--seed", "42"});
        assertTrue(args.gui());
        assertEquals(42L, args.seed());
    }

    @Test
    public void cliFlagOverridesGuiMode() {
        Gwint.Arguments args = Gwint.parseArguments(new String[]{"--gui", "--cli"});
        assertFalse(args.gui());
        assertTrue(Gwint.parseArguments(new String[]{"--cli", "--gui"}).gui());
    }

    @Test
    public void readsPreviewHelpAndProfileOptions() {
        Gwint.Arguments args = Gwint.parseArguments(new String[]{
            "--preview", "--help", "--profile", "Tester", "--profiles-dir", "profiles"
        });
        assertTrue(args.preview());
        assertTrue(args.help());
        assertEquals("Tester", args.profileName());
        assertEquals("profiles", args.profilesDirectory());
    }
}

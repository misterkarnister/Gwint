package gwint.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import gwint.CardCatalog;
import gwint.LeaderCatalog;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ConsoleProfileMenuTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void createsAndSelectsProfileFromConsole() {
        ProfileService service = new ProfileService(CardCatalog.load(), LeaderCatalog.load(),
                folder.getRoot().toPath().resolve("profiles"));
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(log, true, StandardCharsets.UTF_8);

        PlayerProfile selected = new ConsoleProfileMenu(service,
                new Scanner("new\nTester\n"), out).select();

        assertEquals("Tester", selected.getName());
        assertEquals(2, service.profiles().size());
        assertEquals(selected.getId(), service.active().getId());
        assertTrue(log.toString(StandardCharsets.UTF_8).contains("Created profile: Tester"));
    }
}

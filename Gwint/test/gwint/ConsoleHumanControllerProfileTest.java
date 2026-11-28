package gwint;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import gwint.profile.PlayerProfile;
import gwint.profile.PlayerSession;
import gwint.profile.ProfileService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.Scanner;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ConsoleHumanControllerProfileTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void usesSavedFactionDeckAndLeader() {
        CardCatalog catalog = CardCatalog.load();
        LeaderCatalog leaders = LeaderCatalog.load();
        ProfileService service = new ProfileService(catalog, leaders,
                folder.getRoot().toPath().resolve("profiles"));
        PlayerProfile profile = service.active();
        Karta.Faction faction = Karta.Faction.POTWORY;
        DeckList savedDeck = DeckList.randomDeck(catalog, faction, new Random(21));
        Leader savedLeader = leaders.forFaction(faction).get(1);
        service.rememberSetup(profile, faction, savedDeck, savedLeader);

        PlayerSession session = new PlayerSession(service, catalog, leaders);
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(log, true, StandardCharsets.UTF_8);
        ConsoleHumanController controller = new ConsoleHumanController(
                new Scanner("\ndone\n\n"), out, session);

        assertEquals(faction, controller.chooseFaction(catalog));
        DeckList rebuilt = controller.buildDeck(catalog, faction);
        assertEquals(savedDeck.size(), rebuilt.size());
        assertEquals(savedLeader.getId(), controller.chooseLeader(leaders, faction).getId());

        PlayerProfile stored = service.active();
        assertEquals(faction, stored.getFaction());
        assertEquals(Integer.valueOf(savedLeader.getId()), stored.getLeaderId());
        assertNotNull(stored.getCurrentDeck());
        assertEquals(savedDeck.size(), stored.getCurrentDeck().getCardIds().size());
    }
}

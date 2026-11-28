package gwint.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gwint.CardCatalog;
import gwint.DeckList;
import gwint.Karta;
import gwint.Leader;
import gwint.LeaderCatalog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ProfileServiceTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final CardCatalog catalog = CardCatalog.load();
    private final LeaderCatalog leaders = LeaderCatalog.load();

    private Path root() {
        return folder.getRoot().toPath().resolve("profiles");
    }

    private ProfileService service() {
        return new ProfileService(catalog, leaders, root());
    }

    @Test
    public void newProfileStartsWithEveryCatalogCard() {
        ProfileService service = service();
        PlayerProfile profile = service.active();

        int catalogCards = 0;
        for (Karta card : catalog.all()) {
            if (!card.isToken()) {
                catalogCards++;
            }
        }
        assertEquals("Player 1", profile.getName());
        assertNotNull(profile.getId());
        assertEquals(catalogCards, profile.getCollection().size());
        assertEquals(catalogCards, profile.getSeenCardIds().size());
        assertTrue(Files.exists(root().resolve(profile.getId() + ".json")));
    }

    @Test
    public void remembersDeckLeaderSeenCardsAndMatchStats() {
        ProfileService service = service();
        PlayerProfile profile = service.active();
        Karta.Faction faction = Karta.Faction.POTWORY;
        DeckList deck = DeckList.randomDeck(catalog, faction, new Random(11));
        Leader leader = leaders.forFaction(faction).get(0);

        profile.getSeenCardIds().clear();
        service.markSeen(profile, List.of(catalog.byId(1)));
        service.rememberSetup(profile, faction, deck, leader);
        service.recordMatch(profile, MatchOutcome.WIN, "CPU", 2, 1, 123L);

        PlayerProfile loaded = service().active();
        assertEquals(faction, loaded.getFaction());
        assertEquals(Integer.valueOf(leader.getId()), loaded.getLeaderId());
        assertEquals(deck.size(), loaded.getCurrentDeck().getCardIds().size());
        assertEquals(deck.cards().get(0).getId(),
                loaded.getCurrentDeck().getCardIds().get(0).intValue());
        assertEquals(List.of(1), loaded.getSeenCardIds());
        assertEquals(1, loaded.getStats().getMatches());
        assertEquals(1, loaded.getStats().getWins());
        assertEquals(2, loaded.getStats().getRoundsWon());
        assertEquals(1, loaded.getStats().getHistory().size());
        assertEquals(deck.size(),
                loaded.getStats().getHistory().get(0).getDeck().getCardIds().size());
        assertEquals(123L, loaded.getStats().getHistory().get(0).getSeed());
    }

    @Test
    public void createsSelectsRenamesAndDeletesProfiles() {
        ProfileService service = service();
        PlayerProfile first = service.active();
        PlayerProfile second = service.createProfile("Second");

        assertEquals(2, service.profiles().size());
        service.select(second.getId());
        assertEquals(second.getId(), service.active().getId());

        service.select(first.getId());
        assertEquals(first.getId(), service.active().getId());
        service.rename(second.getId(), "Renamed");

        service.delete(first.getId());
        ProfileService reloaded = service();
        assertEquals(1, reloaded.profiles().size());
        assertEquals("Renamed", reloaded.active().getName());
        assertThrows(IllegalArgumentException.class, () -> reloaded.delete(reloaded.active().getId()));
    }

    @Test
    public void sanitizesUnknownAndIllegalSavedData() {
        Gson gson = new GsonBuilder().create();
        String id = UUID.randomUUID().toString();
        Karta known = catalog.byId(1);

        Map<String, Integer> collection = new LinkedHashMap<>();
        collection.put("999999", 5);
        collection.put("1", 99);
        PlayerProfile broken = new PlayerProfile();
        broken.setId(id);
        broken.setName("Broken");
        broken.setFaction(Karta.Faction.NEUTRAL);
        broken.setLeaderId(999);
        broken.setCollection(collection);
        broken.setSeenCardIds(new ArrayList<>(List.of(1, 999999)));
        broken.setCurrentDeck(new DeckSave(Karta.Faction.POTWORY, List.of(999999, 102)));
        broken.setSavedDecks(new LinkedHashMap<>());
        broken.setStats(new ProfileStats());

        ProfileIndex index = new ProfileIndex();
        index.add(id, "Broken", broken.getUpdatedAt());
        index.setActiveProfileId(id);

        try {
            Files.createDirectories(root());
            Files.writeString(root().resolve(id + ".json"), gson.toJson(broken));
            Files.writeString(root().resolve("index.json"), gson.toJson(index));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }

        ProfileService service = service();
        PlayerProfile loaded = service.active();

        assertFalse(loaded.getCollection().containsKey("999999"));
        assertEquals(known.getCount(), loaded.getCollection().get("1").intValue());
        assertEquals(List.of(1), loaded.getSeenCardIds());
        assertEquals(Karta.Faction.POTWORY, loaded.getFaction());
        assertNull(loaded.getLeaderId());
        assertFalse(loaded.getCurrentDeck().getCardIds().contains(999999));
        assertTrue(loaded.getCurrentDeck().getCardIds().contains(102));
        assertFalse(service.drainWarnings().isEmpty());
    }

    @Test
    public void skipsCorruptProfileAndCreatesDefault() {
        String id = UUID.randomUUID().toString();
        ProfileIndex index = new ProfileIndex();
        index.add(id, "Corrupt", "now");
        index.setActiveProfileId(id);
        Gson gson = new GsonBuilder().create();

        try {
            Files.createDirectories(root());
            Files.writeString(root().resolve(id + ".json"), "{not json");
            Files.writeString(root().resolve("index.json"), gson.toJson(index));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }

        ProfileService service = service();
        assertEquals("Player 1", service.active().getName());
        assertTrue(service.drainWarnings().stream().anyMatch(w -> w.contains("Skipped unreadable profile")));
    }
}

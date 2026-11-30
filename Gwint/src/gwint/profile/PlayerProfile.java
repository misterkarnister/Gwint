package gwint.profile;

import gwint.Karta;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PlayerProfile {

    private int schemaVersion = 1;
    private String id;
    private String name;
    private String createdAt;
    private String updatedAt;
    private Karta.Faction faction;
    private Integer leaderId;
    private DeckSave currentDeck = new DeckSave();
    private Map<String, DeckSave> savedDecks = new LinkedHashMap<>();
    private Map<String, Integer> collection = new LinkedHashMap<>();
    private List<Integer> seenCardIds = new ArrayList<>();
    private ProfileStats stats = new ProfileStats();

    public PlayerProfile() {
        this.createdAt = Instant.now().toString();
        this.updatedAt = this.createdAt;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Karta.Faction getFaction() {
        return faction;
    }

    public void setFaction(Karta.Faction faction) {
        this.faction = faction;
    }

    public Integer getLeaderId() {
        return leaderId;
    }

    public void setLeaderId(Integer leaderId) {
        this.leaderId = leaderId;
    }

    public DeckSave getCurrentDeck() {
        return currentDeck;
    }

    public void setCurrentDeck(DeckSave currentDeck) {
        this.currentDeck = currentDeck == null ? new DeckSave() : currentDeck;
    }

    public Map<String, DeckSave> getSavedDecks() {
        return savedDecks;
    }

    public void setSavedDecks(Map<String, DeckSave> savedDecks) {
        this.savedDecks = savedDecks == null ? new LinkedHashMap<>() : savedDecks;
    }

    public Map<String, Integer> getCollection() {
        return collection;
    }

    public void setCollection(Map<String, Integer> collection) {
        this.collection = collection == null ? new LinkedHashMap<>() : collection;
    }

    public List<Integer> getSeenCardIds() {
        return seenCardIds;
    }

    public void setSeenCardIds(List<Integer> seenCardIds) {
        this.seenCardIds = seenCardIds == null ? new ArrayList<>() : seenCardIds;
    }

    public ProfileStats getStats() {
        return stats;
    }

    public void setStats(ProfileStats stats) {
        this.stats = stats == null ? new ProfileStats() : stats;
    }
}

package gwint.profile;

import gwint.CardCatalog;
import gwint.DeckList;
import gwint.Karta;
import gwint.Leader;
import gwint.LeaderCatalog;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ProfileService {

    private static final int MAX_NAME_LENGTH = 40;
    private static final int MAX_HISTORY = 50;

    private final CardCatalog catalog;
    private final LeaderCatalog leaders;
    private final ProfileStore store;
    private final LinkedHashMap<String, PlayerProfile> profiles = new LinkedHashMap<>();
    private final List<String> warnings = new ArrayList<>();
    private ProfileIndex index;
    private String activeProfileId;

    public ProfileService(CardCatalog catalog, LeaderCatalog leaders, Path root) {
        this.catalog = catalog;
        this.leaders = leaders;
        this.store = new ProfileStore(root);
        load();
    }

    public PlayerProfile active() {
        return profiles.get(activeProfileId);
    }

    public List<PlayerProfile> profiles() {
        return List.copyOf(profiles.values());
    }

    public List<String> drainWarnings() {
        List<String> result = List.copyOf(warnings);
        warnings.clear();
        return result;
    }

    public PlayerProfile findByName(String name) {
        if (name == null) {
            return null;
        }
        String wanted = name.trim();
        for (PlayerProfile profile : profiles.values()) {
            if (wanted.equals(profile.getName())) {
                return profile;
            }
        }
        for (PlayerProfile profile : profiles.values()) {
            if (wanted.equalsIgnoreCase(profile.getName())) {
                return profile;
            }
        }
        return null;
    }

    public PlayerProfile createProfile(String name) {
        PlayerProfile profile = new PlayerProfile();
        profile.setId(UUID.randomUUID().toString());
        profile.setName(cleanName(name));
        profile.setCreatedAt(now());
        profile.setUpdatedAt(now());
        profile.setCollection(defaultCollection());
        profile.setSeenCardIds(defaultSeenCardIds());
        profile.setCurrentDeck(new DeckSave());
        profile.setSavedDecks(new LinkedHashMap<>());
        profile.setStats(new ProfileStats());
        profiles.put(profile.getId(), profile);
        index.add(profile.getId(), profile.getName(), profile.getUpdatedAt());
        store.saveProfile(profile);
        saveIndex();
        return profile;
    }

    public void select(String id) {
        if (!profiles.containsKey(id)) {
            throw new IllegalArgumentException("Unknown profile: " + id);
        }
        activeProfileId = id;
        index.setActiveProfileId(id);
        saveIndex();
    }

    public void rename(String id, String name) {
        PlayerProfile profile = require(id);
        profile.setName(cleanName(name));
        save(profile);
    }

    public void delete(String id) {
        require(id);
        if (profiles.size() <= 1) {
            throw new IllegalArgumentException("Cannot delete the last profile");
        }
        profiles.remove(id);
        store.deleteProfile(id);
        index.remove(id);
        if (id.equals(activeProfileId)) {
            activeProfileId = profiles.keySet().iterator().next();
            index.setActiveProfileId(activeProfileId);
        }
        saveIndex();
    }

    public void saveActive() {
        save(active());
    }

    public void save(PlayerProfile profile) {
        if (profile == null || !profiles.containsKey(profile.getId())) {
            throw new IllegalArgumentException("Unknown profile");
        }
        profile.setUpdatedAt(now());
        store.saveProfile(profile);
        index.add(profile.getId(), profile.getName(), profile.getUpdatedAt());
        saveIndex();
    }

    public void markSeen(PlayerProfile profile, Iterable<Karta> cards) {
        if (profile == null || cards == null) {
            return;
        }
        LinkedHashSet<Integer> seen = new LinkedHashSet<>(profile.getSeenCardIds());
        for (Karta card : cards) {
            if (card != null) {
                seen.add(card.getId());
            }
        }
        profile.setSeenCardIds(new ArrayList<>(seen));
    }

    public void rememberSetup(PlayerProfile profile, Karta.Faction faction,
                              DeckList deck, Leader leader) {
        if (profile == null) {
            return;
        }
        profile.setFaction(faction);
        profile.setLeaderId(leader == null ? null : leader.getId());
        profile.setCurrentDeck(deck == null ? new DeckSave() : ProfileDecks.fromDeck(deck));
        save(profile);
    }

    public void recordMatch(PlayerProfile profile, MatchOutcome outcome, String opponent,
                            int roundsWon, int roundsLost, long seed) {
        if (profile == null) {
            return;
        }
        DeckSave deck = profile.getCurrentDeck();
        MatchRecord record = new MatchRecord(now(), opponent, outcome, profile.getFaction(),
                profile.getLeaderId(), deck == null ? new DeckSave() : deck.copy(),
                roundsWon, roundsLost, seed);
        profile.getStats().record(record);
        save(profile);
    }

    private void load() {
        index = store.loadIndex();
        for (ProfileIndex.Summary summary : index.getProfiles()) {
            if (summary == null || summary.getId() == null || summary.getId().isBlank()) {
                continue;
            }
            try {
                PlayerProfile profile = store.loadProfile(summary.getId());
                sanitize(profile);
                profiles.put(profile.getId(), profile);
                store.saveProfile(profile);
                index.add(profile.getId(), profile.getName(), profile.getUpdatedAt());
            } catch (ProfileStorageException e) {
                warnings.add("Skipped unreadable profile " + summary.getId() + ": " + e.getMessage());
            }
        }
        if (profiles.isEmpty()) {
            PlayerProfile profile = createProfile("Player 1");
            activeProfileId = profile.getId();
        } else if (!profiles.containsKey(index.getActiveProfileId())) {
            activeProfileId = profiles.keySet().iterator().next();
        } else {
            activeProfileId = index.getActiveProfileId();
        }
        index.setActiveProfileId(activeProfileId);
        saveIndex();
    }

    private PlayerProfile require(String id) {
        PlayerProfile profile = profiles.get(id);
        if (profile == null) {
            throw new IllegalArgumentException("Unknown profile: " + id);
        }
        return profile;
    }

    private void saveIndex() {
        store.saveIndex(index);
    }

    private void sanitize(PlayerProfile profile) {
        if (profile.getSchemaVersion() != 1) {
            warnings.add("Profile " + profile.getId() + " uses schema "
                    + profile.getSchemaVersion() + "; loading it as schema 1");
            profile.setSchemaVersion(1);
        }
        profile.setName(cleanName(profile.getName()));
        if (profile.getCreatedAt() == null || profile.getCreatedAt().isBlank()) {
            profile.setCreatedAt(now());
        }
        if (profile.getUpdatedAt() == null || profile.getUpdatedAt().isBlank()) {
            profile.setUpdatedAt(profile.getCreatedAt());
        }
        if (profile.getFaction() != null
                && !catalog.playableFactions().contains(profile.getFaction())) {
            warnings.add("Profile " + profile.getName() + " has an invalid faction; clearing it");
            profile.setFaction(null);
        }
        profile.setCollection(sanitizeCollection(profile.getCollection(), profile.getName()));
        profile.setSeenCardIds(sanitizeSeen(profile.getSeenCardIds(), profile.getName()));
        profile.setCurrentDeck(sanitizeDeck(profile.getCurrentDeck(), profile, "current deck"));
        profile.setSavedDecks(sanitizeSavedDecks(profile.getSavedDecks(), profile));
        if (profile.getLeaderId() != null) {
            Leader leader = findLeader(profile.getLeaderId());
            if (leader == null || (profile.getFaction() != null
                    && leader.getFaction() != profile.getFaction())) {
                warnings.add("Profile " + profile.getName() + " has an invalid leader; clearing it");
                profile.setLeaderId(null);
            }
        }
        if (profile.getStats() == null) {
            profile.setStats(new ProfileStats());
        }
        sanitizeStats(profile.getStats());
    }

    private Map<String, Integer> sanitizeCollection(Map<String, Integer> source, String owner) {
        if (source == null) {
            return defaultCollection();
        }
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : source.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            int id;
            try {
                id = Integer.parseInt(entry.getKey());
            } catch (NumberFormatException e) {
                warnings.add("Profile " + owner + " has unknown card id " + entry.getKey());
                continue;
            }
            Karta card = catalog.byId(id);
            if (card == null || card.isToken()) {
                warnings.add("Profile " + owner + " has unknown card id " + id);
                continue;
            }
            int value = entry.getValue() == null ? 0 : entry.getValue();
            int count = Math.max(0, Math.min(value, card.getCount()));
            result.put(String.valueOf(id), count);
        }
        return result;
    }

    private List<Integer> sanitizeSeen(List<Integer> source, String owner) {
        if (source == null) {
            return defaultSeenCardIds();
        }
        LinkedHashSet<Integer> result = new LinkedHashSet<>();
        for (Integer id : source) {
            if (id == null || catalog.byId(id) == null) {
                if (id != null) {
                    warnings.add("Profile " + owner + " has seen unknown card id " + id);
                }
                continue;
            }
            result.add(id);
        }
        return new ArrayList<>(result);
    }

    private DeckSave sanitizeDeck(DeckSave source, PlayerProfile profile, String label) {
        if (source == null) {
            return new DeckSave();
        }
        Karta.Faction faction = source.getFaction();
        if (faction == null || !catalog.playableFactions().contains(faction)) {
            if (profile.getFaction() != null) {
                faction = profile.getFaction();
            } else {
                faction = null;
            }
            warnings.add("Profile " + profile.getName() + " has an invalid faction in " + label);
        }
        List<Integer> ids = new ArrayList<>();
        if (source.getCardIds() != null) {
            for (Integer id : source.getCardIds()) {
                if (id == null) {
                    continue;
                }
                Karta card = catalog.byId(id);
                if (card == null || card.isToken()) {
                    warnings.add("Profile " + profile.getName() + " has unknown card id "
                            + id + " in " + label);
                    continue;
                }
                ids.add(id);
            }
        }
        DeckSave result = new DeckSave(faction, ids);
        if (profile.getFaction() == null && faction != null) {
            profile.setFaction(faction);
        }
        if (ids.isEmpty()) {
            return result;
        }
        DeckList check = ProfileDecks.toDeck(catalog, result);
        if (check == null) {
            warnings.add("Saved " + label + " could not be rebuilt");
        } else if (!check.isValid()) {
            warnings.add("Saved " + label + " is not legal: "
                    + String.join("; ", check.validationErrors()));
        }
        return result;
    }

    private Map<String, DeckSave> sanitizeSavedDecks(Map<String, DeckSave> source,
                                                     PlayerProfile profile) {
        if (source == null) {
            return new LinkedHashMap<>();
        }
        Map<String, DeckSave> result = new LinkedHashMap<>();
        for (Map.Entry<String, DeckSave> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getKey().length() > MAX_NAME_LENGTH) {
                warnings.add("Profile " + profile.getName() + " has an invalid saved deck name");
                continue;
            }
            result.put(entry.getKey(), sanitizeDeck(entry.getValue(), profile,
                    "saved deck " + entry.getKey()));
        }
        return result;
    }

    private void sanitizeStats(ProfileStats stats) {
        if (stats == null) {
            return;
        }
        if (stats.getHistory() == null) {
            stats.setHistory(new ArrayList<>());
        }
        List<MatchRecord> history = new ArrayList<>();
        for (MatchRecord record : stats.getHistory()) {
            if (record != null) {
                history.add(record);
                if (history.size() >= MAX_HISTORY) {
                    break;
                }
            }
        }
        stats.setHistory(history);
    }

    private Leader findLeader(int id) {
        for (Leader leader : leaders.all()) {
            if (leader.getId() == id) {
                return leader;
            }
        }
        return null;
    }

    private Map<String, Integer> defaultCollection() {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Karta card : catalog.all()) {
            if (!card.isToken()) {
                result.put(String.valueOf(card.getId()), card.getCount());
            }
        }
        return result;
    }

    private List<Integer> defaultSeenCardIds() {
        List<Integer> result = new ArrayList<>();
        for (Karta card : catalog.all()) {
            if (!card.isToken()) {
                result.add(card.getId());
            }
        }
        return result;
    }

    private String cleanName(String name) {
        if (name == null || name.isBlank()) {
            return "Player";
        }
        String result = name.trim();
        return result.length() > MAX_NAME_LENGTH
                ? result.substring(0, MAX_NAME_LENGTH) : result;
    }

    private static String now() {
        return Instant.now().toString();
    }
}

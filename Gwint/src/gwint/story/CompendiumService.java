package gwint.story;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gwint.CardCatalog;
import gwint.Karta;
import gwint.Leader;
import gwint.LeaderCatalog;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class CompendiumService {
    private final CardCatalog cards;
    private final LeaderCatalog leaders;
    private final Path path;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private Compendium compendium;

    public CompendiumService(CardCatalog cards, LeaderCatalog leaders, Path rootDir) {
        this.cards = Objects.requireNonNull(cards);
        this.leaders = Objects.requireNonNull(leaders);
        this.path = Objects.requireNonNull(rootDir).resolve("profile_compendium.json");
        loadOrInit();
    }

    public Path path() { return path; }
    public Compendium compendium() { return compendium; }

    public synchronized void save() {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, gson.toJson(compendium), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Cannot save compendium: " + e, e);
        }
    }

    public synchronized void loadOrInit() {
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                compendium = gson.fromJson(r, Compendium.class);
            } catch (Exception e) {
                compendium = null;
            }
        }
        if (compendium == null) {
            compendium = new Compendium();
            initializeDefaults();
            save();
        } else {
            // ensure defaults exist (safe upgrade)
            boolean changed = ensureDefaults();
            if (changed) save();
        }
    }

    private void initializeDefaults() {
        ensureDefaults();
    }

    /** Ensures starter decks and default leaders for all playable factions are unlocked. */
    private boolean ensureDefaults() {
        boolean changed = false;
        Map<Karta.Faction, StoryModeService.StarterDeckDef> starters = loadStarterDefs();
        for (Karta.Faction faction : cards.playableFactions()) {
            StoryModeService.StarterDeckDef def = starters.get(faction);
            if (def != null) {
                if (def.cardIds != null) {
                    for (Integer id : def.cardIds) {
                        if (id != null && cards.byId(id) != null && compendium.unlockCard(id)) changed = true;
                    }
                }
                if (def.leaderId > 0 && leaders.all().stream().anyMatch(l -> l.getId() == def.leaderId)) {
                    if (compendium.unlockLeader(def.leaderId)) changed = true;
                }
            } else {
                // fallback: unlock all cards of faction? no, too generous. unlock basic commons.
                for (Karta k : cards.allowedFor(faction)) {
                    if (CardTier.of(k) == CardTier.COMMON && compendium.unlockCard(k.getId())) changed = true;
                }
                List<Leader> ls = leaders.forFaction(faction);
                if (!ls.isEmpty() && compendium.unlockLeader(ls.get(0).getId())) changed = true;
            }
        }
        // Also unlock neutral common specials/cards from starters (already included) - ensure all starter neutrals present
        return changed;
    }

    private Map<Karta.Faction, StoryModeService.StarterDeckDef> loadStarterDefs() {
        try {
            String json = readResource("assets/data/starter_decks.json",
                    new String[]{"Gwint/assets/data/starter_decks.json", "assets/data/starter_decks.json"});
            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<Map<String, StoryModeService.StarterDeckDef>>(){}.getType();
            Map<String, StoryModeService.StarterDeckDef> raw = gson.fromJson(json, type);
            Map<Karta.Faction, StoryModeService.StarterDeckDef> out = new java.util.LinkedHashMap<>();
            if (raw != null) {
                for (Map.Entry<String, StoryModeService.StarterDeckDef> e : raw.entrySet()) {
                    try { out.put(Karta.Faction.valueOf(e.getKey()), e.getValue()); } catch (Exception ignored) {}
                }
            }
            return out;
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static String readResource(String resource, String[] paths) throws IOException {
        for (String p : paths) {
            if (Files.exists(Path.of(p))) return Files.readString(Path.of(p), StandardCharsets.UTF_8);
        }
        try (var in = CompendiumService.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) throw new IOException("Missing " + resource);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public boolean isCardUnlocked(int cardId) { return compendium.hasCard(cardId); }
    public boolean isLeaderUnlocked(int leaderId) { return compendium.hasLeader(leaderId); }

    public List<Karta> unlockedCardsForFaction(Karta.Faction faction) {
        List<Karta> out = new ArrayList<>();
        for (Karta k : cards.allowedFor(faction)) {
            if (compendium.hasCard(k.getId())) out.add(k);
        }
        return out;
    }

    public List<Leader> unlockedLeadersForFaction(Karta.Faction faction) {
        List<Leader> out = new ArrayList<>();
        for (Leader l : leaders.forFaction(faction)) {
            if (compendium.hasLeader(l.getId())) out.add(l);
        }
        // safety: if none unlocked, allow default first
        if (out.isEmpty()) {
            List<Leader> all = leaders.forFaction(faction);
            if (!all.isEmpty()) out.add(all.get(0));
        }
        return out;
    }

    public synchronized void mergeRunVictory(StoryRunState run) {
        compendium.mergeFromRun(run);
        // champion reward: unlock exactly one random locked card (prefer non-common)
        List<Integer> candidates = new ArrayList<>();
        List<Integer> preferred = new ArrayList<>();
        for (Karta k : cards.all()) {
            if (k.isToken() || compendium.hasCard(k.getId())) continue;
            candidates.add(k.getId());
            CardTier t = CardTier.of(k);
            if (t == CardTier.RARE || t == CardTier.HERO) preferred.add(k.getId());
        }
        List<Integer> pool = preferred.isEmpty() ? candidates : preferred;
        if (!pool.isEmpty()) {
            int pick = pool.get(new java.util.Random().nextInt(pool.size()));
            compendium.unlockCard(pick);
        }
        save();
    }
}

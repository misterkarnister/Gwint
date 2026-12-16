package gwint.story;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gwint.CardCatalog;
import gwint.CardInstance;
import gwint.DeckList;
import gwint.Karta;
import gwint.Leader;
import gwint.LeaderCatalog;
import gwint.engine.InstanceIdSource;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/** Loads story configs and manages active run state file. */
public final class StoryModeService {
    private static final String STARTER_RESOURCE = "assets/data/starter_decks.json";
    private static final String ACTS_RESOURCE = "assets/data/story_acts.json";
    private static final String[] STARTER_PATHS = {"Gwint/assets/data/starter_decks.json", "assets/data/starter_decks.json"};
    private static final String[] ACTS_PATHS = {"Gwint/assets/data/story_acts.json", "assets/data/story_acts.json"};

    private final CardCatalog cards;
    private final LeaderCatalog leaders;
    private final Path runSavePath;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Map<Karta.Faction, StarterDeckDef> starters;
    private final StoryActsConfig acts;

    public StoryModeService(CardCatalog cards, LeaderCatalog leaders, Path rootDir) {
        this.cards = Objects.requireNonNull(cards);
        this.leaders = Objects.requireNonNull(leaders);
        this.runSavePath = Objects.requireNonNull(rootDir).resolve("story_run_save.json");
        this.starters = loadStarters();
        this.acts = loadActs();
    }

    public Path runSavePath() { return runSavePath; }
    public StoryActsConfig acts() { return acts; }

    public boolean hasActiveRun() {
        StoryRunState s = loadRun();
        return s != null && s.isActive();
    }

    public StoryRunState loadRun() {
        if (!Files.exists(runSavePath)) return null;
        try (Reader r = Files.newBufferedReader(runSavePath, StandardCharsets.UTF_8)) {
            StoryRunState s = gson.fromJson(r, StoryRunState.class);
            if (s == null || !s.isActive()) return null;
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    public void saveRun(StoryRunState state) {
        try {
            Files.createDirectories(runSavePath.getParent());
            Files.writeString(runSavePath, gson.toJson(state), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Cannot save story run: " + e, e);
        }
    }

    public void deleteRun() {
        try { Files.deleteIfExists(runSavePath); } catch (IOException ignored) { }
    }

    public StoryRunState newRun(Karta.Faction faction) {
        StarterDeckDef def = starters.get(faction);
        if (def == null) throw new IllegalArgumentException("No starter deck for " + faction);
        StoryRunState s = new StoryRunState();
        s.setFaction(faction);
        s.setCurrentLeaderId(def.leaderId);
        s.setUnlockedLeaderIds(new ArrayList<>(List.of(def.leaderId)));
        s.setDeckCardIds(new ArrayList<>(def.cardIds));
        s.setAct(1);
        s.setEncounterInAct(0);
        s.setBossDefeatedInAct(false);
        s.setActive(true);
        saveRun(s);
        return s;
    }

    public DeckList deckForRun(StoryRunState run) {
        DeckList deck = new DeckList(cards, run.getFaction());
        for (Integer id : run.getDeckCardIds()) {
            Karta card = cards.byId(id);
            if (card == null) continue;
            // story deck can exceed special cap and is managed by wager rules
            if (!deck.add(card)) {
                deck.addStory(card);
            }
        }
        return deck;
    }

    public List<CardInstance> deckInstances(StoryRunState run, Random random, InstanceIdSource ids) {
        List<CardInstance> out = new ArrayList<>();
        for (Integer id : run.getDeckCardIds()) {
            Karta card = cards.byId(id);
            if (card != null) out.add(new CardInstance(card, ids));
        }
        Collections.shuffle(out, random);
        return out;
    }

    public List<CardInstance> deckInstancesUnshuffled(StoryRunState run, InstanceIdSource ids) {
        List<CardInstance> out = new ArrayList<>();
        for (Integer id : run.getDeckCardIds()) {
            Karta card = cards.byId(id);
            if (card != null) out.add(new CardInstance(card, ids));
        }
        return out;
    }

    public Leader leaderById(int id) {
        for (Leader l : leaders.all()) if (l.getId() == id) return l;
        return null;
    }

    public List<Leader> unlockedLeaders(StoryRunState run) {
        List<Leader> out = new ArrayList<>();
        for (Integer id : run.getUnlockedLeaderIds()) {
            Leader l = leaderById(id);
            if (l != null) out.add(l);
        }
        return out;
    }

    public Leader currentLeader(StoryRunState run) {
        Leader l = leaderById(run.getCurrentLeaderId());
        if (l != null) return l;
        List<Leader> unlocked = unlockedLeaders(run);
        return unlocked.isEmpty() ? leaders.forFaction(run.getFaction()).get(0) : unlocked.get(0);
    }

    public int leaderIdForUnlock(Karta.Faction faction, int index1Based) {
        List<Leader> ls = leaders.forFaction(faction);
        if (ls.isEmpty()) return -1;
        if (index1Based < 1) index1Based = 1;
        if (index1Based > ls.size()) index1Based = ls.size();
        return ls.get(index1Based - 1).getId();
    }

    public static long unitCount(List<CardInstance> deck) {
        return deck.stream().filter(c -> c.card().getType() != Karta.Type.SPECIAL).count();
    }
    public static long specialCount(List<CardInstance> deck) {
        return deck.stream().filter(c -> c.card().getType() == Karta.Type.SPECIAL).count();
    }

    public boolean isBankrupt(StoryRunState run, CardTier minTier) {
        List<CardInstance> deck = deckInstancesUnshuffled(run, InstanceIdSource.sequential());
        long units = unitCount(deck);
        if (units < 22) return true;
        return !WagerManager.canSatisfyMinimum(deck, minTier);
    }

    public void applyWin(StoryRunState run, CardInstance wagered, CardInstance prize) {
        // deck keeps wagered card; prize is added if copy limit allows
        if (prize != null) {
            Karta card = prize.card();
            long copies = run.getDeckCardIds().stream().filter(id -> id != null && id == card.getId()).count();
            if (copies < card.getCount()) {
                run.getDeckCardIds().add(card.getId());
            }
            // if over copy limit, prize is forfeited (should be rare) but win still counts
        }
    }

    public void applyLoss(StoryRunState run, CardInstance wagered) {
        // remove one instance of wagered card id
        if (wagered != null) {
            run.getDeckCardIds().remove(Integer.valueOf(wagered.card().getId()));
        }
    }

    public void advanceAfterVictory(StoryRunState run) {
        StoryActsConfig.Act act = acts.act(run.getAct());
        if (act == null) { run.setActive(false); return; }
        if (!run.isBossDefeatedInAct()) {
            // defeated a normal encounter
            run.setEncounterInAct(run.getEncounterInAct() + 1);
            // boss is next when encounters reached
        } else {
            // boss already defeated? shouldn't happen
        }
    }

    public void markBossDefeated(StoryRunState run) {
        run.setBossDefeatedInAct(true);
        StoryActsConfig.Act act = acts.act(run.getAct());
        if (act != null && act.getLeaderUnlockIndex() > 0) {
            int lid = leaderIdForUnlock(run.getFaction(), act.getLeaderUnlockIndex());
            if (lid > 0) run.unlockLeader(lid);
        }
        // move to next act
        if (run.getAct() >= 4) {
            // completed tournament - handled by caller
        } else {
            run.setAct(run.getAct() + 1);
            run.setEncounterInAct(0);
            run.setBossDefeatedInAct(false);
        }
    }

    public boolean isTournamentFinalVictory(StoryRunState run) {
        return run.getAct() == 4 && run.isBossDefeatedInAct();
    }

    public StoryActsConfig.Act currentAct(StoryRunState run) { return acts.act(run.getAct()); }

    public boolean isBossEncounter(StoryRunState run) {
        StoryActsConfig.Act act = currentAct(run);
        if (act == null) return false;
        return run.getEncounterInAct() >= act.getEncounters();
    }

    public String encounterLabel(StoryRunState run) {
        StoryActsConfig.Act act = currentAct(run);
        if (act == null) return "Unknown";
        if (act.isKnockout()) {
            int n = run.getEncounterInAct() + 1;
            return switch (n) { case 1 -> "Quarterfinal"; case 2 -> "Semifinal"; default -> "Final"; };
        }
        if (isBossEncounter(run)) return act.getName() + " - Boss: " + (act.getBoss() == null ? "Boss" : act.getBoss().getName());
        return act.getName() + " - Encounter " + (run.getEncounterInAct() + 1) + "/" + act.getEncounters();
    }

    public CardTier minTierForCurrentAct(StoryRunState run) {
        StoryActsConfig.Act act = currentAct(run);
        return act == null ? CardTier.COMMON : act.minTier();
    }

    private Map<Karta.Faction, StarterDeckDef> loadStarters() {
        String json = read(STARTER_RESOURCE, STARTER_PATHS);
        java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<Map<String, StarterDeckDef>>(){}.getType();
        Map<String, StarterDeckDef> raw = gson.fromJson(json, type);
        Map<Karta.Faction, StarterDeckDef> out = new LinkedHashMap<>();
        if (raw != null) {
            for (Map.Entry<String, StarterDeckDef> e : raw.entrySet()) {
                try {
                    Karta.Faction f = Karta.Faction.valueOf(e.getKey());
                    out.put(f, e.getValue());
                } catch (Exception ignored) {}
            }
        }
        return out;
    }

    private StoryActsConfig loadActs() {
        String json = read(ACTS_RESOURCE, ACTS_PATHS);
        StoryActsConfig cfg = gson.fromJson(json, StoryActsConfig.class);
        return cfg == null ? new StoryActsConfig() : cfg;
    }

    private static String read(String resource, String[] paths) {
        for (String p : paths) {
            if (Files.exists(Path.of(p))) {
                try { return Files.readString(Path.of(p), StandardCharsets.UTF_8); }
                catch (IOException e) { throw new RuntimeException(e); }
            }
        }
        try (InputStream in = StoryModeService.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("Missing " + resource);
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[4096]; int n; while ((n=r.read(buf))!=-1) sb.append(buf,0,n);
                return sb.toString();
            }
        } catch (IOException e) { throw new RuntimeException(e); }
    }

    public static final class StarterDeckDef {
        public Karta.Faction faction;
        public int leaderId;
        public List<Integer> cardIds = new ArrayList<>();
    }
}

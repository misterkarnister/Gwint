package gwint.story;

import gwint.Karta;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Persisted state of an active Story Mode run. */
public final class StoryRunState {
    private int schemaVersion = 1;
    private Karta.Faction faction;
    private int currentLeaderId;
    private List<Integer> unlockedLeaderIds = new ArrayList<>();
    private List<Integer> deckCardIds = new ArrayList<>(); // current run deck (definitions by id, may include duplicates)
    private int act = 1; // 1-4
    private int encounterInAct = 0; // completed encounters in current act (boss separate)
    private boolean bossDefeatedInAct = false;
    private boolean active = true;

    public int getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(int schemaVersion) { this.schemaVersion = schemaVersion; }
    public Karta.Faction getFaction() { return faction; }
    public void setFaction(Karta.Faction faction) { this.faction = faction; }
    public int getCurrentLeaderId() { return currentLeaderId; }
    public void setCurrentLeaderId(int currentLeaderId) { this.currentLeaderId = currentLeaderId; }
    public List<Integer> getUnlockedLeaderIds() { return unlockedLeaderIds; }
    public void setUnlockedLeaderIds(List<Integer> unlockedLeaderIds) { this.unlockedLeaderIds = unlockedLeaderIds == null ? new ArrayList<>() : unlockedLeaderIds; }
    public List<Integer> getDeckCardIds() { return deckCardIds; }
    public void setDeckCardIds(List<Integer> deckCardIds) { this.deckCardIds = deckCardIds == null ? new ArrayList<>() : deckCardIds; }
    public int getAct() { return act; }
    public void setAct(int act) { this.act = act; }
    public int getEncounterInAct() { return encounterInAct; }
    public void setEncounterInAct(int encounterInAct) { this.encounterInAct = encounterInAct; }
    public boolean isBossDefeatedInAct() { return bossDefeatedInAct; }
    public void setBossDefeatedInAct(boolean bossDefeatedInAct) { this.bossDefeatedInAct = bossDefeatedInAct; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public void unlockLeader(int id) {
        if (!unlockedLeaderIds.contains(id)) unlockedLeaderIds.add(id);
    }

    public Set<Integer> unlockedLeaderSet() { return new LinkedHashSet<>(unlockedLeaderIds); }
}

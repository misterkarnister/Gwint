package gwint.story;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Global persistent collection (profile_compendium.json). */
public final class Compendium {
    private int schemaVersion = 1;
    private List<Integer> unlockedCardIds = new ArrayList<>();
    private List<Integer> unlockedLeaderIds = new ArrayList<>();

    public int getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(int schemaVersion) { this.schemaVersion = schemaVersion; }
    public List<Integer> getUnlockedCardIds() { return unlockedCardIds; }
    public void setUnlockedCardIds(List<Integer> unlockedCardIds) { this.unlockedCardIds = unlockedCardIds == null ? new ArrayList<>() : unlockedCardIds; }
    public List<Integer> getUnlockedLeaderIds() { return unlockedLeaderIds; }
    public void setUnlockedLeaderIds(List<Integer> unlockedLeaderIds) { this.unlockedLeaderIds = unlockedLeaderIds == null ? new ArrayList<>() : unlockedLeaderIds; }

    public Set<Integer> cardSet() { return new LinkedHashSet<>(unlockedCardIds); }
    public Set<Integer> leaderSet() { return new LinkedHashSet<>(unlockedLeaderIds); }

    public boolean hasCard(int id) { return unlockedCardIds.contains(id); }
    public boolean hasLeader(int id) { return unlockedLeaderIds.contains(id); }

    public boolean unlockCard(int id) {
        if (unlockedCardIds.contains(id)) return false;
        unlockedCardIds.add(id);
        return true;
    }

    public boolean unlockLeader(int id) {
        if (unlockedLeaderIds.contains(id)) return false;
        unlockedLeaderIds.add(id);
        return true;
    }

    public void mergeFromRun(StoryRunState run) {
        if (run == null) return;
        for (Integer id : run.getDeckCardIds()) if (id != null) unlockCard(id);
        for (Integer id : run.getUnlockedLeaderIds()) if (id != null) unlockLeader(id);
    }
}

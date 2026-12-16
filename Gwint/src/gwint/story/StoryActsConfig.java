package gwint.story;

import gwint.Karta;
import java.util.ArrayList;
import java.util.List;

public final class StoryActsConfig {
    private List<Act> acts = new ArrayList<>();

    public List<Act> getActs() { return acts; }
    public void setActs(List<Act> acts) { this.acts = acts == null ? new ArrayList<>() : acts; }

    public Act act(int id) {
        for (Act a : acts) if (a.getId() == id) return a;
        return null;
    }

    public static final class Act {
        private int id;
        private String name;
        private String minWagerTier; // COMMON/RARE/HERO
        private int encounters;
        private Boss boss;
        private int leaderUnlockIndex; // 2..4
        private boolean knockout;

        public int getId() { return id; }
        public void setId(int id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getMinWagerTier() { return minWagerTier; }
        public void setMinWagerTier(String minWagerTier) { this.minWagerTier = minWagerTier; }
        public int getEncounters() { return encounters; }
        public void setEncounters(int encounters) { this.encounters = encounters; }
        public Boss getBoss() { return boss; }
        public void setBoss(Boss boss) { this.boss = boss; }
        public int getLeaderUnlockIndex() { return leaderUnlockIndex; }
        public void setLeaderUnlockIndex(int leaderUnlockIndex) { this.leaderUnlockIndex = leaderUnlockIndex; }
        public boolean isKnockout() { return knockout; }
        public void setKnockout(boolean knockout) { this.knockout = knockout; }

        public CardTier minTier() {
            CardTier t = CardTier.fromString(minWagerTier);
            return t == null ? CardTier.COMMON : t;
        }
    }

    public static final class Boss {
        private String name;
        private Karta.Faction faction;
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Karta.Faction getFaction() { return faction; }
        public void setFaction(Karta.Faction faction) { this.faction = faction; }
    }
}

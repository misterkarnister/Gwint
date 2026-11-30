package gwint.profile;

import java.util.ArrayList;
import java.util.List;

public final class ProfileStats {

    private int matches;
    private int wins;
    private int losses;
    private int draws;
    private int roundsWon;
    private int roundsLost;
    private List<MatchRecord> history = new ArrayList<>();

    public ProfileStats() {
    }

    public int getMatches() {
        return matches;
    }

    public int getWins() {
        return wins;
    }

    public int getLosses() {
        return losses;
    }

    public int getDraws() {
        return draws;
    }

    public int getRoundsWon() {
        return roundsWon;
    }

    public int getRoundsLost() {
        return roundsLost;
    }

    public List<MatchRecord> getHistory() {
        return history;
    }

    public void setHistory(List<MatchRecord> history) {
        this.history = history == null ? new ArrayList<>() : new ArrayList<>(history);
    }

    public void record(MatchRecord record) {
        if (record == null) {
            return;
        }
        matches++;
        if (record.getOutcome() == MatchOutcome.WIN) {
            wins++;
        } else if (record.getOutcome() == MatchOutcome.LOSS) {
            losses++;
        } else {
            draws++;
        }
        roundsWon += Math.max(0, record.getRoundsWon());
        roundsLost += Math.max(0, record.getRoundsLost());
        history.add(record);
        if (history.size() > 50) {
            history.remove(0);
        }
    }
}

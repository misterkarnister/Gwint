package gwint.profile;

import gwint.Karta;
import java.time.Instant;

public final class MatchRecord {

    private String playedAt;
    private String opponent;
    private MatchOutcome outcome;
    private Karta.Faction faction;
    private Integer leaderId;
    private DeckSave deck = new DeckSave();
    private int roundsWon;
    private int roundsLost;
    private long seed;

    public MatchRecord() {
        this.playedAt = Instant.now().toString();
    }

    public MatchRecord(String playedAt, String opponent, MatchOutcome outcome,
                       Karta.Faction faction, Integer leaderId, DeckSave deck,
                       int roundsWon, int roundsLost, long seed) {
        this.playedAt = playedAt == null ? Instant.now().toString() : playedAt;
        this.opponent = opponent;
        this.outcome = outcome;
        this.faction = faction;
        this.leaderId = leaderId;
        this.deck = deck == null ? new DeckSave() : deck;
        this.roundsWon = roundsWon;
        this.roundsLost = roundsLost;
        this.seed = seed;
    }

    public String getPlayedAt() {
        return playedAt;
    }

    public String getOpponent() {
        return opponent;
    }

    public MatchOutcome getOutcome() {
        return outcome;
    }

    public Karta.Faction getFaction() {
        return faction;
    }

    public Integer getLeaderId() {
        return leaderId;
    }

    public DeckSave getDeck() {
        return deck;
    }

    public int getRoundsWon() {
        return roundsWon;
    }

    public int getRoundsLost() {
        return roundsLost;
    }

    public long getSeed() {
        return seed;
    }
}

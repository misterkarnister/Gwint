package gwint.profile;

import gwint.CardCatalog;
import gwint.DeckList;
import gwint.Karta;
import gwint.Leader;
import gwint.LeaderCatalog;
import java.util.Collection;

public final class PlayerSession {

    private final ProfileService service;
    private final CardCatalog catalog;
    private final LeaderCatalog leaders;

    public PlayerSession(ProfileService service, CardCatalog catalog, LeaderCatalog leaders) {
        this.service = service;
        this.catalog = catalog;
        this.leaders = leaders;
    }

    public PlayerProfile profile() {
        return service.active();
    }

    public String profileName() {
        PlayerProfile profile = profile();
        return profile == null ? "Player" : profile.getName();
    }

    public Karta.Faction defaultFaction() {
        PlayerProfile profile = profile();
        return profile == null ? null : profile.getFaction();
    }

    public DeckList defaultDeck() {
        PlayerProfile profile = profile();
        if (profile == null) {
            return null;
        }
        DeckList deck = ProfileDecks.toDeck(catalog, profile.getCurrentDeck());
        return deck != null && deck.isValid() ? deck : null;
    }

    public Leader defaultLeader() {
        PlayerProfile profile = profile();
        if (profile == null || profile.getFaction() == null || profile.getLeaderId() == null) {
            return null;
        }
        for (Leader leader : leaders.forFaction(profile.getFaction())) {
            if (leader.getId() == profile.getLeaderId().intValue()) {
                return leader;
            }
        }
        return null;
    }

    public void markSeen(Collection<Karta> cards) {
        service.markSeen(profile(), cards);
    }

    public void rememberSetup(Karta.Faction faction, DeckList deck, Leader leader) {
        service.rememberSetup(profile(), faction, deck, leader);
    }

    public void recordMatch(MatchOutcome outcome, String opponent,
                            int roundsWon, int roundsLost, long seed) {
        service.recordMatch(profile(), outcome, opponent, roundsWon, roundsLost, seed);
    }

    public void save() {
        service.saveActive();
    }
}

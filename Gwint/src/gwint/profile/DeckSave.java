package gwint.profile;

import gwint.Karta;
import java.util.ArrayList;
import java.util.List;

public final class DeckSave {

    private Karta.Faction faction;
    private List<Integer> cardIds = new ArrayList<>();

    public DeckSave() {
    }

    public DeckSave(Karta.Faction faction, List<Integer> cardIds) {
        this.faction = faction;
        setCardIds(cardIds);
    }

    public Karta.Faction getFaction() {
        return faction;
    }

    public void setFaction(Karta.Faction faction) {
        this.faction = faction;
    }

    public List<Integer> getCardIds() {
        return cardIds;
    }

    public void setCardIds(List<Integer> cardIds) {
        this.cardIds = cardIds == null ? new ArrayList<>() : new ArrayList<>(cardIds);
    }

    public DeckSave copy() {
        return new DeckSave(faction, cardIds);
    }
}

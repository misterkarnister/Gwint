package gwint.profile;

import gwint.CardCatalog;
import gwint.DeckList;
import gwint.Karta;
import java.util.ArrayList;
import java.util.List;

public final class ProfileDecks {

    private ProfileDecks() {
    }

    public static DeckSave fromDeck(DeckList deck) {
        List<Integer> ids = new ArrayList<>();
        for (Karta card : deck.cards()) {
            ids.add(card.getId());
        }
        return new DeckSave(deck.faction(), ids);
    }

    public static DeckList toDeck(CardCatalog catalog, DeckSave save) {
        if (save == null || save.getFaction() == null
                || !catalog.playableFactions().contains(save.getFaction())) {
            return null;
        }
        List<Integer> ids = save.getCardIds();
        if (ids == null) {
            return null;
        }
        DeckList deck = new DeckList(catalog, save.getFaction());
        for (Integer id : ids) {
            if (id == null) {
                return null;
            }
            Karta card = catalog.byId(id);
            if (card == null || card.isToken() || !deck.add(card)) {
                return null;
            }
        }
        return deck;
    }
}

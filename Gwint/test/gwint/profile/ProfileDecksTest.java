package gwint.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import gwint.CardCatalog;
import gwint.DeckList;
import gwint.Karta;
import java.util.List;
import org.junit.Test;

public class ProfileDecksTest {

    private final CardCatalog catalog = CardCatalog.load();

    @Test
    public void roundTripPreservesOrderAndDuplicates() {
        Karta card = null;
        for (Karta candidate : catalog.unitsFor(Karta.Faction.POTWORY)) {
            if (candidate.getCount() >= 2) {
                card = candidate;
                break;
            }
        }
        assertNotNull(card);

        DeckList original = new DeckList(catalog, Karta.Faction.POTWORY);
        original.add(card, 2);

        DeckSave save = ProfileDecks.fromDeck(original);
        assertEquals(Karta.Faction.POTWORY, save.getFaction());
        assertEquals(List.of(card.getId(), card.getId()), save.getCardIds());

        DeckList rebuilt = ProfileDecks.toDeck(catalog, save);
        assertEquals(original.faction(), rebuilt.faction());
        assertEquals(original.size(), rebuilt.size());
        assertEquals(original.cards().get(0).getId(), rebuilt.cards().get(0).getId());
        assertEquals(original.cards().get(1).getId(), rebuilt.cards().get(1).getId());
    }

    @Test
    public void invalidSaveCannotBeRebuilt() {
        assertNull(ProfileDecks.toDeck(catalog, null));
        assertNull(ProfileDecks.toDeck(catalog, new DeckSave(null, List.of(1))));
        assertNull(ProfileDecks.toDeck(catalog,
                new DeckSave(Karta.Faction.POTWORY, List.of(999999))));
    }
}

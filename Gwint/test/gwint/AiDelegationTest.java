package gwint;

import static org.junit.Assert.assertSame;

import gwint.engine.BattleRow;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class AiDelegationTest {

    @Test
    public void delayedWrapperDelegatesAllChoiceHooks() {
        BattleRow row = BattleRow.MELEE;
        CardInstance card = firstCard();
        RecordingController delegate = new RecordingController(row, card);

        DelayedAiController wrapper = new DelayedAiController(delegate, null, 0);

        assertSame(row, wrapper.chooseRow(null, null, card, List.of(row)));
        assertSame(row, wrapper.chooseSpecialRow(null, null, card, List.of(row)));
        assertSame(card, wrapper.chooseRevival(null, null, List.of(card)));
        assertSame(card, wrapper.chooseDecoyTarget(null, null, List.of(card)));
    }

    @Test
    public void unitFirstWrapperDelegatesAllChoiceHooks() {
        BattleRow row = BattleRow.SIEGE;
        CardInstance card = firstCard();
        RecordingController delegate = new RecordingController(row, card);

        UnitFirstAiController wrapper = new UnitFirstAiController(delegate, new Random(1));

        assertSame(row, wrapper.chooseRow(null, null, card, List.of(row)));
        assertSame(row, wrapper.chooseSpecialRow(null, null, card, List.of(row)));
        assertSame(card, wrapper.chooseRevival(null, null, List.of(card)));
        assertSame(card, wrapper.chooseDecoyTarget(null, null, List.of(card)));
    }

    private static CardInstance firstCard() {
        return new CardInstance(CardCatalog.load().all().get(0));
    }

    private static final class RecordingController implements PlayerController {

        private final BattleRow row;
        private final CardInstance card;

        private RecordingController(BattleRow row, CardInstance card) {
            this.row = row;
            this.card = card;
        }

        @Override public String name() { return "recording"; }

        @Override public Karta.Faction chooseFaction(CardCatalog catalog) {
            throw new UnsupportedOperationException();
        }

        @Override public DeckList buildDeck(CardCatalog catalog, Karta.Faction faction) {
            throw new UnsupportedOperationException();
        }

        @Override public Leader chooseLeader(LeaderCatalog leaders, Karta.Faction faction) {
            throw new UnsupportedOperationException();
        }

        @Override public List<CardInstance> chooseMulligan(List<CardInstance> hand) {
            return List.of();
        }

        @Override public Actions.Action chooseAction(Match match, Player self) {
            return new Actions.Pass();
        }

        @Override public BattleRow chooseRow(Match match, Player self, CardInstance source,
                                             List<BattleRow> options) {
            return row;
        }

        @Override public BattleRow chooseSpecialRow(Match match, Player self, CardInstance source,
                                                    List<BattleRow> options) {
            return row;
        }

        @Override public CardInstance chooseRevival(Match match, Player self,
                                                    List<CardInstance> options) {
            return card;
        }

        @Override public CardInstance chooseDecoyTarget(Match match, Player self,
                                                        List<CardInstance> options) {
            return card;
        }
    }
}

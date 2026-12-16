package gwint;

import gwint.engine.Ability;
import gwint.engine.BattleRow;
import gwint.story.StoryModeService;
import gwint.story.StoryRunState;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/** Swing controller for Story Mode matches: prebuilt deck/leader, normal Swing play UI. */
final class StoryGuiController implements PlayerController {
    private final BoardView view;
    private final StoryRunState run;
    private final StoryModeService story;
    private final BlockingQueue<Actions.Action> actions = new LinkedBlockingQueue<>(1);

    StoryGuiController(BoardView view, StoryRunState run, StoryModeService story) {
        this.view = view;
        this.run = run;
        this.story = story;
    }

    @Override public String name() { return "You"; }
    @Override public Karta.Faction chooseFaction(CardCatalog catalog) { return run.getFaction(); }
    @Override public DeckList buildDeck(CardCatalog catalog, Karta.Faction faction) { return story.deckForRun(run); }
    @Override public Leader chooseLeader(LeaderCatalog leaders, Karta.Faction faction) { return story.currentLeader(run); }

    @Override
    public List<CardInstance> chooseMulligan(List<CardInstance> hand) {
        // Simple mulligan dialog (up to 2 cards)
        List<CardInstance> exchange = new ArrayList<>();
        for (int m = 0; m < GameRules.MAX_MULLIGAN; m++) {
            final int step = m + 1;
            String[] names = new String[hand.size() + 1];
            for (int i = 0; i < hand.size(); i++) names[i] = (i + 1) + ". " + hand.get(i).card().getName();
            names[hand.size()] = "Done (no more swaps)";
            final String[] opts = names;
            final int[] pick = {-1};
            try {
                SwingUtilities.invokeAndWait(() -> pick[0] = JOptionPane.showOptionDialog(null,
                        "Mulligan: choose card to exchange (" + step + "/" + GameRules.MAX_MULLIGAN + ") or Done",
                        "Mulligan", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[opts.length - 1]));
            } catch (Exception e) { Thread.currentThread().interrupt(); break; }
            if (pick[0] < 0 || pick[0] >= hand.size()) break;
            CardInstance c = hand.get(pick[0]);
            if (!exchange.contains(c)) exchange.add(c);
        }
        return exchange;
    }

    @Override
    public Actions.Action chooseAction(Match match, Player self) {
        actions.clear();
        view.open();
        view.beginTurn(GameSnapshot.of(match, "Your turn - click a card or PASS"), this::submit);
        try {
            return actions.take();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Actions.Pass();
        }
    }

    private void submit(Actions.Action action) {
        actions.offer(Objects.requireNonNull(action, "action"));
    }

    @Override
    public BattleRow chooseRow(Match match, Player self, CardInstance card, List<BattleRow> options) {
        if (card == null || options == null || options.isEmpty()) return BattleRow.MELEE;
        BattleRow fallback = options.get(0);
        if (!card.definition().abilities().contains(Ability.AGILE)) return fallback;
        Karta.Row selected = view.consumePlacement(card.uid());
        BattleRow choice = BattleRow.fromKarta(selected);
        return choice != null && options.contains(choice) ? choice : fallback;
    }

    @Override
    public BattleRow chooseSpecialRow(Match match, Player self, CardInstance card, List<BattleRow> options) {
        return pickRowDialog(card.card().getName(), options);
    }

    @Override
    public CardInstance chooseRevival(Match match, Player self, List<CardInstance> options) {
        return pickCardDialog("Medic: revive a unit", options);
    }

    @Override
    public CardInstance chooseDecoyTarget(Match match, Player self, List<CardInstance> options) {
        return pickCardDialog("Decoy: choose unit to return to hand", options);
    }

    @Override
    public CardInstance chooseLeaderDeckCard(Match match, Player self, List<CardInstance> options, String prompt) {
        return pickCardDialog(prompt, options);
    }

    @Override
    public CardInstance chooseLeaderDiscardCard(Match match, Player self, List<CardInstance> options, String prompt) {
        return pickCardDialog(prompt, options);
    }

    @Override
    public CardInstance chooseLeaderHandCard(Match match, Player self, List<CardInstance> options, String prompt) {
        return pickCardDialog(prompt, options);
    }

    @Override
    public void revealCards(Match match, Player self, List<CardInstance> cards, String prompt) {
        StringBuilder sb = new StringBuilder();
        for (CardInstance c : cards) sb.append("- ").append(c.card().getName()).append("\n");
        try {
            SwingUtilities.invokeAndWait(() -> JOptionPane.showMessageDialog(null, sb.toString(), prompt, JOptionPane.INFORMATION_MESSAGE));
        } catch (Exception e) { Thread.currentThread().interrupt(); }
    }

    private CardInstance pickCardDialog(String prompt, List<CardInstance> options) {
        if (options == null || options.isEmpty()) return null;
        String[] names = new String[options.size()];
        for (int i = 0; i < options.size(); i++) names[i] = options.get(i).card().getName() + " (" + options.get(i).card().getPower() + ")";
        final int[] pick = {0};
        try {
            SwingUtilities.invokeAndWait(() -> {
                Object v = JOptionPane.showInputDialog(null, prompt, "Choose card",
                        JOptionPane.PLAIN_MESSAGE, null, names, names[0]);
                if (v != null) for (int i = 0; i < names.length; i++) if (names[i].equals(v)) { pick[0] = i; break; }
            });
        } catch (Exception e) { Thread.currentThread().interrupt(); }
        return options.get(Math.max(0, Math.min(pick[0], options.size() - 1)));
    }

    private BattleRow pickRowDialog(String cardName, List<BattleRow> options) {
        if (options == null || options.isEmpty()) return BattleRow.MELEE;
        String[] names = new String[options.size()];
        for (int i = 0; i < options.size(); i++) names[i] = options.get(i).name();
        final int[] pick = {0};
        try {
            SwingUtilities.invokeAndWait(() -> {
                Object v = JOptionPane.showInputDialog(null, "Choose row for " + cardName, "Choose row",
                        JOptionPane.PLAIN_MESSAGE, null, names, names[0]);
                if (v != null) for (int i = 0; i < names.length; i++) if (names[i].equals(v)) { pick[0] = i; break; }
            });
        } catch (Exception e) { Thread.currentThread().interrupt(); }
        return options.get(Math.max(0, Math.min(pick[0], options.size() - 1)));
    }
}

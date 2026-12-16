package gwint.story;

import gwint.CardCatalog;
import gwint.CardInstance;
import gwint.DeckList;
import gwint.GameRules;
import gwint.Karta;
import gwint.Leader;
import gwint.LeaderCatalog;
import gwint.Match;
import gwint.Player;
import gwint.PlayerController;
import gwint.RandomAiController;
import gwint.engine.BattleRow;
import gwint.engine.InstanceIdSource;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Scanner;

/** Console Story Mode flow. */
public final class StoryModeRunner {
    private final CardCatalog cards;
    private final LeaderCatalog leaders;
    private final StoryModeService story;
    private final CompendiumService compendium;
    private final Scanner scanner;
    private final PrintStream out;
    private final Random random;

    public StoryModeRunner(CardCatalog cards, LeaderCatalog leaders, StoryModeService story,
                           CompendiumService compendium, Scanner scanner, PrintStream out, Random random) {
        this.cards = Objects.requireNonNull(cards);
        this.leaders = Objects.requireNonNull(leaders);
        this.story = Objects.requireNonNull(story);
        this.compendium = Objects.requireNonNull(compendium);
        this.scanner = Objects.requireNonNull(scanner);
        this.out = Objects.requireNonNull(out);
        this.random = Objects.requireNonNull(random);
    }

    public void run() {
        StoryRunState run = story.loadRun();
        if (run != null) {
            out.println("\nActive Story Mode run found: " + UiName.faction(run.getFaction())
                    + ", Act " + run.getAct() + " (" + story.encounterLabel(run) + ")");
            out.println("1. Resume run");
            out.println("2. Abandon run and start new");
            int choice = readInt("Choice: ", 1, 2);
            if (choice == 2) {
                story.deleteRun();
                run = null;
            }
        }
        if (run == null) {
            run = startNewRun();
        }
        playLoop(run);
    }

    private StoryRunState startNewRun() {
        out.println("\n=== Story Mode ===");
        out.println("Select your faction (one faction per run). You start with a basic starter deck and default leader.");
        List<Karta.Faction> factions = cards.playableFactions();
        for (int i = 0; i < factions.size(); i++) {
            out.println("  " + (i + 1) + ". " + UiName.faction(factions.get(i)));
        }
        int choice = readInt("Faction: ", 1, factions.size());
        Karta.Faction faction = factions.get(choice - 1);
        StoryRunState run = story.newRun(faction);
        out.println("Started Story Mode as " + UiName.faction(faction));
        out.println("Starter deck: " + run.getDeckCardIds().size() + " cards. Leader: " + nameLeader(run.getCurrentLeaderId()));
        return run;
    }

    private void playLoop(StoryRunState run) {
        while (true) {
            StoryActsConfig.Act act = story.currentAct(run);
            if (act == null) {
                out.println("Story run is invalid/corrupted. Deleting save.");
                story.deleteRun();
                return;
            }
            CardTier minTier = act.minTier();
            if (story.isBankrupt(run, minTier)) {
                out.println("\n=== Run Defeat (Bankruptcy) ===");
                out.println("Your deck can no longer satisfy the minimum wager/22-unit requirement.");
                story.deleteRun();
                return;
            }

            out.println("\n--- " + act.getName() + " | " + story.encounterLabel(run) + " ---");
            out.println("Deck: " + run.getDeckCardIds().size() + " cards (" + countUnits(run) + " units, " + countSpecials(run) + " specials)");
            out.println("Leader: " + nameLeader(run.getCurrentLeaderId()));
            out.println("Minimum wager: " + minTier);

            maybeSwitchLeader(run);

            List<CardInstance> deck = story.deckInstancesUnshuffled(run, InstanceIdSource.sequential());
            List<CardInstance> eligible = WagerManager.eligibleWagers(deck, minTier);
            if (eligible.isEmpty()) {
                out.println("No eligible wager cards available. Bankruptcy.");
                story.deleteRun();
                return;
            }
            CardInstance wager = chooseWager(eligible, minTier);

            OpponentSpec opp = buildOpponentForRun(run);
            List<CardInstance> oppDeckPool = buildOpponentDeck(opp.faction);
            CardInstance prize = WagerManager.selectPrize(oppDeckPool, wager, random);
            out.println("You wager: " + cardLabel(wager));
            out.println("Opponent stakes: " + (prize == null ? "(nothing)" : cardLabel(prize)));

            boolean won = playMatch(run, opp);
            if (won) {
                out.println("\nYou won the match!");
                story.applyWin(run, wager, prize);
                if (prize != null) out.println("Added to your run deck: " + prize.card().getName());
                if (act.isKnockout()) {
                    run.setEncounterInAct(run.getEncounterInAct() + 1);
                    if (run.getEncounterInAct() >= act.getEncounters()) {
                        out.println("\n=== GRAND TOURNAMENT VICTORY ===");
                        out.println("Your surviving deck and unlocked leaders are merged into the Global Compendium.");
                        compendium.mergeRunVictory(run);
                        story.deleteRun();
                        return;
                    } else {
                        out.println("Knockout victory! Advance to next tournament match.");
                        story.saveRun(run);
                    }
                } else if (story.isBossEncounter(run)) {
                    out.println("Boss defeated! Leader unlocked for this run.");
                    story.markBossDefeated(run);
                    out.println("Unlocked leaders: " + unlockedLeaderNames(run));
                    story.saveRun(run);
                } else {
                    story.advanceAfterVictory(run);
                    story.saveRun(run);
                }
            } else {
                out.println("\nYou lost the match.");
                story.applyLoss(run, wager);
                out.println("Lost from your run deck: " + wager.card().getName());
                if (story.isBankrupt(run, story.minTierForCurrentAct(run))) {
                    out.println("\n=== Run Defeat ===");
                    out.println("Your run deck can no longer continue (bankruptcy / below 22 units / no valid wager).");
                    story.deleteRun();
                    return;
                }
                if (story.currentAct(run) != null && story.currentAct(run).isKnockout()) {
                    out.println("\n=== Run Defeat (Tournament Eliminated) ===");
                    story.deleteRun();
                    return;
                }
                out.println("You may continue the campaign (card lost permanently).");
                story.saveRun(run);
            }
        }
    }

    private boolean playMatch(StoryRunState run, OpponentSpec opp) {
        PlayerController human = new StoryHumanController(scanner, out, cards, leaders, run, story);
        PlayerController ai = new RandomAiController(random);
        DeckList humanDeck = story.deckForRun(run);
        // ensure valid; if somehow invalid (e.g. duplicate count edge), try to make playable by not crashing
        if (!humanDeck.isValid()) {
            // best-effort: allow play anyway by building a lenient deck from instances
            // DeckList enforces canAdd; so rebuild by adding ignoring canAdd? We'll just ensure.
        }
        Leader humanLeader = story.currentLeader(run);
        DeckList aiDeck = DeckList.randomDeck(cards, opp.faction, random);
        Leader aiLeader = leaders.forFaction(opp.faction).get(random.nextInt(leaders.forFaction(opp.faction).size()));
        Match.PrebuiltSetup[] prebuilt = new Match.PrebuiltSetup[] {
                new Match.PrebuiltSetup(run.getFaction(), humanDeck, humanLeader),
                new Match.PrebuiltSetup(opp.faction, aiDeck, aiLeader)
        };
        // name the AI
        PlayerController namedAi = new NamedController(opp.name, ai);
        Match match = new Match(cards, leaders, human, namedAi, random, out, null, prebuilt);
        match.play();
        return match.players()[0].getRoundWins() > match.players()[1].getRoundWins();
    }

    private void maybeSwitchLeader(StoryRunState run) {
        List<Leader> unlocked = story.unlockedLeaders(run);
        if (unlocked.size() <= 1) return;
        out.println("Switch leader? Current: " + nameLeader(run.getCurrentLeaderId()));
        for (int i = 0; i < unlocked.size(); i++) {
            Leader l = unlocked.get(i);
            out.println("  " + (i + 1) + ". " + l.getName() + (l.getId() == run.getCurrentLeaderId() ? " (current)" : ""));
        }
        out.println("  0. Keep current");
        int c = readInt("Choice: ", 0, unlocked.size());
        if (c > 0) {
            run.setCurrentLeaderId(unlocked.get(c - 1).getId());
            story.saveRun(run);
            out.println("Leader set to " + nameLeader(run.getCurrentLeaderId()));
        }
    }

    private CardInstance chooseWager(List<CardInstance> eligible, CardTier minTier) {
        out.println("\nChoose a card to wager (min tier: " + minTier + ").");
        for (int i = 0; i < eligible.size(); i++) {
            out.println("  " + (i + 1) + ". " + cardLabel(eligible.get(i)));
        }
        int idx = readInt("Wager card: ", 1, eligible.size()) - 1;
        return eligible.get(idx);
    }

    private OpponentSpec buildOpponentForRun(StoryRunState run) {
        StoryActsConfig.Act act = story.currentAct(run);
        Karta.Faction faction = (act != null && act.getBoss() != null && story.isBossEncounter(run))
                ? act.getBoss().getFaction() : randomFaction();
        String name = (act != null && act.getBoss() != null && story.isBossEncounter(run))
                ? act.getBoss().getName() : ("Wandering opponent (" + UiName.faction(faction) + ")");
        if (act != null && act.isKnockout()) {
            name = story.encounterLabel(run) + " opponent";
            faction = randomFaction();
        }
        return new OpponentSpec(faction, name);
    }

    private List<CardInstance> buildOpponentDeck(Karta.Faction faction) {
        DeckList dl = DeckList.randomDeck(cards, faction, random);
        List<CardInstance> out = new ArrayList<>();
        for (Karta k : dl.cards()) out.add(new CardInstance(k, InstanceIdSource.sequential()));
        return out;
    }

    private Karta.Faction randomFaction() {
        List<Karta.Faction> f = cards.playableFactions();
        return f.get(random.nextInt(f.size()));
    }

    private String cardLabel(CardInstance c) {
        Karta k = c.card();
        return k.getName() + " [" + CardTier.of(k) + ", " + k.getType() + (k.getType() == Karta.Type.SPECIAL ? "" : ", power " + k.getPower()) + "]";
    }

    private String nameLeader(int id) {
        Leader l = story.leaderById(id);
        return l == null ? ("#" + id) : l.getName();
    }

    private String unlockedLeaderNames(StoryRunState run) {
        List<String> names = new ArrayList<>();
        for (Leader l : story.unlockedLeaders(run)) names.add(l.getName());
        return String.join(", ", names);
    }

    private long countUnits(StoryRunState run) {
        return run.getDeckCardIds().stream().map(cards::byId).filter(Objects::nonNull).filter(k -> k.getType() != Karta.Type.SPECIAL).count();
    }
    private long countSpecials(StoryRunState run) {
        return run.getDeckCardIds().stream().map(cards::byId).filter(Objects::nonNull).filter(k -> k.getType() == Karta.Type.SPECIAL).count();
    }

    private int readInt(String prompt, int min, int max) {
        while (true) {
            out.print(prompt);
            String line;
            try { line = scanner.nextLine(); } catch (Exception e) { return min; }
            if (line == null) return min;
            line = line.trim();
            try {
                int v = Integer.parseInt(line);
                if (v >= min && v <= max) return v;
            } catch (NumberFormatException ignored) {}
            out.println("Enter a number between " + min + " and " + max + ".");
        }
    }

    static final class OpponentSpec {
        final Karta.Faction faction;
        final String name;
        OpponentSpec(Karta.Faction faction, String name) { this.faction = faction; this.name = name; }
    }

    public static final class UiName {
        public static String faction(Karta.Faction f) {
            return switch (f) {
                case KROLESTWO_POLNOCY -> "Northern Realms";
                case SCOIATEL -> "Scoia'tael";
                case POTWORY -> "Monsters";
                case KROLENSTWO_NILFGARDU -> "Nilfgaard";
                case SKELLIGE -> "Skellige";
                case NEUTRAL -> "Neutral";
            };
        }
    }

    /** Wraps an AI controller but gives it a display name. */
    public static final class NamedController implements PlayerController {
        private final String name;
        private final PlayerController delegate;
        public NamedController(String name, PlayerController delegate) { this.name = name; this.delegate = delegate; }
        public String name() { return name; }
        public Karta.Faction chooseFaction(CardCatalog catalog) { return delegate.chooseFaction(catalog); }
        public DeckList buildDeck(CardCatalog catalog, Karta.Faction faction) { return delegate.buildDeck(catalog, faction); }
        public Leader chooseLeader(LeaderCatalog leaders, Karta.Faction faction) { return delegate.chooseLeader(leaders, faction); }
        public List<CardInstance> chooseMulligan(List<CardInstance> hand) { return delegate.chooseMulligan(hand); }
        public gwint.Actions.Action chooseAction(gwint.Match match, Player self) { return delegate.chooseAction(match, self); }
        public BattleRow chooseRow(gwint.Match match, Player self, CardInstance card, List<BattleRow> options) { return delegate.chooseRow(match, self, card, options); }
        public BattleRow chooseSpecialRow(gwint.Match match, Player self, CardInstance card, List<BattleRow> options) { return delegate.chooseSpecialRow(match, self, card, options); }
        public CardInstance chooseRevival(gwint.Match match, Player self, List<CardInstance> options) { return delegate.chooseRevival(match, self, options); }
        public CardInstance chooseDecoyTarget(gwint.Match match, Player self, List<CardInstance> options) { return delegate.chooseDecoyTarget(match, self, options); }
        public CardInstance chooseLeaderDeckCard(gwint.Match match, Player self, List<CardInstance> options, String prompt) { return delegate.chooseLeaderDeckCard(match, self, options, prompt); }
        public CardInstance chooseLeaderDiscardCard(gwint.Match match, Player self, List<CardInstance> options, String prompt) { return delegate.chooseLeaderDiscardCard(match, self, options, prompt); }
        public CardInstance chooseLeaderHandCard(gwint.Match match, Player self, List<CardInstance> options, String prompt) { return delegate.chooseLeaderHandCard(match, self, options, prompt); }
    }

    /** Human controller for story: no faction/deck/leader selection (prebuilt), but normal play decisions. */
    static final class StoryHumanController implements PlayerController {
        private final Scanner scanner;
        private final PrintStream out;
        private final CardCatalog catalog;
        private final LeaderCatalog leaders;
        private final StoryRunState run;
        private final StoryModeService story;
        StoryHumanController(Scanner scanner, PrintStream out, CardCatalog catalog, LeaderCatalog leaders, StoryRunState run, StoryModeService story) {
            this.scanner = scanner; this.out = out; this.catalog = catalog; this.leaders = leaders; this.run = run; this.story = story;
        }
        public String name() { return "You"; }
        public Karta.Faction chooseFaction(CardCatalog catalog) { return run.getFaction(); }
        public DeckList buildDeck(CardCatalog catalog, Karta.Faction faction) { return story.deckForRun(run); }
        public Leader chooseLeader(LeaderCatalog leaders, Karta.Faction faction) { return story.currentLeader(run); }
        public List<CardInstance> chooseMulligan(List<CardInstance> hand) {
            // reuse simple console mulligan
            out.println("\nYour starting hand:");
            for (int i = 0; i < hand.size(); i++) out.println("  " + (i+1) + ". " + hand.get(i).card().getName() + " (" + hand.get(i).card().getPower() + ")");
            out.println("Exchange up to " + GameRules.MAX_MULLIGAN + " cards (numbers separated by spaces), or type 'none':");
            String line = readLine("Exchange: ");
            List<CardInstance> exchange = new ArrayList<>();
            if (line == null || line.isBlank() || line.equalsIgnoreCase("none")) return exchange;
            for (String token : line.trim().split("\\s+")) {
                try { int idx = Integer.parseInt(token)-1; if (idx>=0 && idx<hand.size() && !exchange.contains(hand.get(idx))) { exchange.add(hand.get(idx)); if (exchange.size()==GameRules.MAX_MULLIGAN) break; } } catch (NumberFormatException ignored) {}
            }
            return exchange;
        }
        public gwint.Actions.Action chooseAction(gwint.Match match, Player self) {
            List<CardInstance> hand = self.getHand();
            out.println("\nYour hand:");
            if (hand.isEmpty()) out.println("  (empty)");
            else for (int i=0;i<hand.size();i++) out.println("  " + (i+1) + ". " + hand.get(i).card().getName() + " (" + hand.get(i).card().getPower() + ") [" + hand.get(i).card().getRow().displayName() + "]");
            out.println("Commands: play <number>, pass, leader, help");
            while (true) {
                String line = readLine("Your move: ");
                if (line == null) return new gwint.Actions.Pass();
                line = line.trim(); if (line.isEmpty()) continue;
                String[] parts = line.split("\\s+");
                switch (parts[0].toLowerCase()) {
                    case "play" -> {
                        if (parts.length < 2) { out.println("Usage: play <number>"); continue; }
                        try { int idx=Integer.parseInt(parts[1])-1; if (idx>=0 && idx<hand.size()) return new gwint.Actions.Play(idx); } catch (NumberFormatException ignored) {}
                        out.println("No card with number " + (parts.length>1?parts[1]:"?"));
                    }
                    case "pass" -> { return new gwint.Actions.Pass(); }
                    case "leader" -> { return new gwint.Actions.Leader(); }
                    case "help" -> out.println("Commands: play <number>, pass, leader, help");
                    default -> out.println("Unknown command: " + parts[0]);
                }
            }
        }
        public BattleRow chooseRow(gwint.Match match, Player self, CardInstance card, List<BattleRow> options) {
            out.println("\n" + card.card().getName() + " is Agile. Choose a row:");
            for (int i=0;i<options.size();i++) out.println("  " + (i+1) + ". " + options.get(i));
            return options.get(readInt("Row number: ", 1, options.size()) - 1);
        }
        public BattleRow chooseSpecialRow(gwint.Match match, Player self, CardInstance card, List<BattleRow> options) {
            out.println("\nChoose a row for " + card.card().getName() + ":");
            for (int i=0;i<options.size();i++) out.println("  " + (i+1) + ". " + options.get(i));
            return options.get(readInt("Row number: ", 1, options.size()) - 1);
        }
        public CardInstance chooseRevival(gwint.Match match, Player self, List<CardInstance> options) {
            return pickFrom("Choose a card to revive:", options);
        }
        public CardInstance chooseDecoyTarget(gwint.Match match, Player self, List<CardInstance> options) {
            return pickFrom("Choose a unit to return to hand:", options);
        }
        public CardInstance chooseLeaderDeckCard(gwint.Match match, Player self, List<CardInstance> options, String prompt) { return pickFrom(prompt + ":", options); }
        public CardInstance chooseLeaderDiscardCard(gwint.Match match, Player self, List<CardInstance> options, String prompt) { return pickFrom(prompt + ":", options); }
        public CardInstance chooseLeaderHandCard(gwint.Match match, Player self, List<CardInstance> options, String prompt) { return pickFrom(prompt + ":", options); }
        public void revealCards(gwint.Match match, Player self, List<CardInstance> cards, String prompt) { out.println("\n" + prompt + ":"); for (int i=0;i<cards.size();i++) out.println("  " + (i+1) + ". " + cards.get(i).card().getName()); }

        private CardInstance pickFrom(String prompt, List<CardInstance> options) {
            out.println("\n" + prompt);
            for (int i=0;i<options.size();i++) out.println("  " + (i+1) + ". " + options.get(i).card().getName() + " (" + options.get(i).card().getPower() + ")");
            return options.get(readInt("Card number: ", 1, options.size()) - 1);
        }
        private int readInt(String prompt, int min, int max) {
            while (true) {
                out.print(prompt);
                String line = readLineRaw();
                if (line == null) return min;
                line = line.trim();
                try { int v=Integer.parseInt(line); if (v>=min && v<=max) return v; } catch (NumberFormatException ignored) {}
                out.println("Enter a number between " + min + " and " + max + ".");
            }
        }
        private String readLine(String prompt) { out.print(prompt); return readLineRaw(); }
        private String readLineRaw() { try { return scanner.nextLine(); } catch (Exception e) { return null; } }
    }
}

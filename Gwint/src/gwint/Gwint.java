package gwint;

import gwint.profile.ConsoleProfileMenu;
import gwint.profile.MatchOutcome;
import gwint.profile.PlayerProfile;
import gwint.profile.PlayerSession;
import gwint.profile.ProfileService;
import gwint.story.CompendiumService;
import gwint.story.StoryModeRunner;
import gwint.story.StoryModeService;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;

/**
 * Console or Swing entry point. Run with {@code --seed N} for reproducible AI
 * choices and {@code --preview} to open the Swing card preview after the match.
 */
public final class Gwint {

    private Gwint() {
    }

    static Arguments parseArguments(String[] args) {
        long seed = System.currentTimeMillis();
        boolean gui = false;
        boolean cli = false;
        boolean preview = false;
        boolean help = false;
        String profileName = null;
        String profilesDirectory = null;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--seed".equals(arg) && i + 1 < args.length) {
                try {
                    seed = Long.parseLong(args[i + 1]);
                } catch (NumberFormatException e) {
                    System.out.println("Ignoring invalid seed: " + args[i + 1]);
                }
                i++;
            } else if ("--preview".equals(arg)) {
                preview = true;
            } else if ("--gui".equals(arg)) {
                gui = true;
                cli = false;
            } else if ("--cli".equals(arg) || "--console".equals(arg)) {
                cli = true;
                gui = false;
            } else if ("--profile".equals(arg) && i + 1 < args.length) {
                profileName = args[i + 1];
                i++;
            } else if ("--profiles-dir".equals(arg) && i + 1 < args.length) {
                profilesDirectory = args[i + 1];
                i++;
            } else if ("--help".equals(arg) || "-h".equals(arg)) {
                help = true;
            } else {
                System.out.println("Unknown option: " + arg);
            }
        }
        return new Arguments(gui && !cli, preview, help, seed, profileName, profilesDirectory);
    }

    static void printHelp() {
        System.out.println("Usage: java -jar Gwint.jar [options]");
        System.out.println("  --gui                 run the Swing board");
        System.out.println("  --cli, --console      run the console match (default)");
        System.out.println("  --seed N              reproducible random choices");
        System.out.println("  --preview             show the Swing card preview after the match");
        System.out.println("  --profile NAME        use or create a named profile");
        System.out.println("  --profiles-dir PATH   profile storage directory");
        System.out.println("  --help                show this help");
    }

    public static void main(String[] args) {
        Arguments options = parseArguments(args);
        if (options.help()) {
            printHelp();
            return;
        }

        CardCatalog catalog = CardCatalog.load();
        LeaderCatalog leaders = LeaderCatalog.load();
        Random random = new Random(options.seed());
        Scanner scanner = new Scanner(System.in);

        Path root = options.profilesDirectory() == null
                ? Path.of(System.getProperty("user.home"), ".gwint", "profiles")
                : Path.of(options.profilesDirectory());
        ProfileService profiles = new ProfileService(catalog, leaders, root);
        printWarnings(profiles);

        PlayerSession session = selectSession(profiles, catalog, leaders, scanner,
                options.profileName(), options.gui());

        Path rootDir = options.profilesDirectory() == null
                ? Path.of(System.getProperty("user.home"), ".gwint")
                : Path.of(options.profilesDirectory());
        CompendiumService compendium = new CompendiumService(catalog, leaders, rootDir);
        StoryModeService story = new StoryModeService(catalog, leaders, rootDir);

        if (options.gui()) {
            runGui(catalog, leaders, random, options.seed(), session, options.preview(), compendium, story);
            return;
        }

        runConsoleMenu(scanner, catalog, leaders, session, options.seed(), options, story, compendium, root);
        printWarnings(profiles);
    }

    private static PlayerSession selectSession(ProfileService profiles, CardCatalog catalog,
                                               LeaderCatalog leaders, Scanner scanner,
                                               String profileName, boolean gui) {
        if (profileName != null) {
            PlayerProfile selected = profiles.findByName(profileName);
            if (selected == null) {
                selected = profiles.createProfile(profileName);
                System.out.println("Created profile: " + selected.getName());
            }
            profiles.select(selected.getId());
        } else if (!gui) {
            new ConsoleProfileMenu(profiles, scanner, System.out).select();
        }
        PlayerSession session = new PlayerSession(profiles, catalog, leaders);
        System.out.println("Playing as: " + session.profileName());
        return session;
    }

    private static void runGui(CardCatalog catalog, LeaderCatalog leaders, Random random,
                               long seed, PlayerSession session, boolean preview,
                               CompendiumService compendium, StoryModeService story) {
        // Simple GUI mode selector via Swing dialog
        String[] options = {"Story Mode", "Quick Play (risk-free)", "Compendium", "Quit"};
        int choice = javax.swing.JOptionPane.showOptionDialog(null,
                "Choose mode", "GWINT",
                javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE,
                null, options, options[1]);
        if (choice == 3 || choice == javax.swing.JOptionPane.CLOSED_OPTION) return;
        if (choice == 2) {
            showCompendiumDialog(catalog, leaders, compendium);
            // fall through to quick play after viewing
            choice = javax.swing.JOptionPane.showOptionDialog(null,
                    "Choose mode", "GWINT",
                    javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE,
                    null, options, options[1]);
            if (choice != 1 && choice != 0) return;
        }
        if (choice == 0) {
            runStoryGui(catalog, leaders, random, seed, compendium, story);
            return;
        }

        BoardView view = createBoardView();
        SetupWizard setup = new SetupWizard(catalog, leaders, random, view::dispose, compendium);
        PlayerController human = new SwingPlayerController(setup, view);
        PlayerController unitAi = new UnitFirstAiController(new RandomAiController(random), random);
        PlayerController ai = new DelayedAiController(unitAi, view, 600);
        Match match = new Match(catalog, leaders, human, ai, random, System.out,
                (current, event) -> view.refresh(current));
        Thread game = new Thread(() -> {
            try {
                match.play();
                recordMatch(session, match, seed);
                view.showResult(match.result());
                if (preview) {
                    showPreview(match);
                }
            } catch (SetupWizard.Cancelled cancelled) {
                view.dispose();
            }
        }, "gwint-game");
        game.start();
    }

    private static void showCompendiumDialog(CardCatalog catalog, LeaderCatalog leaders, CompendiumService compendium) {
        StringBuilder sb = new StringBuilder();
        sb.append("Unlocked cards: ").append(compendium.compendium().cardSet().size()).append("\n");
        sb.append("Unlocked leaders: ").append(compendium.compendium().leaderSet().size()).append("\n\n");
        for (Karta.Faction f : catalog.playableFactions()) {
            sb.append(StoryModeRunner.UiName.faction(f)).append(": ")
                    .append(compendium.unlockedCardsForFaction(f).size()).append(" cards, ")
                    .append(compendium.unlockedLeadersForFaction(f).size()).append(" leaders\n");
        }
        javax.swing.JOptionPane.showMessageDialog(null, sb.toString(), "Global Compendium", javax.swing.JOptionPane.INFORMATION_MESSAGE);
    }

    private static void runStoryGui(CardCatalog catalog, LeaderCatalog leaders, Random random, long seed,
                                    CompendiumService compendium, StoryModeService story) {
        // GUI Story Mode: run via console-like dialogs for now (minimal, safe).
        // Full board play uses existing Swing flow per encounter.
        gwint.story.StoryRunState run = story.loadRun();
        if (run == null) {
            List<Karta.Faction> factions = catalog.playableFactions();
            String[] names = factions.stream().map(StoryModeRunner.UiName::faction).toArray(String[]::new);
            int pick = javax.swing.JOptionPane.showOptionDialog(null, "Choose faction for Story Mode run (one faction per run).",
                    "Story Mode", javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, names, names[0]);
            if (pick < 0) return;
            run = story.newRun(factions.get(pick));
        } else {
            int resume = javax.swing.JOptionPane.showConfirmDialog(null,
                    "Resume active run? (" + StoryModeRunner.UiName.faction(run.getFaction()) + ", Act " + run.getAct() + ")\nNo = abandon and start new.",
                    "Story Mode", javax.swing.JOptionPane.YES_NO_OPTION);
            if (resume != javax.swing.JOptionPane.YES_OPTION) {
                story.deleteRun();
                List<Karta.Faction> factions = catalog.playableFactions();
                String[] names = factions.stream().map(StoryModeRunner.UiName::faction).toArray(String[]::new);
                int pick = javax.swing.JOptionPane.showOptionDialog(null, "Choose faction for Story Mode run.",
                        "Story Mode", javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, names, names[0]);
                if (pick < 0) return;
                run = story.newRun(factions.get(pick));
            }
        }
        final gwint.story.StoryRunState runState = run;
        Thread t = new Thread(() -> runStoryGuiLoop(catalog, leaders, random, seed, compendium, story, runState), "gwint-story");
        t.start();
    }

    private static void runStoryGuiLoop(CardCatalog catalog, LeaderCatalog leaders, Random random, long seed,
                                        CompendiumService compendium, StoryModeService story, gwint.story.StoryRunState run) {
        while (true) {
            gwint.story.StoryActsConfig.Act act = story.currentAct(run);
            if (act == null) { story.deleteRun(); showMsg("Story run corrupted. Deleted."); return; }
            gwint.story.CardTier minTier = act.minTier();
            if (story.isBankrupt(run, minTier)) {
                showMsg("Run Defeat (Bankruptcy). Your deck cannot satisfy the minimum wager/22-unit rule.");
                story.deleteRun(); return;
            }
            // leader switch
            List<Leader> unlocked = story.unlockedLeaders(run);
            if (unlocked.size() > 1) {
                String[] names = new String[unlocked.size() + 1];
                for (int i=0;i<unlocked.size();i++) names[i] = unlocked.get(i).getName() + (unlocked.get(i).getId()==run.getCurrentLeaderId()?" (current)":"");
                names[unlocked.size()] = "Keep current";
                int pick = javax.swing.JOptionPane.showOptionDialog(null, "Switch leader?", "Story Mode",
                        javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, names, names[names.length-1]);
                if (pick >= 0 && pick < unlocked.size()) { run.setCurrentLeaderId(unlocked.get(pick).getId()); story.saveRun(run); }
            }
            // wager
            List<CardInstance> deck = story.deckInstancesUnshuffled(run, gwint.engine.InstanceIdSource.sequential());
            List<CardInstance> eligible = gwint.story.WagerManager.eligibleWagers(deck, minTier);
            if (eligible.isEmpty()) { showMsg("No eligible wager. Bankruptcy."); story.deleteRun(); return; }
            String[] wagerNames = new String[eligible.size()];
            for (int i=0;i<eligible.size();i++) { Karta k=eligible.get(i).card(); wagerNames[i]=k.getName()+" ["+gwint.story.CardTier.of(k)+"]"; }
            int wPick = javax.swing.JOptionPane.showOptionDialog(null,
                    act.getName()+" - "+story.encounterLabel(run)+"\nMin wager: "+minTier+"\nChoose card to wager:",
                    "Wager", javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, wagerNames, wagerNames[0]);
            if (wPick < 0) { story.saveRun(run); return; }
            CardInstance wager = eligible.get(wPick);

            // opponent
            Karta.Faction oppFaction = (act.getBoss()!=null && story.isBossEncounter(run)) ? act.getBoss().getFaction() : catalog.playableFactions().get(random.nextInt(catalog.playableFactions().size()));
            String oppName = (act.getBoss()!=null && story.isBossEncounter(run)) ? act.getBoss().getName() : ("Opponent ("+StoryModeRunner.UiName.faction(oppFaction)+")");
            if (act.isKnockout()) { oppName = story.encounterLabel(run) + " opponent"; oppFaction = catalog.playableFactions().get(random.nextInt(catalog.playableFactions().size())); }
            DeckList oppDeckList = DeckList.randomDeck(catalog, oppFaction, random);
            List<CardInstance> oppPool = new ArrayList<>();
            for (Karta k : oppDeckList.cards()) oppPool.add(new CardInstance(k, gwint.engine.InstanceIdSource.sequential()));
            CardInstance prize = gwint.story.WagerManager.selectPrize(oppPool, wager, random);
            showMsg("Wager: " + wager.card().getName() + " ["+gwint.story.CardTier.of(wager.card())+"]\nOpponent stakes: " + (prize==null?"nothing":prize.card().getName()+" ["+gwint.story.CardTier.of(prize.card())+"]"));

            // play match on EDT-created board
            boolean won = playStoryMatchGui(catalog, leaders, random, run, story, oppFaction, oppName);
            if (won) {
                story.applyWin(run, wager, prize);
                if (act.isKnockout()) {
                    run.setEncounterInAct(run.getEncounterInAct() + 1);
                    if (run.getEncounterInAct() >= act.getEncounters()) {
                        compendium.mergeRunVictory(run);
                        story.deleteRun();
                        showMsg("GRAND TOURNAMENT VICTORY! Your run deck/leaders merged into Global Compendium."); return;
                    } else { story.saveRun(run); showMsg("Knockout victory! Next round."); }
                } else if (story.isBossEncounter(run)) {
                    story.markBossDefeated(run);
                    story.saveRun(run);
                    showMsg("Boss defeated! Leader unlocked. Unlocked: " + unlockedNames(story, run));
                } else {
                    story.advanceAfterVictory(run); story.saveRun(run);
                    showMsg("Victory! Card won: " + (prize==null?"none":prize.card().getName()));
                }
            } else {
                story.applyLoss(run, wager);
                if (story.isBankrupt(run, story.minTierForCurrentAct(run)) || (story.currentAct(run)!=null && story.currentAct(run).isKnockout())) {
                    story.deleteRun(); showMsg("Run Defeat. Lost card: " + wager.card().getName()); return;
                }
                story.saveRun(run);
                showMsg("Defeat. Lost card permanently: " + wager.card().getName() + ". You may continue.");
            }
        }
    }

    private static boolean playStoryMatchGui(CardCatalog catalog, LeaderCatalog leaders, Random random,
                                             gwint.story.StoryRunState run, StoryModeService story,
                                             Karta.Faction oppFaction, String oppName) {
        AtomicReference<BoardView> ref = new AtomicReference<>();
        try { SwingUtilities.invokeAndWait(() -> ref.set(new BoardView())); }
        catch (Exception e) { throw new RuntimeException(e); }
        BoardView view = ref.get();
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final boolean[] won = {false};
        StoryGuiController human = new StoryGuiController(view, run, story);
        PlayerController unitAi = new UnitFirstAiController(new RandomAiController(random), random);
        PlayerController ai = new DelayedAiController(new StoryModeRunner.NamedController(oppName, unitAi), view, 600);
        DeckList humanDeck = story.deckForRun(run);
        Leader humanLeader = story.currentLeader(run);
        DeckList aiDeck = DeckList.randomDeck(catalog, oppFaction, random);
        Leader aiLeader = leaders.forFaction(oppFaction).get(random.nextInt(leaders.forFaction(oppFaction).size()));
        Match.PrebuiltSetup[] prebuilt = new Match.PrebuiltSetup[] {
                new Match.PrebuiltSetup(run.getFaction(), humanDeck, humanLeader),
                new Match.PrebuiltSetup(oppFaction, aiDeck, aiLeader)
        };
        Match match = new Match(catalog, leaders, human, ai, random, System.out,
                (current, event) -> view.refresh(current), prebuilt);
        Thread game = new Thread(() -> {
            try {
                match.play();
                won[0] = match.players()[0].getRoundWins() > match.players()[1].getRoundWins();
                view.showResult(match.result());
            } catch (Exception e) {
                System.out.println("[story gui] " + e);
            } finally {
                latch.countDown();
            }
        }, "gwint-story-match");
        game.start();
        try { latch.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        try { SwingUtilities.invokeAndWait(view::dispose); } catch (Exception ignored) {}
        return won[0];
    }

    private static String unlockedNames(StoryModeService story, gwint.story.StoryRunState run) {
        List<String> n = new ArrayList<>();
        for (Leader l : story.unlockedLeaders(run)) n.add(l.getName());
        return String.join(", ", n);
    }

    private static void showMsg(String msg) {
        try { SwingUtilities.invokeAndWait(() -> javax.swing.JOptionPane.showMessageDialog(null, msg)); }
        catch (Exception e) { System.out.println(msg); }
    }

    private static BoardView createBoardView() {
        AtomicReference<BoardView> reference = new AtomicReference<>();
        try {
            SwingUtilities.invokeAndWait(() -> reference.set(new BoardView()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while creating the board", e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Failed to create the board", e);
        }
        return reference.get();
    }

    private static void runConsoleMenu(Scanner scanner, CardCatalog catalog,
                                       LeaderCatalog leaders, PlayerSession session,
                                       long seed, Arguments arguments,
                                       StoryModeService story, CompendiumService compendium,
                                       Path profilesRoot) {
        System.out.println();
        System.out.println("=== GWINT ===");
        System.out.println("1. Story Mode");
        System.out.println("2. Quick Play (risk-free)");
        System.out.println("3. Compendium");
        System.out.println("4. Quit");
        while (true) {
            System.out.print("Choice: ");
            System.out.flush();
            String line;
            try { line = scanner.nextLine(); } catch (Exception e) { return; }
            if (line == null) return;
            line = line.trim();
            switch (line) {
                case "1" -> {
                    new StoryModeRunner(catalog, leaders, story, compendium, scanner, System.out, new Random(seed)).run();
                    return;
                }
                case "2" -> {
                    runQuickPlayConsole(scanner, catalog, leaders, session, seed, arguments, compendium);
                    return;
                }
                case "3" -> {
                    showCompendiumConsole(catalog, leaders, compendium);
                    System.out.println();
                    System.out.println("1. Story Mode");
                    System.out.println("2. Quick Play (risk-free)");
                    System.out.println("3. Compendium");
                    System.out.println("4. Quit");
                }
                case "4", "q", "quit", "exit" -> { return; }
                default -> System.out.println("Enter 1-4.");
            }
        }
    }

    private static void runQuickPlayConsole(Scanner scanner, CardCatalog catalog,
                                            LeaderCatalog leaders, PlayerSession session,
                                            long seed, Arguments arguments,
                                            CompendiumService compendium) {
        PlayerController human = new ConsoleHumanController(scanner, System.out, session, compendium);
        PlayerController ai = new UnitFirstAiController(new RandomAiController(new Random(seed)), new Random(seed));
        Match match = new Match(catalog, leaders, human, ai, new Random(seed), System.out);
        match.play();
        recordMatch(session, match, seed);
        if (arguments.preview()) {
            showPreview(match);
        }
    }

    private static void showCompendiumConsole(CardCatalog catalog, LeaderCatalog leaders,
                                              CompendiumService compendium) {
        System.out.println("\n=== Global Compendium ===");
        System.out.println("Unlocked cards: " + compendium.compendium().cardSet().size());
        System.out.println("Unlocked leaders: " + compendium.compendium().leaderSet().size());
        for (Karta.Faction f : catalog.playableFactions()) {
            List<Karta> unlocked = compendium.unlockedCardsForFaction(f);
            List<Leader> unlockedLeaders = compendium.unlockedLeadersForFaction(f);
            System.out.println("\n" + StoryModeRunner.UiName.faction(f) + ": " + unlocked.size() + " cards, " + unlockedLeaders.size() + " leaders unlocked");
            for (Leader l : unlockedLeaders) {
                System.out.println("  [Leader] " + l.getName());
            }
            for (Karta k : unlocked) {
                System.out.println("  - " + k.getName() + " [" + gwint.story.CardTier.of(k) + "]");
            }
        }
    }

    private static void recordMatch(PlayerSession session, Match match, long seed) {
        if (session == null) {
            return;
        }
        Player you = match.players()[0];
        Player opponent = match.players()[1];
        MatchOutcome outcome = you.getRoundWins() > opponent.getRoundWins()
                ? MatchOutcome.WIN
                : you.getRoundWins() < opponent.getRoundWins()
                        ? MatchOutcome.LOSS : MatchOutcome.DRAW;
        session.recordMatch(outcome, opponent.getName(), you.getRoundWins(),
                opponent.getRoundWins(), seed);
    }

    private static void showPreview(Match match) {
        List<Karta> cards = new ArrayList<>();
        Player player = match.players()[0];
        for (CardInstance ci : player.getDeck()) {
            cards.add(ci.card());
        }
        for (CardInstance ci : player.getHand()) {
            cards.add(ci.card());
        }
        for (CardInstance ci : player.boardCards()) {
            cards.add(ci.card());
        }
        GraphicView.pokaz(cards);
    }

    private static void printWarnings(ProfileService profiles) {
        for (String warning : profiles.drainWarnings()) {
            System.out.println("[profiles] " + warning);
        }
    }

    record Arguments(boolean gui, boolean preview, boolean help, long seed,
                     String profileName, String profilesDirectory) {
    }
}

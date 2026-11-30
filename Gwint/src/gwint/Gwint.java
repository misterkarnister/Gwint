package gwint;

import gwint.profile.ConsoleProfileMenu;
import gwint.profile.MatchOutcome;
import gwint.profile.PlayerProfile;
import gwint.profile.PlayerSession;
import gwint.profile.ProfileService;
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

        if (options.gui()) {
            runGui(catalog, leaders, random, options.seed(), session, options.preview());
            return;
        }

        PlayerController human = new ConsoleHumanController(scanner, System.out, session);
        PlayerController ai = new RandomAiController(random);
        Match match = new Match(catalog, leaders, human, ai, random, System.out);
        match.play();
        recordMatch(session, match, options.seed());
        printWarnings(profiles);

        if (options.preview()) {
            showPreview(match);
        }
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
                               long seed, PlayerSession session, boolean preview) {
        BoardView view = createBoardView();
        SetupWizard setup = new SetupWizard(catalog, leaders, random, view::dispose);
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

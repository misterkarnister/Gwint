package gwint;

import gwint.profile.ConsoleProfileMenu;
import gwint.profile.MatchOutcome;
import gwint.profile.PlayerProfile;
import gwint.profile.PlayerSession;
import gwint.profile.ProfileService;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Scanner;

/**
 * Console entry point. Run with {@code --seed N} for reproducible AI choices
 * and {@code --preview} to open the Swing card preview after the match.
 */
public final class Gwint {

    private Gwint() {
    }

    public static void main(String[] args) {
        long seed = System.currentTimeMillis();
        boolean preview = false;
        String profileName = null;
        String profilesDirectory = null;
        for (int i = 0; i < args.length; i++) {
            if ("--seed".equals(args[i]) && i + 1 < args.length) {
                try {
                    seed = Long.parseLong(args[i + 1]);
                } catch (NumberFormatException e) {
                    System.out.println("Ignoring invalid seed: " + args[i + 1]);
                }
                i++;
            } else if ("--preview".equals(args[i])) {
                preview = true;
            } else if ("--profile".equals(args[i]) && i + 1 < args.length) {
                profileName = args[i + 1];
                i++;
            } else if ("--profiles-dir".equals(args[i]) && i + 1 < args.length) {
                profilesDirectory = args[i + 1];
                i++;
            }
        }

        CardCatalog catalog = CardCatalog.load();
        LeaderCatalog leaders = LeaderCatalog.load();
        Random random = new Random(seed);
        Scanner scanner = new Scanner(System.in);

        Path root = profilesDirectory == null
                ? Path.of(System.getProperty("user.home"), ".gwint", "profiles")
                : Path.of(profilesDirectory);
        ProfileService profiles = new ProfileService(catalog, leaders, root);
        printWarnings(profiles);

        if (profileName != null) {
            PlayerProfile selected = profiles.findByName(profileName);
            if (selected == null) {
                selected = profiles.createProfile(profileName);
                System.out.println("Created profile: " + selected.getName());
            }
            profiles.select(selected.getId());
        } else {
            new ConsoleProfileMenu(profiles, scanner, System.out).select();
        }

        PlayerSession session = new PlayerSession(profiles, catalog, leaders);
        System.out.println("Playing as: " + session.profileName());

        PlayerController human = new ConsoleHumanController(scanner, System.out, session);
        PlayerController ai = new RandomAiController(random);
        Match match = new Match(catalog, leaders, human, ai, random, System.out);
        match.play();

        Player you = match.players()[0];
        Player opponent = match.players()[1];
        MatchOutcome outcome = you.getRoundWins() > opponent.getRoundWins()
                ? MatchOutcome.WIN
                : you.getRoundWins() < opponent.getRoundWins()
                        ? MatchOutcome.LOSS : MatchOutcome.DRAW;
        session.recordMatch(outcome, opponent.getName(), you.getRoundWins(),
                opponent.getRoundWins(), seed);
        printWarnings(profiles);

        if (preview) {
            List<Karta> cards = new ArrayList<>();
            for (CardInstance ci : you.getDeck()) {
                cards.add(ci.card());
            }
            for (CardInstance ci : you.getHand()) {
                cards.add(ci.card());
            }
            for (CardInstance ci : you.boardCards()) {
                cards.add(ci.card());
            }
            GraphicView.pokaz(cards);
        }
    }

    private static void printWarnings(ProfileService profiles) {
        for (String warning : profiles.drainWarnings()) {
            System.out.println("[profiles] " + warning);
        }
    }
}

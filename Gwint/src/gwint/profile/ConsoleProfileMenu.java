package gwint.profile;

import java.io.PrintStream;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

public final class ConsoleProfileMenu {

    private final ProfileService service;
    private final Scanner scanner;
    private final PrintStream out;

    public ConsoleProfileMenu(ProfileService service, Scanner scanner, PrintStream out) {
        this.service = service;
        this.scanner = scanner;
        this.out = out;
    }

    public PlayerProfile select() {
        out.println("\n=== Player profiles ===");
        printProfiles();
        printHelp();
        while (true) {
            String line = prompt("profile> ");
            if (line == null || line.isBlank()) {
                return service.active();
            }
            String[] parts = line.trim().split("\\s+");
            switch (parts[0].toLowerCase(Locale.ROOT)) {
                case "list" -> printProfiles();
                case "help" -> printHelp();
                case "quit", "continue", "exit" -> {
                    return service.active();
                }
                case "use" -> {
                    PlayerProfile profile = profileFromArgument(parts);
                    if (profile != null) {
                        service.select(profile.getId());
                        out.println("Active profile: " + profile.getName());
                        return profile;
                    }
                }
                case "new" -> {
                    String name = prompt("Profile name: ");
                    if (name == null || name.isBlank()) {
                        out.println("Cancelled.");
                        break;
                    }
                    PlayerProfile created = service.createProfile(name);
                    service.select(created.getId());
                    out.println("Created profile: " + created.getName());
                    printProfiles();
                    return created;
                }
                case "rename" -> {
                    PlayerProfile profile = profileFromArgument(parts);
                    if (profile != null) {
                        String name = prompt("New name: ");
                        if (name != null && !name.isBlank()) {
                            service.rename(profile.getId(), name);
                            out.println("Renamed profile.");
                            printProfiles();
                        }
                    }
                }
                case "delete" -> {
                    PlayerProfile profile = profileFromArgument(parts);
                    if (profile != null) {
                        try {
                            service.delete(profile.getId());
                            out.println("Deleted profile: " + profile.getName());
                            printProfiles();
                        } catch (IllegalArgumentException e) {
                            out.println(e.getMessage());
                        }
                    }
                }
                default -> {
                    PlayerProfile profile = profileByNumber(parts[0]);
                    if (profile != null) {
                        service.select(profile.getId());
                        out.println("Active profile: " + profile.getName());
                        return profile;
                    }
                    out.println("Unknown command: " + parts[0]);
                    printHelp();
                }
            }
        }
    }

    private void printProfiles() {
        List<PlayerProfile> profiles = service.profiles();
        for (int i = 0; i < profiles.size(); i++) {
            PlayerProfile profile = profiles.get(i);
            String marker = profile.getId().equals(service.active().getId()) ? "*" : " ";
            out.println("  " + marker + " " + (i + 1) + ". " + profile.getName()
                    + " (" + profile.getStats().getMatches() + " matches)");
        }
    }

    private void printHelp() {
        out.println("Commands: <number>, new, use <number>, rename <number>,"
                + " delete <number>, list, help, quit");
        out.println("Press Enter or type quit to continue with the active profile.");
    }

    private PlayerProfile profileFromArgument(String[] parts) {
        if (parts.length < 2) {
            out.println("Enter a profile number.");
            return null;
        }
        return profileByNumber(parts[1]);
    }

    private PlayerProfile profileByNumber(String token) {
        try {
            int index = Integer.parseInt(token) - 1;
            List<PlayerProfile> profiles = service.profiles();
            if (index >= 0 && index < profiles.size()) {
                return profiles.get(index);
            }
            out.println("No profile with number " + token);
        } catch (NumberFormatException e) {
            out.println("Invalid profile number: " + token);
        }
        return null;
    }

    private String prompt(String message) {
        out.print(message);
        out.flush();
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine();
    }
}

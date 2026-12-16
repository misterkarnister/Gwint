package gwint;

import gwint.engine.Ability;
import gwint.engine.BattleRow;
import gwint.engine.StrengthBreakdown;
import gwint.engine.WeatherType;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JProgressBar;

final class UiTheme {

    static final Color BACKGROUND = new Color(25, 22, 20);
    static final Color PANEL = new Color(45, 38, 32);
    static final Color PANEL_LIGHT = new Color(62, 52, 43);
    static final Color WOOD = new Color(68, 45, 31);
    static final Color WOOD_DARK = new Color(30, 21, 16);
    static final Color GOLD = new Color(214, 174, 96);
    static final Color GOLD_LIGHT = new Color(255, 221, 143);
    static final Color GOLD_DIM = new Color(126, 98, 52);
    static final Color BLUE = new Color(42, 88, 150);
    static final Color RED = new Color(150, 42, 48);
    static final Color CRIMSON = new Color(178, 43, 58);
    static final Color TEXT = new Color(238, 230, 214);
    static final Color TEXT_DIM = new Color(190, 180, 164);
    static final Color MUTED = TEXT_DIM;
    static final Color UNIT = new Color(112, 169, 211);
    static final Color SPECIAL = new Color(181, 120, 196);
    static final Color BUFF = new Color(86, 196, 104);
    static final Color NERF = new Color(226, 82, 72);
    static final Color FROST = new Color(130, 196, 232);
    static final Color FOG = new Color(156, 156, 176);
    static final Color RAIN = new Color(92, 132, 214);
    static final Color WEATHER_FROST_BORDER = new Color(91, 200, 255);
    static final Color WEATHER_FROST_GLOW = new Color(140, 224, 255, 55);
    static final Color WEATHER_FOG_BORDER = new Color(168, 181, 194);
    static final Color WEATHER_FOG_GLOW = new Color(200, 210, 220, 45);
    static final Color WEATHER_RAIN_BORDER = new Color(43, 91, 158);
    static final Color WEATHER_RAIN_GLOW = new Color(63, 120, 201, 50);
    static final Color WEATHER_STORM_BORDER = new Color(84, 114, 168);
    static final Color WEATHER_STORM_GLOW = new Color(84, 114, 168, 48);

    private UiTheme() {
    }

    static void fitToScreen(Window window, Dimension preferred) {
        if (preferred.width <= 0 || preferred.height <= 0) {
            return;
        }
        Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        int availableWidth = Math.max(1, bounds.width - 16);
        int availableHeight = Math.max(1, bounds.height - 16);
        double scale = Math.min(1.0, Math.min(availableWidth / (double) preferred.width,
                availableHeight / (double) preferred.height));
        int width = Math.min(availableWidth,
                Math.max(480, (int) Math.round(preferred.width * scale)));
        int height = Math.min(availableHeight,
                Math.max(360, (int) Math.round(preferred.height * scale)));
        window.setSize(width, height);
        window.setLocation(bounds.x + (bounds.width - width) / 2,
                bounds.y + (bounds.height - height) / 2);
    }

    static void styleDialog(JDialog dialog, JComponent body, Dimension size) {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(WOOD);
        root.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        root.add(body, BorderLayout.CENTER);
        dialog.setContentPane(root);
        fitToScreen(dialog, size);
    }

    static String faction(Karta.Faction faction) {
        if (faction == null) {
            return "";
        }
        return switch (faction) {
            case KROLESTWO_POLNOCY -> "Northern Kingdoms";
            case SCOIATEL -> "Scoia'tael";
            case POTWORY -> "Monsters";
            case KROLENSTWO_NILFGARDU -> "Nilfgaard";
            case SKELLIGE -> "Skellige";
            case NEUTRAL -> "Neutral";
        };
    }

    static String passive(Karta.Faction faction) {
        if (faction == null) {
            return "";
        }
        return switch (faction) {
            case KROLESTWO_POLNOCY -> "Disciplined formations and steadfast infantry. A reliable, straightforward style.";
            case SCOIATEL -> "Agile scouts and ambush tactics. Rewards careful positioning and timing.";
            case POTWORY -> "Relentless swarms and monstrous survivors. Builds pressure through numbers.";
            case KROLENSTWO_NILFGARDU -> "Spies and calculated control. Turns information into overwhelming advantage.";
            case SKELLIGE -> "Resilient raiders from the isles. Favors bold pressure and endurance.";
            case NEUTRAL -> "No faction bonus.";
        };
    }

    static String rowName(BattleRow row) {
        if (row == null) {
            return "Special";
        }
        return switch (row) {
            case MELEE -> "Close Combat";
            case RANGED -> "Ranged";
            case SIEGE -> "Siege";
        };
    }

    static String rowName(Karta.Row row) {
        if (row == null || row == Karta.Row.OTHER) {
            return "Special";
        }
        return row.displayName();
    }

    static Color weatherColor(WeatherType type) {
        if (type == null) {
            return MUTED;
        }
        return switch (type) {
            case BITING_FROST -> FROST;
            case IMPENETRABLE_FOG -> FOG;
            case TORRENTIAL_RAIN -> RAIN;
        };
    }

    static String weatherName(WeatherType type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case BITING_FROST -> "Biting Frost";
            case IMPENETRABLE_FOG -> "Impenetrable Fog";
            case TORRENTIAL_RAIN -> "Torrential Rain";
        };
    }

    static List<String> abilityBadges(Karta karta) {
        List<String> badges = new ArrayList<>();
        if (karta == null) {
            return badges;
        }
        for (Ability ability : karta.abilities()) {
            if (ability == Ability.HERO) {
                continue;
            }
            badges.add(switch (ability) {
                case AGILE -> "Z";
                case SPY -> "S";
                case MEDIC -> "M";
                case TIGHT_BOND -> "B";
                case MORALE_BOOST -> "MO";
                case COMMANDERS_HORN -> "CH";
                case MUSTER -> "G";
                case SCORCH_GLOBAL, SCORCH_MELEE, SCORCH_RANGED, SCORCH_SIEGE -> "SC";
                case DECOY -> "D";
                case BITING_FROST -> "F";
                case IMPENETRABLE_FOG -> "MG";
                case TORRENTIAL_RAIN -> "R";
                case SKELLIGE_STORM -> "ST";
                case CLEAR_WEATHER -> "C";
                case MARDROEME -> "MA";
                case BERSERKER -> "BE";
                case SUMMON_AVENGER -> "A";
                case HERO -> "";
            });
        }
        return badges;
    }

    static String abilityBadge(Karta karta) {
        List<String> badges = abilityBadges(karta);
        return badges.isEmpty() ? "?" : String.join("", badges);
    }

    static boolean hasAbilityBadge(Karta karta) {
        return karta != null && !abilityBadges(karta).isEmpty();
    }

    static Color abilityColor(Ability ability) {
        if (ability == null) {
            return GOLD;
        }
        return switch (ability) {
            case MEDIC, MORALE_BOOST, TIGHT_BOND -> BUFF;
            case SPY, DECOY, MUSTER -> SPECIAL;
            case SCORCH_GLOBAL, SCORCH_MELEE, SCORCH_RANGED, SCORCH_SIEGE,
                    BERSERKER, SUMMON_AVENGER -> CRIMSON;
            case BITING_FROST, IMPENETRABLE_FOG, TORRENTIAL_RAIN,
                    SKELLIGE_STORM, CLEAR_WEATHER, MARDROEME -> FROST;
            case AGILE, COMMANDERS_HORN, HERO -> GOLD;
        };
    }

    static String abilityDescription(Ability ability) {
        if (ability == null) {
            return "";
        }
        return switch (ability) {
            case AGILE -> "May be placed in Close Combat or Ranged.";
            case HERO -> "Hero: immune to Weather, Commander's Horn, Tight Bond, Morale Boost, "
                    + "Scorch, Decoy and Medic.";
            case SPY -> "Placed on the opponent's board and draws 2 cards.";
            case MEDIC -> "Revives a non-Hero unit from your Graveyard.";
            case TIGHT_BOND -> "Power is multiplied by the number of matching units in this row.";
            case MORALE_BOOST -> "Adds +1 power to every other non-Hero unit in the same row.";
            case COMMANDERS_HORN -> "Doubles the power of non-Hero units in this row.";
            case MUSTER -> "Summons all matching copies from your deck and hand.";
            case SCORCH_GLOBAL -> "Destroys the strongest non-Hero unit(s) on both sides.";
            case SCORCH_MELEE -> "If the enemy Close Combat row has at least 10 power, destroys "
                    + "its strongest non-Hero unit(s).";
            case SCORCH_RANGED -> "If the enemy Ranged row has at least 10 power, destroys "
                    + "its strongest non-Hero unit(s).";
            case SCORCH_SIEGE -> "If the enemy Siege row has at least 10 power, destroys "
                    + "its strongest non-Hero unit(s).";
            case DECOY -> "Swaps with a non-Hero unit on your board; that unit returns to your hand.";
            case BITING_FROST -> "Reduces all non-Hero units in Close Combat to 1 power.";
            case IMPENETRABLE_FOG -> "Reduces all non-Hero units in Ranged to 1 power.";
            case TORRENTIAL_RAIN -> "Reduces all non-Hero units in Siege to 1 power.";
            case SKELLIGE_STORM -> "Applies Impenetrable Fog and Torrential Rain.";
            case CLEAR_WEATHER -> "Removes all weather cards from the board.";
            case MARDROEME -> "Transforms Berserkers in the selected row and occupies its special slot.";
            case BERSERKER -> "Transformed by Mardroeme placed in the same row.";
            case SUMMON_AVENGER -> "Summons its Avenger token after the round's board is cleared.";
        };
    }

    static String abilityDescriptions(Karta karta) {
        if (karta == null || karta.abilities().isEmpty()) {
            return "none";
        }
        List<String> lines = new ArrayList<>();
        for (Ability ability : karta.abilities()) {
            lines.add(ability.displayName() + " - " + abilityDescription(ability));
        }
        return String.join("<br>", lines);
    }

    static String abilityDescriptionLines(Karta karta) {
        if (karta == null || karta.abilities().isEmpty()) {
            return "none";
        }
        List<String> lines = new ArrayList<>();
        for (Ability ability : karta.abilities()) {
            lines.add("- " + ability.displayName() + " - " + abilityDescription(ability));
        }
        return String.join("\n", lines);
    }

    static String cardTooltip(Karta karta, StrengthBreakdown breakdown, String rowEffects) {
        if (karta == null) {
            return "";
        }
        StringBuilder tooltip = new StringBuilder("<html>");
        tooltip.append("<b>").append(escapeHtml(karta.getName())).append("</b>");
        if (karta.isHero()) {
            tooltip.append(" [HERO]");
        }
        tooltip.append("<br>Row: ").append(escapeHtml(rowName(karta.getRow())));
        int base = karta.baseStrength();
        tooltip.append("<br>Strength: ").append(base);
        if (breakdown != null && breakdown.finalStrength() != base) {
            tooltip.append(" -> ").append(breakdown.finalStrength());
        }
        if (breakdown != null) {
            for (String tag : breakdown.tags()) {
                tooltip.append("<br>").append(escapeHtml(tag));
            }
        }
        tooltip.append("<br>Abilities: ").append(abilityDescriptions(karta));
        if (rowEffects != null && !rowEffects.isBlank()) {
            tooltip.append("<br>Row effects: ").append(escapeHtml(rowEffects));
        }
        return tooltip.append("</html>").toString();
    }

    private static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static Color typeColor(Karta.Type type) {
        if (type == null) {
            return TEXT;
        }
        return switch (type) {
            case NORMAL -> UNIT;
            case HERO -> GOLD_LIGHT;
            case SPECIAL -> SPECIAL;
        };
    }

    static String typeLabel(Karta.Type type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case NORMAL -> "Unit";
            case HERO -> "Hero";
            case SPECIAL -> "Special";
        };
    }

    static void styleButton(JButton button) {
        styleButton(button, GOLD);
    }

    static void styleButton(JButton button, Color accent) {
        button.setFont(new Font("SansSerif", Font.BOLD, 13));
        button.setBackground(PANEL_LIGHT);
        button.setForeground(GOLD_LIGHT);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(accent, 1),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)));
        button.setFocusPainted(false);
        button.setOpaque(true);
    }

    static void styleProgress(JProgressBar bar) {
        bar.setStringPainted(true);
        bar.setFont(new Font("SansSerif", Font.BOLD, 12));
        bar.setBackground(WOOD_DARK);
        bar.setForeground(GOLD);
        bar.setBorder(BorderFactory.createLineBorder(GOLD, 1));
    }
}

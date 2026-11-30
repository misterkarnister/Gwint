package gwint;

import static org.junit.Assert.assertTrue;

import gwint.engine.Ability;
import gwint.engine.StrengthBreakdown;
import org.junit.Test;

public class UiThemeTest {

    @Test
    public void formatsAbilityBadgesAndRichTooltips() {
        CardCatalog catalog = CardCatalog.load();
        Karta medic = catalog.all().stream()
                .filter(card -> card.abilities().contains(Ability.MEDIC))
                .findFirst().orElseThrow();
        StrengthBreakdown breakdown = new StrengthBreakdown(
                1, medic.getName(), 5, true, 0, 0, false, false, 1);

        assertTrue(UiTheme.abilityBadges(medic).contains("M"));
        assertTrue(UiTheme.abilityDescription(Ability.MEDIC).contains("Revive"));
        assertTrue(UiTheme.abilityDescriptions(medic).contains("Medic - Revives"));
        assertTrue(UiTheme.abilityDescriptionLines(medic).contains("- Medic - Revives"));
        assertTrue(UiTheme.abilityDescriptionLines(medic).contains("\n"));

        String tooltip = UiTheme.cardTooltip(medic, breakdown, "Horn x2");
        assertTrue(tooltip.startsWith("<html>"));
        assertTrue(tooltip.contains(medic.getName()));
        assertTrue(tooltip.contains("Weather -&gt; 1"));
        assertTrue(tooltip.contains("Abilities: "));
        assertTrue(tooltip.contains("Row effects: Horn x2"));
    }
}

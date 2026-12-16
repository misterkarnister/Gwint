package gwint.story;

import gwint.Karta;
import gwint.engine.Ability;
import java.util.Set;

/** Value tier for ante/wager rules. */
public enum CardTier {
    COMMON(1),
    RARE(2),
    HERO(3);

    private final int rank;

    CardTier(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    public static CardTier fromString(String raw) {
        if (raw == null) return null;
        for (CardTier t : values()) {
            if (t.name().equalsIgnoreCase(raw.trim())) return t;
        }
        return null;
    }

    public static CardTier of(Karta card) {
        if (card == null) return COMMON;
        CardTier explicit = fromString(card.getTierRaw());
        if (explicit != null) return explicit;
        // fallback classification
        if (card.getType() == Karta.Type.HERO || card.abilities().contains(Ability.HERO)) {
            return HERO;
        }
        if (card.getType() == Karta.Type.SPECIAL) {
            String name = card.getName();
            if ("Decoy".equals(name) || "Commander's Horn".equals(name) || "Scorch".equals(name)) {
                return RARE;
            }
            return COMMON;
        }
        int power = card.getPower();
        Set<Ability> ab = card.abilities();
        boolean strong = ab.contains(Ability.SPY) || ab.contains(Ability.MEDIC)
                || ab.contains(Ability.SCORCH_MELEE) || ab.contains(Ability.SCORCH_RANGED)
                || ab.contains(Ability.SCORCH_SIEGE) || ab.contains(Ability.SCORCH_GLOBAL)
                || ab.contains(Ability.MUSTER) || ab.contains(Ability.TIGHT_BOND)
                || ab.contains(Ability.COMMANDERS_HORN) || ab.contains(Ability.SUMMON_AVENGER);
        if (power >= 8 || strong) return RARE;
        return COMMON;
    }

    public boolean atLeast(CardTier other) {
        return this.rank >= (other == null ? 1 : other.rank);
    }
}

package gwint;

import gwint.engine.BattleRow;
import gwint.engine.WeatherType;
import java.util.Locale;
import java.util.Optional;

/** Known leader ability ids from leaders.json and their gameplay behavior. */
public enum LeaderAbility {
    NONE(false, false),

    // Northern Realms (Foltest)
    NR_FOLTEST_FOG(true, false),
    NR_FOLTEST_CLEAR_WEATHER(true, false),
    NR_FOLTEST_HORN_SIEGE(true, false),
    NR_FOLTEST_SCORCH_SIEGE(true, false),
    NR_FOLTEST_SCORCH_RANGED(true, false),

    // Nilfgaard (Emhyr)
    NG_EMHYR_RAIN(true, false),
    NG_EMHYR_LOOK_3(true, false),
    NG_EMHYR_CANCEL_LEADER(true, false),
    NG_EMHYR_STEAL_DISCARD(true, false),
    NG_EMHYR_INVADER_PASSIVE(false, true),

    // Monsters (Eredin)
    MO_EREDIN_WEATHER(true, false),
    MO_EREDIN_HORN_MELEE(true, false),
    MO_EREDIN_REVIVE_DISCARD(true, false),
    MO_EREDIN_DISCARD2_DRAW1(true, false),
    MO_EREDIN_TREACHEROUS_PASSIVE(false, true),

    // Scoia'tael (Francesca)
    ST_FRANCESCA_FROST(true, false),
    ST_FRANCESCA_HORN_RANGED(true, false),
    ST_FRANCESCA_DAISY_PASSIVE(false, true),
    ST_FRANCESCA_SCORCH_MELEE(true, false),
    ST_FRANCESCA_OPTIMIZE_AGILE(true, false),

    // Skellige
    SK_CRACH_RESTORE_GRAVEYARDS(true, false),
    SK_BRAN_WEATHER_PASSIVE(false, true);

    private final boolean active;
    private final boolean passive;

    LeaderAbility(boolean active, boolean passive) {
        this.active = active;
        this.passive = passive;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isPassive() {
        return passive;
    }

    public static LeaderAbility fromId(String id) {
        if (id == null || id.isBlank()) {
            return NONE;
        }
        try {
            return LeaderAbility.valueOf(id.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }

    public Optional<WeatherType> deckWeatherType() {
        return switch (this) {
            case NR_FOLTEST_FOG -> Optional.of(WeatherType.IMPENETRABLE_FOG);
            case NG_EMHYR_RAIN -> Optional.of(WeatherType.TORRENTIAL_RAIN);
            case ST_FRANCESCA_FROST -> Optional.of(WeatherType.BITING_FROST);
            default -> Optional.empty();
        };
    }

    public boolean isAnyWeatherFromDeck() {
        return this == MO_EREDIN_WEATHER;
    }

    public BattleRow hornRow() {
        return switch (this) {
            case NR_FOLTEST_HORN_SIEGE -> BattleRow.SIEGE;
            case MO_EREDIN_HORN_MELEE -> BattleRow.MELEE;
            case ST_FRANCESCA_HORN_RANGED -> BattleRow.RANGED;
            default -> null;
        };
    }

    public BattleRow scorchRow() {
        return switch (this) {
            case NR_FOLTEST_SCORCH_SIEGE -> BattleRow.SIEGE;
            case NR_FOLTEST_SCORCH_RANGED -> BattleRow.RANGED;
            case ST_FRANCESCA_SCORCH_MELEE -> BattleRow.MELEE;
            default -> null;
        };
    }
}

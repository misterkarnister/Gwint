package gwint.story;

import gwint.CardInstance;
import gwint.Karta;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/** Selects opponent prize based on player's wager and enforces stage minimums. */
public final class WagerManager {

    private WagerManager() {}

    public static final class WagerOption {
        private final CardInstance card;
        private final CardTier tier;
        public WagerOption(CardInstance card, CardTier tier) {
            this.card = card; this.tier = tier;
        }
        public CardInstance card() { return card; }
        public CardTier tier() { return tier; }
    }

    public static boolean isEligible(CardInstance wager, CardTier minTier, long unitCount, long specialCount) {
        if (wager == null) return false;
        CardTier tier = CardTier.of(wager.card());
        if (minTier != null && !tier.atLeast(minTier)) return false;
        // 22-unit bankruptcy rule: if exactly 22 units and has specials, only specials may be wagered
        if (unitCount == 22 && specialCount > 0 && wager.card().getType() != Karta.Type.SPECIAL) {
            return false;
        }
        return true;
    }

    public static List<CardInstance> eligibleWagers(List<CardInstance> runDeck, CardTier minTier) {
        long units = runDeck.stream().filter(c -> c.card().getType() != Karta.Type.SPECIAL).count();
        long specials = runDeck.stream().filter(c -> c.card().getType() == Karta.Type.SPECIAL).count();
        List<CardInstance> out = new ArrayList<>();
        for (CardInstance c : runDeck) {
            if (isEligible(c, minTier, units, specials)) out.add(c);
        }
        return out;
    }

    public static boolean canSatisfyMinimum(List<CardInstance> runDeck, CardTier minTier) {
        return !eligibleWagers(runDeck, minTier).isEmpty();
    }

    /**
     * Picks a fair prize from opponent deck: same tier preferred, else +1 tier, else closest.
     * Never returns null if opponentDeck not empty.
     */
    public static CardInstance selectPrize(List<CardInstance> opponentDeck, CardInstance wagered, Random random) {
        Objects.requireNonNull(opponentDeck);
        if (opponentDeck.isEmpty()) return null;
        CardTier target = CardTier.of(wagered.card());
        List<CardInstance> same = new ArrayList<>();
        List<CardInstance> plusOne = new ArrayList<>();
        for (CardInstance c : opponentDeck) {
            CardTier t = CardTier.of(c.card());
            if (t == target) same.add(c);
            else if (t.rank() == target.rank() + 1) plusOne.add(c);
        }
        List<CardInstance> pool = !same.isEmpty() ? same : (!plusOne.isEmpty() ? plusOne : closestPool(opponentDeck, target));
        return pool.get(random.nextInt(pool.size()));
    }

    private static List<CardInstance> closestPool(List<CardInstance> deck, CardTier target) {
        int best = Integer.MAX_VALUE;
        List<CardInstance> out = new ArrayList<>();
        for (CardInstance c : deck) {
            int d = Math.abs(CardTier.of(c.card()).rank() - target.rank());
            if (d < best) { best = d; out.clear(); out.add(c); }
            else if (d == best) out.add(c);
        }
        // deterministic-ish preference for higher on tie? keep all closest.
        out.sort(Comparator.comparing((CardInstance c) -> CardTier.of(c.card()).rank()).reversed()
                .thenComparing(c -> c.card().getName()));
        // but keep as pool
        return out;
    }
}

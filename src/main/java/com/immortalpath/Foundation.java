package com.immortalpath;

import net.minecraft.network.chat.Component;

/**
 * The Mortal Base: how well the mortal road was walked. It is weighed once, on the way into Qi Condensation, and from then on it
 * widens the sea of qi, quickens its return and strengthens the Void-Severing Eclipse.
 */
public class Foundation {
    public enum Grade {
        LOW(0), MID(0.10f), HIGH(0.22f), PEAK(0.35f);

        public final float bonus;

        Grade(float bonus) {
            this.bonus = bonus;
        }

        public Component title() {
            return Component.translatable("foundation.immortalpath." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static final int MASTERED = 5;

    /** One point a milestone, two for the two that take longest. */
    public static int points(Cultivation c) {
        int points = 0;
        for (Mastery.Weapon weapon : new Mastery.Weapon[]{Mastery.Weapon.SWORD, Mastery.Weapon.SPEAR,
                Mastery.Weapon.BOW, Mastery.Weapon.FAN}) {
            if (Mastery.level(c, weapon) >= MASTERED) points++;
        }
        if (Alchemy.level(c) >= MASTERED) points += 2;
        if (ElementalRite.count(c) == ElementalRite.Element.values().length) points += 2;
        points += Integer.bitCount(c.masters);
        if (c.social.way.passed > 0 && c.social.way.failed == 0) points++;
        if (c.social.temper > 0) points++;
        return points;
    }

    public static Grade grade(int points) {
        return points >= 9 ? Grade.PEAK : points >= 6 ? Grade.HIGH : points >= 3 ? Grade.MID : Grade.LOW;
    }

    /** The grade as it was sealed, or null before Qi Condensation. */
    public static Grade locked(Cultivation c) {
        int sealed = c.social.way.foundation;
        return sealed > 0 ? Grade.values()[Math.min(sealed, Grade.values().length) - 1] : null;
    }

    static void lock(Cultivation c) {
        c.social.way.foundation = grade(points(c)).ordinal() + 1;
    }

    // ---- the foundation proper, built at the ninth layer of Qi Condensation; see FoundationTrial ----

    /** 0 while none is built, 1 cracked, 2 solid, 3 flawless. */
    static int built(Cultivation c) {
        return c.awakened && c.realm().ordinal() >= RealmTier.FOUNDATION_ESTABLISHMENT.ordinal() ? c.social.way.condensing.quality : 0;
    }

    static float builtQi(Cultivation c) {
        int built = built(c);
        return built == 3 ? 1.25f : built == 2 ? 1.1f : 1;
    }

    static int builtAttack(Cultivation c) {
        int built = built(c);
        return built == 3 ? 4 : built == 2 ? 2 : 0;
    }

    static int builtHealth(Cultivation c) {
        return built(c) == 3 ? 8 : 0;
    }

    /** What the Mortal Base multiplies qi and the Eclipse by. */
    public static float might(Cultivation c) {
        Grade grade = locked(c);
        return grade == null ? 1 : 1 + grade.bonus;
    }
}

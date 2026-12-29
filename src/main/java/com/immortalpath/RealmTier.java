package com.immortalpath;

/**
 * The ladder from mortal to immortal. The order is saved as a number, so new tiers go at the end.
 *
 * <p>qi is the pool (stamina for a mortal), regen is per second, attack is bonus damage, comprehension is
 * what must be gathered before the bottleneck, and insight is the combat experience needed to break it.
 */
public enum RealmTier {
    MORTAL("mortal", "凡人", 40, 4, 0, 0, 0, 100, 10),
    THREE_FLOWERS("three_flowers", "三花聚頂", 90, 2, 1, 1, 1, 300, 20),
    FIVE_ENERGIES("five_energies", "五氣朝元", 140, 4, 2.5, 2, 2, 600, 35),
    PINNACLE("pinnacle", "登峰造極", 190, 5, 4, 3, 3, 1000, 50),
    QI_CONDENSATION("qi_condensation", "煉氣", 300, 8, 6, 3, 4, 0, 0);

    public final String key, hanzi;
    public final int maxQi, regen, dashCharges, vfxTier, comprehension, insight;
    public final double attack;

    RealmTier(String key, String hanzi, int maxQi, int regen, double attack, int dashCharges, int vfxTier,
              int comprehension, int insight) {
        this.key = key;
        this.hanzi = hanzi;
        this.maxQi = maxQi;
        this.regen = regen;
        this.attack = attack;
        this.dashCharges = dashCharges;
        this.vfxTier = vfxTier;
        this.comprehension = comprehension;
        this.insight = insight;
    }

    public static RealmTier of(int index) {
        return values()[Math.max(0, Math.min(index, values().length - 1))];
    }
}

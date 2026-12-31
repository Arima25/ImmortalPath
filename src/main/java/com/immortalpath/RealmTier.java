package com.immortalpath;

/**
 * The ladder from mortal to immortal, in climbing order. A save keeps {@link #saved}, not the place on the ladder, so
 * a realm may be put anywhere; a new one takes the next unused number.
 *
 * <p>qi is the pool (stamina for a mortal), regen is per second, attack is bonus damage, comprehension is
 * what must be gathered before the bottleneck, and insight is the combat experience needed to break it.
 * The body itself grows too: health is added maximum health, guard the share of every blow turned aside.
 *
 * <p>Everything above Qi Condensation can be named and measured, but only a command grants it yet.
 */
public enum RealmTier {
    MORTAL(0, "mortal", "凡人", 40, 4, 0, 0, 0f, 0, 0, 100, 10),
    THREE_FLOWERS(1, "three_flowers", "三花聚頂", 90, 2, 1, 4, 0.08f, 1, 1, 300, 20),
    FIVE_ENERGIES(2, "five_energies", "五氣朝元", 140, 4, 2.5, 10, 0.16f, 2, 2, 600, 35),
    PINNACLE(3, "pinnacle", "登峰造極", 190, 5, 4, 16, 0.24f, 3, 3, 1000, 50),
    QI_CONDENSATION(4, "qi_condensation", "煉氣", 300, 8, 6, 24, 0.32f, 3, 4, 0, 0),
    FOUNDATION_ESTABLISHMENT(6, "foundation_establishment", "築基", 480, 10, 8, 30, 0.36f, 3, 5, 0, 0),
    CORE_FORMATION(7, "core_formation", "結丹", 700, 12, 10, 36, 0.40f, 4, 6, 0, 0),
    NASCENT_SOUL(8, "nascent_soul", "元嬰", 1000, 15, 13, 44, 0.44f, 4, 7, 0, 0),
    SOUL_FORMATION(9, "soul_formation", "化神", 1400, 18, 16, 52, 0.47f, 4, 8, 0, 0),
    SOUL_TRANSFORMATION(10, "soul_transformation", "嬰變", 1900, 22, 19, 60, 0.50f, 4, 9, 0, 0),
    ASCENDANT(11, "ascendant", "問鼎", 2500, 26, 22, 70, 0.53f, 4, 10, 0, 0),
    NIRVANA_SCRYER(12, "nirvana_scryer", "窺涅", 3200, 30, 26, 80, 0.56f, 4, 11, 0, 0),
    NIRVANA_CLEANSER(13, "nirvana_cleanser", "淨涅", 4000, 35, 30, 92, 0.59f, 4, 12, 0, 0),
    /** A body the void cannot break; see {@link AscensionPassage#endures}. */
    NIRVANA_SHATTERER(5, "nirvana_shatterer", "碎涅", 5000, 40, 34, 104, 0.62f, 4, 13, 0, 0),
    SPIRIT_VOID(14, "spirit_void", "靈虛", 6500, 48, 39, 118, 0.65f, 4, 14, 0, 0),
    /** The first who can take a blow from {@link NirvanaBossEntity} and stand. */
    VOID_TRIBULANT(15, "void_tribulant", "虛劫", 8500, 56, 45, 134, 0.68f, 4, 15, 0, 0),
    HALF_HEAVEN_TRIBULANT(16, "half_heaven_tribulant", "半步天劫", 11000, 66, 52, 152, 0.71f, 4, 16, 0, 0),
    HEAVEN_TRIBULANT(17, "heaven_tribulant", "天劫", 14000, 78, 60, 172, 0.74f, 4, 17, 0, 0),
    GOVERNING_IMMORTAL(18, "governing_immortal", "御仙", 20000, 100, 72, 200, 0.77f, 4, 18, 0, 0);

    /** What a save knows this realm by. Never change one, and never use one twice. */
    public final int saved;
    public final String key, hanzi;
    public final int maxQi, regen, dashCharges, vfxTier, comprehension, insight;
    public final double attack;
    public final int health;
    public final float guard;

    RealmTier(int saved, String key, String hanzi, int maxQi, int regen, double attack, int health, float guard,
              int dashCharges, int vfxTier,
              int comprehension, int insight) {
        this.saved = saved;
        this.key = key;
        this.hanzi = hanzi;
        this.maxQi = maxQi;
        this.regen = regen;
        this.attack = attack;
        this.health = health;
        this.guard = guard;
        this.dashCharges = dashCharges;
        this.vfxTier = vfxTier;
        this.comprehension = comprehension;
        this.insight = insight;
    }

    public static RealmTier of(int index) {
        return values()[Math.max(0, Math.min(index, values().length - 1))];
    }

    /** The ladder place of a saved number; an unknown one, from a newer version, is taken for the top. */
    static int place(int saved) {
        for (RealmTier tier : values()) if (tier.saved == saved) return tier.ordinal();
        return saved < 0 ? 0 : values().length - 1;
    }
}

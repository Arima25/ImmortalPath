package com.immortalpath;

import static com.immortalpath.BrightColdDimension.BLOSSOM;
import static com.immortalpath.BrightColdDimension.COURT;
import static com.immortalpath.BrightColdDimension.JADE;
import static com.immortalpath.BrightColdDimension.LANTERN;
import static com.immortalpath.BrightColdDimension.NEIGHBOUR;
import static com.immortalpath.BrightColdDimension.PEAK;
import static com.immortalpath.BrightColdDimension.RIM;
import static com.immortalpath.BrightColdDimension.RUNE;
import static com.immortalpath.BrightColdDimension.SLATE;
import static com.immortalpath.BrightColdDimension.VEIN;
import static com.immortalpath.BrightColdDimension.height;
import static com.immortalpath.BrightColdDimension.s;
import static com.immortalpath.ImmortalShores.hash;

import com.immortalpath.BrightColdDimension.Island;
import com.immortalpath.BrightColdDimension.Kind;
import com.immortalpath.BrightColdDimension.Spire;
import com.immortalpath.BrightColdDimension.Zone;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * What stands in the Bright Cold Realm: the sword over its rift, the dragons that became mountains, the court of arrival,
 * and the ruins, towers and trees. Everything is placed by position alone and drawn one chunk at a time.
 */
class BrightColdLandmarks {
    /** Writes blocks; whatever falls outside the chunk being made is dropped. */
    interface Pen {
        void set(int x, int y, int z, BlockState state);

        /** Whether this is empty, as far as this pen can see. */
        boolean air(int x, int y, int z);
    }

    private static final SimplexNoise GRAIN = new SimplexNoise(new LegacyRandomSource(731));

    // ---- the sword ----

    /** The middle of the canyon floor under the sword; the tip hangs at {@code TIP}. */
    static final BlockPos SWORD = new BlockPos((int) Math.round(BrightColdDimension.course(-1150)), 27, -1150);
    static final int TIP = 74, GUARD = 226, HILT_END = 276;

    /** Half the width of the blade at this height. */
    static double blade(double y) {
        return y < TIP ? 0 : y < TIP + 38 ? 9.5 * Math.pow((y - TIP) / 38, 0.8) : 9.5 - (y - TIP - 38) * 0.006;
    }

    static BlockState sword(int dx, int y, int dz) {
        int side = Math.abs(dx), deep = Math.abs(dz), pick = hash(dx, y, dz) % 10;
        if (y < TIP || y > HILT_END || side > 26 || deep > 5) return null;
        if (y < GUARD) {
            double wide = blade(y);
            if (side > wide || deep > 2.6 * (1 - side / (wide + 1)) + 0.3) return null;
            // a lit fuller, with a rune set in it now and then
            if (side <= 1) return deep == 0 ? s(Blocks.SEA_LANTERN) : y % 14 < 3 ? s(RUNE.get()) : s(Blocks.CYAN_STAINED_GLASS);
            if (side > wide - 1.6) return s(pick < 8 ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.CYAN_STAINED_GLASS);
            return s(deep == 0 ? Blocks.SEA_LANTERN : pick < 4 ? Blocks.PACKED_ICE : pick < 6 ? Blocks.BLUE_ICE : Blocks.LIGHT_BLUE_STAINED_GLASS);
        }
        // wings for a guard, swept up at their ends
        double lift = side * side / 46.0;
        if (side <= 25 && deep <= 4 - side / 9 && y >= GUARD + lift - 1 && y <= GUARD + 7 + lift - side * 0.16) {
            if (side < 4 && deep >= 3) return s(y > GUARD + 1 && y < GUARD + 6 ? Blocks.SEA_LANTERN : Blocks.CALCITE);
            return s(side % 6 == 5 ? VEIN.get() : pick < 7 ? Blocks.CALCITE : Blocks.SMOOTH_QUARTZ);
        }
        if (y <= HILT_END - 9 && side <= 2 && deep <= 2 && side + deep < 4) return s(y % 5 < 2 ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE);
        double ball = Math.sqrt(dx * dx + dz * dz * 1.4 + Math.pow(y - (HILT_END - 5), 2));
        return ball <= 5 ? s(ball < 3 || pick < 3 ? Blocks.SEA_LANTERN : pick < 6 ? Blocks.CYAN_STAINED_GLASS : Blocks.CALCITE) : null;
    }

    /** The canyon under it: ice, split outward from where the tip points. */
    static BlockState scar(int x, int y, int z, int top, int pick) {
        double dx = x - SWORD.getX(), dz = z - SWORD.getZ(), away = Math.hypot(dx, dz);
        if (away > 96 || top > 60) return null;
        double turn = Math.atan2(dz, dx) * 5 + GRAIN.getValue(x / 22.0, z / 22.0) * 2.2;
        if (y > top - 3 && Math.abs(Math.sin(turn)) * away < 1.7 + (96 - away) * 0.02) return VEIN.get().defaultBlockState();
        return away < 66 ? s(pick < 45 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE) : null;
    }

    // ---- the dragons ----

    /**
     * A spine laid along a circle round the realm, rising out of the ground and going back into it.
     * Angles in degrees: 0 is east, 90 south. The head is at {@code from}.
     */
    record Dragon(double radius, double from, double to, double period, double base, double lift, double girth) {
        double length() {
            return Math.toRadians(to - from) * radius;
        }

        /** Height of the spine this far from the head. */
        double spine(double along) {
            return base + lift * Math.cos(along * Math.PI * 2 / period) * (along < period / 2 ? 0.75 : 1);
        }

        double slope(double along) {
            return (spine(along + 1) - spine(along - 1)) / 2;
        }

        /** Which way it sways from its circle. */
        double sway(double along) {
            return 26 * Math.sin(along / 130);
        }

        double girth(double along) {
            return girth * (1 - 0.72 * Math.pow(along / length(), 2.2));
        }

        double[] point(double along) {
            double a = Math.toRadians(from) + along / radius, r = radius + sway(along);
            return new double[]{Math.cos(a) * r, spine(along), Math.sin(a) * r};
        }
    }

    static final List<Dragon> DRAGONS = List.of(new Dragon(1180, -22, 104, 300, 96, 78, 11), new Dragon(890, 24, 96, 210, 92, 58, 8),
            new Dragon(1490, 52, 118, 250, 100, 62, 9));

    /** Where a place lies beside a dragon: how far along it, and how far out. Null if it is nowhere near. */
    private static double[] along(Dragon dragon, double x, double z, double within) {
        double r = Math.hypot(x, z);
        if (Math.abs(r - dragon.radius) > within + 27) return null;
        double turn = Math.toDegrees(Math.atan2(z, x));
        if (turn < -90) turn += 360;
        if (turn < dragon.from || turn > dragon.to) return null;
        double along = Math.toRadians(turn - dragon.from) * dragon.radius, off = r - dragon.radius - dragon.sway(along);
        return Math.abs(off) > within ? null : new double[]{along, off};
    }

    /** 1 under a dragon, 0 well away from one. */
    static double beside(double x, double z) {
        double most = 0;
        for (Dragon dragon : DRAGONS) {
            double[] at = along(dragon, x, z, 110);
            if (at != null) most = Math.max(most, Math.exp(-Math.pow(at[1] / 52, 2)));
        }
        return most;
    }

    /** What one column holds of a dragon. */
    record Bones(Dragon dragon, int x, int z, double along, double off) {
        int low() {
            return (int) (dragon.spine(along) - 48);
        }

        int high() {
            return (int) (dragon.spine(along) + 44);
        }

        BlockState at(int y) {
            double middle = dragon.spine(along), slope = dragon.slope(along), lean = Math.sqrt(1 + slope * slope);
            // each link of the spine bulges
            double link = Math.abs((along % 11) / 11 - 0.5) * 2, girth = dragon.girth(along) * (1.06 - 0.2 * link * link);
            double side = Math.abs(off) / girth, up = (y - middle) / lean;
            int pick = hash(x, y, z) % 100;
            if (side < 1) {
                double thick = girth * Math.sqrt(1 - side * side);
                if (Math.abs(up) <= thick) {
                    if (up > thick - 1.4 / lean && side < 0.75 && Math.abs(slope) < 1.6) return s(Blocks.SNOW_BLOCK);
                    if (Math.abs(GRAIN.getValue(x / 26.0, y / 26.0, z / 26.0)) < 0.045) return VEIN.get().defaultBlockState();
                    return s(link > 0.8 ? pick < 60 ? Blocks.BONE_BLOCK : Blocks.CALCITE : pick < 48 ? SLATE.get() : pick < 70 ? Blocks.CALCITE : pick < 90 ? Blocks.TUFF : Blocks.DEEPSLATE);
                }
                // ice hangs from its belly
                int drip = hash(x, 77, z) % 40;
                if (up < 0 && drip < 4 && side < 0.7 && up > -thick - 3 - drip * 2.5) return s(Blocks.PACKED_ICE);
            }
            // fins along its back
            double fin = along % 19;
            if (Math.abs(off) < 1.7 && fin < 9 && up > 0) {
                double tall = girth + 13 * (1 - fin / 9) * (girth / dragon.girth);
                if (up < tall) return s(up > tall - 3 ? Blocks.CALCITE : Blocks.BONE_BLOCK);
            }
            // ribs let down on either side
            double out = Math.abs(off) - girth * 0.8;
            if (along % 22 < 2.6 && out > 0 && out < girth * 1.5) {
                double t = out / (girth * 1.5), rib = middle + girth * 0.2 - Math.pow(t, 2.2) * girth * 3.4;
                double thick = 1.6 + 4.5 * t;
                if (Math.abs(y - rib) < thick) return s(pick < 75 ? Blocks.BONE_BLOCK : Blocks.CALCITE);
            }
            return null;
        }
    }

    static Bones bones(int x, int z) {
        for (Dragon dragon : DRAGONS) {
            double[] at = along(dragon, x, z, dragon.girth * 2.4);
            if (at != null && Math.abs(at[1]) < dragon.girth(at[0]) * 2.4) return new Bones(dragon, x, z, at[0], at[1]);
        }
        return null;
    }

    /** One point of a dragon's skull: {@code f} forward, {@code u} up, {@code w} to the side, in units of its size. */
    static BlockState skull(double f, double u, double w, int pick) {
        double side = Math.abs(w);
        double eye = Math.sqrt(sq(f - 9) + sq(u - 3) + sq(side - 9.5));
        if (eye < 2.6) return VEIN.get().defaultBlockState();
        if (eye < 4.8) return null;
        boolean bone = sq(f / 15) + sq(u / 11.5) + sq(w / 12) < 1
                || sq((f - 20) / 20) + sq((u + 2.5) / 7) + sq(w / 8.5) < 1
                || sq((f - 15) / 21) + sq((u + 15 + (f - 15) * 0.16) / 3.4) + sq(w / 7.5) < 1
                || sq((f - 9) / 8) + sq((u - 8.5) / 2.6) + sq((side - 7.5) / 4) < 1;
        // teeth
        if (!bone && f > 8 && f < 37 && Math.abs(side - 6.2 + Math.max(0, f - 26) * 0.35) < 1.1) {
            double tooth = Math.floorMod((int) f, 5);
            bone = tooth < 2 && u < -6 && u > -12.5 + tooth;
        }
        // horns swept back
        if (!bone && f < 0 && f > -40) {
            double t = -f / 40, girth = 3.8 * (1 - t) + 0.5;
            bone = Math.hypot(u - 7 - 22 * t * t - 4 * t, side - 7 - 11 * t) < girth;
        }
        if (!bone) return null;
        if (u > 7 && f > -8 && pick < 70) return s(Blocks.SNOW_BLOCK);
        return pick < 5 ? VEIN.get().defaultBlockState() : s(pick < 62 ? Blocks.BONE_BLOCK : pick < 88 ? Blocks.CALCITE : SLATE.get());
    }

    private static double sq(double v) {
        return v * v;
    }

    private static void head(Pen pen, Dragon dragon, int left, int back) {
        double[] at = dragon.point(0), next = dragon.point(6);
        double size = dragon.girth / 9.5, fx = at[0] - next[0], fz = at[2] - next[2], flat = Math.hypot(fx, fz);
        fx /= flat;
        fz /= flat;
        int reach = (int) (44 * size);
        if (at[0] + reach < left || at[0] - reach > left + 15 || at[2] + reach < back || at[2] - reach > back + 15) return;
        for (int x = left; x < left + 16; x++) {
            for (int z = back; z < back + 16; z++) {
                double dx = x - at[0], dz = z - at[2], f = (dx * fx + dz * fz) / size, w = (dz * fx - dx * fz) / size;
                if (f < -42 || f > 42 || Math.abs(w) > 24) continue;
                for (int y = (int) (at[1] - 22 * size); y <= at[1] + 36 * size; y++) {
                    BlockState bone = skull(f, (y - at[1]) / size, w, hash(x, y, z) % 100);
                    if (bone != null) pen.set(x, y, z, bone);
                }
            }
        }
    }

    // ---- the court of arrival ----

    /** The marble at the head of the central peak. */
    static BlockState court(int x, int z, boolean face) {
        if (!face) return s(Blocks.CALCITE);
        double r = Math.hypot(x, z), turn = Math.toDegrees(Math.atan2(x, -z));
        if (r < 1.5) return s(Blocks.SEA_LANTERN);
        if (r > COURT - 1.2) return s(Blocks.CALCITE);
        // the array that receives travellers: three rings, and eight spokes of runes
        if (Math.abs(r - 11) < 0.8 || Math.abs(r - 22) < 0.8 || Math.abs(r - 30) < 0.6) return s(JADE.get());
        if (r < 22 && Math.abs(Mth.positiveModulo(turn + 22.5, 45) - 22.5) * r < 38) return s((int) r % 4 == 0 ? RUNE.get() : Blocks.PRISMARINE_BRICKS);
        if (r > 23 && r < 29.5 && Mth.positiveModulo(turn, 30) < 4) return s(RUNE.get());
        return s((x + z & 7) == 0 ? Blocks.POLISHED_DIORITE : hash(x, 1, z) % 7 == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.CALCITE);
    }

    /** Four level bridges from the court to its neighbours, each on one long arch. */
    private static void bridges(Pen pen, int left, int back) {
        for (int x = left; x < left + 16; x++) {
            for (int z = back; z < back + 16; z++) {
                int out = Math.max(Math.abs(x), Math.abs(z)), side = Math.min(Math.abs(x), Math.abs(z));
                if (out < COURT - 1 || out > NEIGHBOUR - 9 || side > 3) continue;
                double t = (out - COURT) / (double) (NEIGHBOUR - 9 - COURT);
                int thick = 1 + (int) (17 * Math.pow(Math.abs(t * 2 - 1), 3));
                for (int y = PEAK - thick; y <= PEAK; y++) {
                    pen.set(x, y, z, s(y == PEAK ? side < 2 ? Blocks.CALCITE : Blocks.SMOOTH_QUARTZ : y == PEAK - thick ? JADE.get() : Blocks.CALCITE));
                }
                if (side == 3) {
                    boolean post = out % 9 == 0;
                    pen.set(x, PEAK + 1, z, s(post ? Blocks.QUARTZ_PILLAR : Blocks.SMOOTH_QUARTZ_SLAB));
                    if (post) pen.set(x, PEAK + 2, z, s(LANTERN.get()));
                }
            }
        }
    }

    private static void crown(Pen pen) {
        // a low wall with gaps for the bridges and for the ledge, and lamps on it
        for (int x = -COURT; x <= COURT; x++) {
            for (int z = -COURT; z <= COURT; z++) {
                double r = Math.hypot(x, z);
                if (r <= COURT - 1.2 || r > COURT + 0.4 || Math.min(Math.abs(x), Math.abs(z)) < 4 || x > 25 && z > 10 && z < 26) continue;
                boolean post = Mth.positiveModulo(Math.toDegrees(Math.atan2(x, -z)), 15) < 1.8;
                pen.set(x, PEAK + 1, z, s(post ? Blocks.QUARTZ_PILLAR : Blocks.SMOOTH_QUARTZ_SLAB));
                if (post) pen.set(x, PEAK + 2, z, s(LANTERN.get()));
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            plum(pen, side * 25, PEAK + 1, -14, 3 + side);
            plum(pen, side * 25, PEAK + 1, 13, 8 + side);
        }
        gate(pen, 0, PEAK + 1, -27, true);
        gate(pen, 0, PEAK + 1, 27, true);
        for (int i = 0; i < 16; i++) {
            // lamps down the winding ledge
            double a = 0.6 + (i + 0.6) * Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * (COURT + 8.2)), z = (int) Math.round(Math.sin(a) * (COURT + 8.2));
            int y = (int) Math.ceil(BrightColdDimension.ledge(x, z));
            pen.set(x, y, z, s(Blocks.CALCITE));
            pen.set(x, y + 1, z, s(Blocks.QUARTZ_PILLAR));
            pen.set(x, y + 2, z, s(LANTERN.get()));
        }
    }

    // ---- lesser things ----

    private static void snow(Pen pen, int x, int y, int z) {
        if (pen.air(x, y, z)) pen.set(x, y, z, s(Blocks.SNOW).setValue(SnowLayerBlock.LAYERS, 1 + hash(x, y, z) % 3));
    }

    private static void leaf(Pen pen, int x, int y, int z, BlockState leaf) {
        if (pen.air(x, y, z)) pen.set(x, y, z, leaf);
    }

    /** A pine that has leaned away from the wind all its life; its needles lie in flat shelves under snow. */
    static void pine(Pen pen, int x, int y, int z, int seed) {
        int tall = 7 + seed % 6;
        double a = seed % 63 / 10.0, bend = 1.2 + seed / 7 % 20 / 10.0;
        BlockState needles = s(Blocks.SPRUCE_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
        for (int i = -1; i <= tall; i++) {
            double t = Math.max(0, i) / (double) tall, off = Math.sin(t * 3.4) * bend;
            int px = x + (int) Math.round(Math.cos(a) * off), pz = z + (int) Math.round(Math.sin(a) * off);
            pen.set(px, y + i, pz, s(Blocks.SPRUCE_LOG));
            if (i < 3 || (i + seed) % 3 != 0 && i != tall) continue;
            double b = a + i * 2.1, wide = i == tall ? 2.3 : 2.9;
            int cx = px + (i == tall ? 0 : (int) Math.round(Math.cos(b) * 2)), cz = pz + (i == tall ? 0 : (int) Math.round(Math.sin(b) * 2));
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    double r = Math.hypot(dx, dz);
                    if (r > wide) continue;
                    leaf(pen, cx + dx, y + i, cz + dz, needles);
                    boolean high = r < 1.4;
                    if (high) leaf(pen, cx + dx, y + i + 1, cz + dz, needles);
                    snow(pen, cx + dx, y + i + (high ? 2 : 1), cz + dz);
                }
            }
        }
    }

    /** A white plum, in flower in the snow. */
    static void plum(Pen pen, int x, int y, int z, int seed) {
        BlockState flower = BLOSSOM.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int i = -1; i < 4; i++) pen.set(x, y + i, z, s(Blocks.CHERRY_LOG));
        for (int k = 0; k < 4; k++) {
            double a = seed + k * 1.57 + 0.4;
            for (int i = 1; i <= 3; i++) {
                int px = x + (int) Math.round(Math.cos(a) * i), pz = z + (int) Math.round(Math.sin(a) * i), py = y + 3 + (i + k % 2) / 2;
                pen.set(px, py, pz, s(Blocks.CHERRY_WOOD));
                if (i < 2) continue;
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dy = -1; dy <= 2; dy++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            if (dx * dx + dy * dy * 1.6 + dz * dz < 4.6 && hash(px + dx, py + dy, pz + dz) % 6 > 0) leaf(pen, px + dx, py + dy, pz + dz, flower);
                        }
                    }
                }
            }
        }
    }

    static void lamp(Pen pen, int x, int y, int z) {
        pen.set(x, y - 1, z, s(Blocks.POLISHED_DEEPSLATE));
        pen.set(x, y, z, s(Blocks.POLISHED_BASALT));
        pen.set(x, y + 1, z, s(Blocks.POLISHED_BASALT));
        pen.set(x, y + 2, z, s(LANTERN.get()));
    }

    /** Stone under a building, down to whatever is there. */
    private static void footing(Pen pen, int x, int y, int z, int half, Block stone) {
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                pen.set(x + dx, y - 1, z + dz, s(stone));
                for (int dy = 2; dy < 26 && pen.air(x + dx, y - dy, z + dz); dy++) pen.set(x + dx, y - dy, z + dz, s(dy < 4 ? stone : SLATE.get()));
            }
        }
    }

    /** One course of roof: a wide skirt turned up at its corners, a narrower one over it, and snow. */
    private static void eaves(Pen pen, int x, int y, int z, int half) {
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz)), near = Math.min(Math.abs(dx), Math.abs(dz));
                boolean corner = near >= half - 1;
                int up = far >= half - 1 ? corner ? near == half ? 2 : 1 : 0 : 1;
                pen.set(x + dx, y + up, z + dz, s(far == half ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE));
                if (corner && up == 1) pen.set(x + dx, y, z + dz, s(Blocks.DARK_PRISMARINE));
                if (hash(x + dx, y, z + dz) % 4 > 0) snow(pen, x + dx, y + up + 1, z + dz);
            }
        }
    }

    static void pagoda(Pen pen, int x, int y, int z, int storeys) {
        int wide = 2 + storeys;
        footing(pen, x, y, z, wide + 1, Blocks.CALCITE);
        for (int k = 0; k < storeys; k++) {
            int half = Math.max(2, wide - 1 - k), base = y + k * 6;
            for (int dy = 0; dy < 5; dy++) {
                for (int dx = -half; dx <= half; dx++) {
                    for (int dz = -half; dz <= half; dz++) {
                        int far = Math.max(Math.abs(dx), Math.abs(dz)), near = Math.min(Math.abs(dx), Math.abs(dz));
                        if (far < half) {
                            pen.set(x + dx, base + dy, z + dz, dy == 0 && k > 0 ? s(Blocks.SPRUCE_PLANKS) : Blocks.AIR.defaultBlockState());
                            continue;
                        }
                        if (k == 0 && near == 0 && dy < 3) {
                            pen.set(x + dx, base + dy, z + dz, Blocks.AIR.defaultBlockState());
                            continue;
                        }
                        boolean window = dy == 2 && near <= half - 2 && (near & 1) == 0;
                        pen.set(x + dx, base + dy, z + dz, s(near == half ? Blocks.QUARTZ_PILLAR : window ? Blocks.LIGHT_BLUE_STAINED_GLASS
                                : dy == 4 ? JADE.get() : Blocks.SMOOTH_QUARTZ));
                    }
                }
            }
            pen.set(x, base + 3, z, s(LANTERN.get()));
            eaves(pen, x, base + 5, z, half + 2);
        }
        int head = y + storeys * 6 + 1;
        for (int i = 0; i < 5; i++) pen.set(x, head + i, z, s(i < 3 ? JADE.get() : Blocks.END_ROD));
    }

    /** Two pillars, a lintel, and a roof with nothing under it. */
    static void gate(Pen pen, int x, int y, int z, boolean wideX) {
        for (int a = -7; a <= 7; a++) {
            for (int dy = 0; dy <= 10; dy++) {
                for (int d = -2; d <= 2; d++) {
                    boolean pillar = (Math.abs(a) == 4 || Math.abs(a) == 5) && Math.abs(d) < 1 + (dy == 0 ? 1 : 0) && dy < 8;
                    boolean lintel = Math.abs(a) <= 6 && d == 0 && (dy == 6 || dy == 8);
                    boolean roof = dy == 9 + (Math.abs(a) == 7 ? 1 : 0) && Math.abs(d) <= 2 || dy == 10 && d == 0;
                    if (!pillar && !lintel && !roof) continue;
                    BlockState state = s(roof ? d == 0 ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE : lintel ? a == 0 && dy == 6 ? RUNE.get() : JADE.get()
                            : dy == 0 ? Blocks.CALCITE : Blocks.QUARTZ_PILLAR);
                    int px = x + (wideX ? a : d), pz = z + (wideX ? d : a);
                    pen.set(px, y + dy, pz, state);
                    if (roof && dy > 8) snow(pen, px, y + dy + 1, pz);
                }
            }
        }
        for (int a = -4; a <= 4; a += 8) pen.set(x + (wideX ? a / 2 : 0), y + 5, z + (wideX ? 0 : a / 2), s(LANTERN.get()));
    }

    /** A courtyard someone left, long before the cloud closed over it. */
    static void courtyard(Pen pen, int x, int y, int z, int seed) {
        int half = 10 + seed % 4;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz)), near = Math.min(Math.abs(dx), Math.abs(dz)), pick = hash(x + dx, 3, z + dz) % 100;
                if (pick < 82) {
                    pen.set(x + dx, y - 1, z + dz, s(pick < 40 ? Blocks.DEEPSLATE_TILES : pick < 55 ? Blocks.CRACKED_DEEPSLATE_TILES : pick < 70 ? SLATE.get() : Blocks.SNOW_BLOCK));
                    for (int dy = 2; dy < 7 && pen.air(x + dx, y - dy, z + dz); dy++) pen.set(x + dx, y - dy, z + dz, s(Blocks.DEEPSLATE_BRICKS));
                }
                for (int dy = 0; dy < 5; dy++) if (!pen.air(x + dx, y + dy, z + dz)) pen.set(x + dx, y + dy, z + dz, Blocks.AIR.defaultBlockState());
                if (far == half && near > 2) {
                    double left = 3.4 + GRAIN.getValue((x + dx) / 6.0, (z + dz) / 6.0) * 4;
                    for (int dy = 0; dy < left; dy++) pen.set(x + dx, y + dy, z + dz, s(dy == 0 ? Blocks.POLISHED_DEEPSLATE : pick < 70 ? Blocks.DEEPSLATE_BRICKS : Blocks.CRACKED_DEEPSLATE_BRICKS));
                    if (left > 1) snow(pen, x + dx, y + (int) Math.ceil(left), z + dz);
                }
                if (far == half - 4 && near == half - 4) {
                    int tall = 2 + hash(x + dx, 5, z + dz) % 6;
                    for (int dy = 0; dy < tall; dy++) pen.set(x + dx, y + dy, z + dz, s(Blocks.POLISHED_BASALT));
                    if (tall > 5) pen.set(x + dx, y + tall, z + dz, s(Blocks.DARK_PRISMARINE));
                }
            }
        }
        plum(pen, x + (seed % 2 * 2 - 1) * 3, y, z + 3, seed);
        lamp(pen, x - 3, y, z - half + 1);
        lamp(pen, x + 3, y, z - half + 1);
        // a well with light at the bottom of it
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) pen.set(x + dx, y - 1, z - 3 + dz, s(dx == 0 && dz == 0 ? VEIN.get() : Blocks.CHISELED_DEEPSLATE));
    }

    /** What is left of a hall on a canyon ledge: a wall, a stair to nowhere, and a roof that slid. */
    static void hall(Pen pen, int x, int y, int z, int seed) {
        boolean way = seed % 2 == 0;
        for (int a = -11; a <= 11; a++) {
            for (int d = -4; d <= 5; d++) {
                int px = x + (way ? d : a), pz = z + (way ? a : d), pick = hash(px, 9, pz) % 100;
                if (pick < 85) {
                    pen.set(px, y - 1, pz, s(pick < 45 ? Blocks.DEEPSLATE_TILES : pick < 65 ? Blocks.POLISHED_BASALT : SLATE.get()));
                    for (int dy = 2; dy < 14 && pen.air(px, y - dy, pz); dy++) pen.set(px, y - dy, pz, s(Blocks.DEEPSLATE_BRICKS));
                }
                if (d == -4) {
                    double tall = 8 + GRAIN.getValue(a / 5.0, seed % 97) * 6;
                    for (int dy = 0; dy < tall; dy++) {
                        boolean window = Math.floorMod(a, 6) < 2 && dy > 2 && dy < 6;
                        if (!window) pen.set(px, y + dy, pz, s(Math.floorMod(a, 6) == 4 ? Blocks.POLISHED_BASALT : hash(px, dy, pz) % 5 == 0 ? Blocks.PACKED_ICE : hash(px, dy, pz) % 4 == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS));
                    }
                    snow(pen, px, y + (int) Math.ceil(tall), pz);
                }
                // one eave, down on one end
                if (a > -9 && a < 6 && d > -4) {
                    int up = 8 - (a + 9) / 2 + (d == 5 ? 0 : 1);
                    if (pick > 8) pen.set(px, y + up, pz, s(d == 5 ? Blocks.PRISMARINE_BRICKS : Blocks.DEEPSLATE_TILES));
                    snow(pen, px, y + up + 1, pz);
                }
                if (a > 6 && d > -2 && d < 3) for (int dy = 0; dy <= a - 7; dy++) pen.set(px, y + dy, pz, s(Blocks.DEEPSLATE_BRICKS));
            }
        }
        lamp(pen, x + (way ? 4 : 7), y, z + (way ? 7 : 4));
    }

    /** A round of marble to sit on, above everything. */
    private static void pad(Pen pen, int x, int y, int z, int seed) {
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double r = Math.hypot(dx, dz);
                if (r > 5.3) continue;
                pen.set(x + dx, y - 1, z + dz, s(r < 0.5 ? RUNE.get() : r > 4.3 ? JADE.get() : (dx == 0 || dz == 0) && r < 3 ? Blocks.PRISMARINE_BRICKS : Blocks.SMOOTH_QUARTZ));
                if (!pen.air(x + dx, y, z + dz)) continue;
                pen.set(x + dx, y, z + dz, Blocks.AIR.defaultBlockState());
            }
        }
        lamp(pen, x + 4, y, z);
        lamp(pen, x - 4, y, z);
        pine(pen, x + (seed % 2 == 0 ? 6 : -6), y, z + 4, seed);
    }

    /** Still water, a ring of lamps, and a roof to watch the storm from. */
    private static void sanctuary(Pen pen, Island island) {
        int y = island.y() + 1;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + 0.39, r = island.radius() * 0.7;
            int x = island.x() + (int) Math.round(Math.cos(a) * r), z = island.z() + (int) Math.round(Math.sin(a) * r);
            if (i % 2 == 0) lamp(pen, x, y, z);
            else if (i != 1) plum(pen, x, y, z, island.seed() + i);
        }
        int x = island.x(), z = island.z();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                pen.set(x + dx, y - 1, z + dz, s(dx == 0 && dz == 0 ? RUNE.get() : Blocks.SMOOTH_QUARTZ));
                // under the one who sits, a slab nothing breaks
                if (island.equals(MirrorSanctuaryReset.home())) pen.set(x + dx, y - 2, z + dz, s(MirrorSanctuaryReset.CORE.get()));
                if (Math.abs(dx) == 3 && Math.abs(dz) == 3) for (int dy = 0; dy < 5; dy++) pen.set(x + dx, y + dy, z + dz, s(Blocks.QUARTZ_PILLAR));
            }
        }
        eaves(pen, x, y + 5, z, 5);
        pen.set(x, y + 4, z, s(LANTERN.get()));
    }

    // ---- setting it all out ----

    /** Four corners of a square of this half-width: how far the ground falls across them, or 99 with no ground. */
    private static int fall(int x, int z, int half) {
        double low = 999, high = -999;
        for (int i = 0; i < 4; i++) {
            double h = height(x + (i % 2 * 2 - 1) * half, z + (i / 2 * 2 - 1) * half);
            low = Math.min(low, h);
            high = Math.max(high, h);
        }
        return low < -900 ? 99 : (int) (high - low);
    }

    static void furnish(Pen pen, int left, int back) {
        double r = Math.hypot(left + 8, back + 8);
        if (r < 64) crown(pen);
        if (r < NEIGHBOUR + 14) bridges(pen, left, back);
        if (Math.abs(left + 8 - SWORD.getX()) < 40 && Math.abs(back + 8 - SWORD.getZ()) < 18) {
            for (int x = left; x < left + 16; x++) {
                for (int z = back; z < back + 16; z++) {
                    for (int y = TIP; y <= HILT_END; y++) {
                        BlockState state = sword(x - SWORD.getX(), y, z - SWORD.getZ());
                        if (state != null) pen.set(x, y, z, state);
                    }
                }
            }
        }
        for (Dragon dragon : DRAGONS) head(pen, dragon, left, back);

        for (Spire spire : BrightColdDimension.spires(left + 8, back + 8, 24)) {
            if (Math.abs(spire.x() - left - 8) > 24 || Math.abs(spire.z() - back - 8) > 24) continue;
            if (spire.neighbour()) {
                pagoda(pen, spire.x(), PEAK + 1, spire.z(), 3);
            } else if (spire.radius() > 23) {
                if (spire.seed() % 4 == 0) pagoda(pen, spire.x(), spire.top() + 1, spire.z(), 3 + spire.seed() / 5 % 2);
                else pad(pen, spire.x(), spire.top() + 1, spire.z(), spire.seed());
            } else if (spire.radius() > 9) {
                pine(pen, spire.x(), spire.top() + 1, spire.z(), spire.seed());
            }
        }
        for (Island island : BrightColdDimension.islands(left + 8, back + 8, 48)) {
            if (island.kind() == Kind.MIRROR) sanctuary(pen, island);
            if (island.kind() == Kind.JADE) {
                if (island.radius() > 14) pagoda(pen, island.x(), island.y() + 1, island.z(), 2);
                pine(pen, island.x() + 7, island.y() + 1, island.z() + 3, island.seed());
                pine(pen, island.x() - 6, island.y() + 1, island.z() - 5, island.seed() / 3);
            }
        }
        if (r <= RIM + 60) {
            buildings(pen, left, back);
            trees(pen, left, back);
        }
        // the seats of the tribes go down last, over whatever grew there
        BrightColdOutposts.furnish(pen, left, back);
    }

    private static void buildings(Pen pen, int left, int back) {
        int grid = 76, around = 16;
        for (int i = Math.floorDiv(left - around, grid); i <= Math.floorDiv(left + 15 + around, grid); i++) {
            for (int j = Math.floorDiv(back - around, grid); j <= Math.floorDiv(back + 15 + around, grid); j++) {
                int seed = hash(i, 9001, j), x = i * grid + 14 + seed % 48, z = j * grid + 14 + seed / 53 % 48;
                if (Math.abs(x - left - 8) > around + 8 || Math.abs(z - back - 8) > around + 8 || Math.hypot(x, z) < 170) continue;
                double ground = height(x, z);
                if (ground < 20 || beside(x, z) > 0.75 || Math.hypot(x - SWORD.getX(), z - SWORD.getZ()) < 84) continue;
                int y = (int) ground + 1, fall = fall(x, z, 7);
                switch (BrightColdDimension.zone(x, y, z)) {
                    case SWORD_RIFT -> {
                        double off = Math.abs(x - BrightColdDimension.course(z));
                        if (off < 110 && fall < 34) hall(pen, x, y, z, seed);
                        else if (fall < 9 && seed % 3 == 0) pagoda(pen, x, y, z, 3);
                    }
                    case TEMPLE_ABYSS -> {
                        if (fall > 9 || BrightColdDimension.share(x, z)[1] > 0.5) continue;
                        if (seed % 6 == 0) gate(pen, x, y, z, seed % 4 < 2);
                        else courtyard(pen, x, y, z, seed);
                    }
                    case DRAGON_RIDGE -> {
                        if (fall < 12 && seed % 3 == 0) pagoda(pen, x, y, z, 3 + seed / 7 % 3);
                    }
                    default -> { }
                }
            }
        }
    }

    private static void trees(Pen pen, int left, int back) {
        int grid = 9, around = 6;
        for (int i = Math.floorDiv(left - around, grid); i <= Math.floorDiv(left + 15 + around, grid); i++) {
            for (int j = Math.floorDiv(back - around, grid); j <= Math.floorDiv(back + 15 + around, grid); j++) {
                int seed = hash(i, 4001, j), x = i * grid + seed % grid, z = j * grid + seed / 53 % grid, luck = seed / 977 % 100;
                if (luck > 30 || Math.hypot(x, z) < 62 || GRAIN.getValue(x / 90.0, z / 90.0) < -0.2) continue;
                double ground = height(x, z);
                if (ground < 20 || fall(x, z, 1) > 2 || Math.hypot(x - SWORD.getX(), z - SWORD.getZ()) < 100) continue;
                int y = (int) ground + 1;
                Zone zone = BrightColdDimension.zone(x, y, z);
                if (zone == Zone.TEMPLE_ABYSS && y > BrightColdDimension.LAKE + (BrightColdDimension.share(x, z)[1] > 0.5 ? 1 : -99)) {
                    if (!pen.air(x, y + 2, z) && x >= left && x < left + 16 && z >= back && z < back + 16) continue;
                    if (luck < 9) plum(pen, x, y, z, seed);
                    else if (luck < 12) lamp(pen, x, y, z);
                } else if (zone == Zone.DRAGON_RIDGE || zone == Zone.SWORD_RIFT && y > 100 && luck < 15) {
                    if (bones(x, z) == null) pine(pen, x, y, z, seed);
                }
            }
        }
    }
}

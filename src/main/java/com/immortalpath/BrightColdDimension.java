package com.immortalpath;

import static com.immortalpath.ImmortalShores.hash;

import com.immortalpath.BrightColdLandmarks.Bones;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Bright Cold Realm: a frozen land over a sea of cloud, held in a broken ring of storm. Its shape is a function of
 * position alone, so the generator, the biomes, the tests and the client's far view all read the same land.
 * {@link BrightColdLandmarks} sets things on it; {@code BrightColdClient} is its sky.
 */
public class BrightColdDimension {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, id("bright_cold"));

    static final int MIN_Y = -64, HEIGHT = 384, TOP = MIN_Y + HEIGHT - 1;
    /** Where the stable realm ends, and the band the cloud sea lies in. */
    static final int RIM = 1800, CLOUD_LOW = 85, CLOUD_HIGH = 110;
    /** The marble at the head of the central peak, and how far out its four neighbours stand. */
    static final int PEAK = 205, COURT = 36, NEIGHBOUR = 118;
    static final BlockPos ARRIVAL = new BlockPos(0, PEAK + 1, 18);
    static final int LAKE = 57;

    private static final SimplexNoise EDGE = noise(701), HILLS = noise(702), ROUGH = noise(703), VEINS = noise(704), RIDGES = noise(705);

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name);
    }

    private static SimplexNoise noise(long seed) {
        return new SimplexNoise(new LegacyRandomSource(seed));
    }

    // ---- its own stone ----

    private static DeferredBlock<Block> stone(String name, int light) {
        return SectContent.BLOCKS.registerSimpleBlock(name, BlockBehaviour.Properties.of().strength(1.8f, 6)
                .requiresCorrectToolForDrops().sound(light > 0 ? SoundType.AMETHYST : SoundType.DEEPSLATE_TILES).lightLevel(s -> light));
    }

    public static final DeferredBlock<Block> JADE = stone("pale_jade_stone", 0), SLATE = stone("frosted_slate", 0),
            RUNE = stone("frost_rune_stone", 12), VEIN = stone("spirit_vein_ice", 11);
    public static final DeferredBlock<Block> LANTERN = SectContent.BLOCKS.registerSimpleBlock("jade_lantern",
            BlockBehaviour.Properties.of().strength(0.6f).sound(SoundType.LANTERN).noOcclusion().lightLevel(s -> 14));
    public static final DeferredBlock<LeavesBlock> BLOSSOM = SectContent.BLOCKS.registerBlock("frost_plum_blossom", LeavesBlock::new,
            BlockBehaviour.Properties.of().strength(0.2f).sound(SoundType.CHERRY_LEAVES).noOcclusion()
                    .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false));

    static {
        for (var block : List.of(JADE, SLATE, RUNE, VEIN, LANTERN)) SectContent.ITEMS.registerSimpleBlockItem(block);
        SectContent.ITEMS.registerSimpleBlockItem(BLOSSOM);
    }

    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, ImmortalPath.MODID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, ImmortalPath.MODID);

    static void register(IEventBus modBus) {
        GENERATORS.register("bright_cold", () -> Generator.CODEC);
        BIOME_SOURCES.register("bright_cold", () -> Zones.CODEC);
        GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);
    }

    static BlockState s(Block block) {
        return block.defaultBlockState();
    }

    // ---- where one is ----

    static double smooth(double from, double to, double at) {
        double t = Mth.clamp((at - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** The five looks of the realm. */
    enum Zone {
        SPIRE_PEAKS, SWORD_RIFT, DRAGON_RIDGE, TEMPLE_ABYSS, CHAOS_RIM;

        ResourceKey<Biome> biome() {
            return ResourceKey.create(Registries.BIOME, id("bright_cold_" + name().toLowerCase(java.util.Locale.ROOT)));
        }
    }

    /** Distance from the middle, bent a little so that no border is a clean circle. */
    static double reach(double x, double z) {
        return Math.hypot(x, z) + EDGE.getValue(x / 170, z / 170) * 42 + EDGE.getValue(x / 41, z / 41) * 9;
    }

    /** How much of a place belongs to the rift and to the dragons; the rest is spires. */
    static double[] share(double x, double z) {
        double r = Math.hypot(x, z);
        if (r < 500) return new double[]{0, 0};
        // east 0, south 90, west 180, north -90
        double turn = Math.toDegrees(Math.atan2(z, x)) + HILLS.getValue(x / 420, z / 420) * 9;
        double north = smooth(-138, -122, turn) * (1 - smooth(-58, -42, turn));
        double south = smooth(-58, -42, turn) * (1 - smooth(122, 138, turn));
        return new double[]{north * smooth(520, 720, r), south * smooth(600, 820, r)};
    }

    static Zone zone(int x, int y, int z) {
        if (reach(x, z) >= RIM) return Zone.CHAOS_RIM;
        double[] share = share(x, z);
        // the rift keeps its own air all the way down; elsewhere the deeps belong to the temples
        if (share[0] > 0.5) return Zone.SWORD_RIFT;
        if (y < 80) return Zone.TEMPLE_ABYSS;
        return share[1] > 0.5 ? Zone.DRAGON_RIDGE : Zone.SPIRE_PEAKS;
    }

    // ---- pillars and islands: found on jittered grids, and remembered ----

    /** One stone pillar. */
    record Spire(int x, int z, double radius, int top, int seed, boolean neighbour) {
        /** How near its axis a place is, 1 at its wall; ragged. */
        double near(int px, int pz) {
            double away = Math.hypot(px - x, pz - z);
            if (away > radius * 3) return 9;
            return (away + ROUGH.getValue(px / 8.0, pz / 8.0) * radius * 0.13 + ROUGH.getValue(px / 23.0, pz / 23.0) * radius * 0.16) / radius;
        }

        double height(double t, double floor) {
            double pad = neighbour ? 0.72 : 0.42;
            if (t < pad) return top;
            if (t < 1) return top - 1 - (top - floor - 32) * Math.pow((t - pad) / (1 - pad), 2.3);
            return t < 2.6 ? floor + 32 * Math.pow(1 - (t - 1) / 1.6, 2) : -999;
        }

        /** Whether water once fell down this side. */
        boolean falls(int px, int pz, double wide) {
            if (seed % 5 > 2 || neighbour) return false;
            double a = seed % 628 / 100.0, dx = px - x, dz = pz - z;
            return dx * Math.cos(a) + dz * Math.sin(a) > radius * 0.3
                    && Math.abs(dz * Math.cos(a) - dx * Math.sin(a)) < wide + ROUGH.getValue(px / 6.0, pz / 6.0);
        }
    }

    enum Kind { BROKEN, MIRROR, SHARD, JADE }

    /** One piece of floating land. */
    record Island(int x, int y, int z, double radius, double tiltX, double tiltZ, int seed, Kind kind) {
        double near(double px, double pz) {
            return Math.hypot(px - x, pz - z) / radius;
        }

        boolean holds(int px, int py, int pz) {
            if (kind == Kind.SHARD) {
                double tall = radius * 5, up = (py - y) / tall;
                if (Math.abs(up) >= 1) return false;
                double wide = radius * (up > 0 ? 1 - up : 1 - up * up) + ROUGH.getValue(px / 5.0, py / 9.0, pz / 5.0) * 1.6;
                return Math.hypot(px - x - tiltX * (py - y), pz - z - tiltZ * (py - y)) < wide;
            }
            double t = near(px, pz) + ROUGH.getValue(px / 14.0, pz / 14.0) * 0.12;
            if (t >= 1) return false;
            int top = top(px, pz);
            double deep = radius * (kind == Kind.MIRROR ? 0.8 : 1.15) * (1 - t * t) + ROUGH.getValue(px / 6.0, pz / 6.0) * 4 * (1 - t);
            return py <= top && py > top - 2 - deep;
        }

        int top(int px, int pz) {
            double rise = kind == Kind.BROKEN ? Math.max(0, ROUGH.getValue(px / 12.0, pz / 12.0) - 0.25) * 30 : 0;
            return (int) Math.round(y + tiltX * (px - x) + tiltZ * (pz - z) + rise);
        }

        int high() {
            return (int) (kind == Kind.SHARD ? y + radius * 5 : y + radius * 0.5 + 26);
        }

        int low() {
            return (int) (kind == Kind.SHARD ? y - radius * 5 : y - radius * 1.8 - 6);
        }
    }

    private static final Map<Long, Object> KNOWN = new ConcurrentHashMap<>();
    private static final Object NOTHING = new Object();

    private static long key(int layer, int i, int j) {
        return (long) layer << 58 | (i & 0x1FFFFFFFL) << 29 | j & 0x1FFFFFFFL;
    }

    @SuppressWarnings("unchecked")
    private static <T> void gather(int layer, int grid, int x, int z, int around, List<T> into, java.util.function.BiFunction<Integer, Integer, T> make) {
        if (KNOWN.size() > 60000) KNOWN.clear();
        for (int i = Math.floorDiv(x - around, grid); i <= Math.floorDiv(x + around, grid); i++) {
            for (int j = Math.floorDiv(z - around, grid); j <= Math.floorDiv(z + around, grid); j++) {
                long key = key(layer, i, j);
                Object there = KNOWN.get(key);
                if (there == null) {
                    there = make.apply(i, j);
                    if (there == null) there = NOTHING;
                    KNOWN.put(key, there);
                }
                if (there != NOTHING) into.add((T) there);
            }
        }
    }

    private static Spire spire(int i, int j, boolean great) {
        int grid = great ? 118 : 58, seed = hash(i, grid, j);
        int x = i * grid + seed % grid, z = j * grid + seed / 131 % grid;
        double r = Math.hypot(x, z);
        if (r < NEIGHBOUR + 62 || reach(x, z) > RIM - 60) return null;
        double[] share = share(x, z);
        if (share[0] > 0.15 || share[1] > 0.4 || seed % 100 >= (great ? 82 : 55)) return null;
        // thinner in the west, where the basins open
        if (r > 900 && seed % 3 == 0) return null;
        int pick = seed / 17 % 1000;
        return great ? new Spire(x, z, 19 + pick % 15, 178 + pick * 112 / 1000, seed, false)
                : new Spire(x, z, 7 + pick % 7, 118 + pick * 72 / 1000, seed, false);
    }

    private static final List<Spire> NEIGHBOURS = List.of(new Spire(0, -NEIGHBOUR, 17, PEAK, 3, true), new Spire(NEIGHBOUR, 0, 17, PEAK, 8, true),
            new Spire(0, NEIGHBOUR, 17, PEAK, 13, true), new Spire(-NEIGHBOUR, 0, 17, PEAK, 18, true));

    static List<Spire> spires(int x, int z, int around) {
        List<Spire> all = new ArrayList<>();
        if (Math.hypot(x, z) < NEIGHBOUR + 60 + around) all.addAll(NEIGHBOURS);
        gather(1, 118, x, z, around, all, (i, j) -> spire(i, j, true));
        gather(2, 58, x, z, around, all, (i, j) -> spire(i, j, false));
        return all;
    }

    private static Island island(int i, int j, int grid) {
        int seed = hash(i, grid, j);
        int x = i * grid + seed % grid, z = j * grid + seed / 131 % grid, pick = seed / 17 % 1000;
        double tx = (seed / 7 % 100 - 50) / 50.0, tz = (seed / 11 % 100 - 50) / 50.0, reach = reach(x, z);
        if (grid == 310) {
            // jade isles adrift over the stable realm
            if (reach > RIM - 150 || Math.hypot(x, z) < 260 || share(x, z)[0] > 0.1 || seed % 10 > 6) return null;
            return new Island(x, 196 + pick % 62, z, 11 + pick % 9, 0, 0, seed, Kind.JADE);
        }
        if (reach < RIM + 34) return null;
        if (grid == 50) {
            return seed % 10 > 5 ? null : new Island(x, 50 + pick * 190 / 1000, z, 3.5 + pick % 6, tx * 0.35, tz * 0.35, seed, Kind.SHARD);
        }
        if (seed % 10 > 7) return null;
        // now and then, one that the storm has not found
        if (seed % 9 == 0) return new Island(x, 118 + pick % 60, z, 30 + pick % 9, 0, 0, seed, Kind.MIRROR);
        return new Island(x, 84 + pick * 118 / 1000, z, 19 + pick % 20, tx * 0.4, tz * 0.4, seed, Kind.BROKEN);
    }

    static List<Island> islands(int x, int z, int around) {
        List<Island> all = new ArrayList<>();
        double r = Math.hypot(x, z);
        if (r < RIM + around) gather(3, 310, x, z, around, all, (i, j) -> island(i, j, 310));
        if (r > RIM - 90 - around) {
            gather(4, 126, x, z, around, all, (i, j) -> island(i, j, 126));
            gather(5, 50, x, z, Math.min(around, 1000), all, (i, j) -> island(i, j, 50));
        }
        return all;
    }

    // ---- the height of the land ----

    /** The middle of the northern canyon at this latitude. */
    static double course(double z) {
        return 55 * Math.sin(z / 190);
    }

    /** One place, and all that does not depend on height. */
    static final class Ground {
        final double middle, reach, rift, dragon;
        /** The top of the ground, or -999 where there is none. */
        final double height;
        /** The pillar that stands here, if one does. */
        final Spire spire;
        final double near;

        Ground(int x, int z) {
            middle = Math.hypot(x, z);
            reach = reach(x, z);
            if (reach >= RIM) {
                rift = dragon = near = 0;
                height = -999;
                spire = null;
                return;
            }
            double[] share = share(x, z);
            rift = share[0];
            dragon = share[1];
            double rough = ROUGH.getValue(x / 29.0, z / 29.0), hills = HILLS.getValue(x / 190.0, z / 190.0);
            double valley = Mth.lerp(smooth(110, 230, middle), 61, 44 + hills * 21) + rough * 3.5;
            double all = valley * (1 - rift - dragon);
            if (rift > 0) all += rift * canyon(x, z, rough, hills);
            if (dragon > 0) all += dragon * mountains(x, z, rough);
            // the last of the land stands up in torn crags
            double end = smooth(RIM - 210, RIM - 60, reach);
            if (end > 0) all += end * (30 + 60 * Math.pow(1 - Math.abs(RIDGES.getValue(x / 70.0, z / 70.0)), 3));
            Spire on = null;
            double best = 9;
            if (rift < 0.5 && dragon < 0.9 && middle > NEIGHBOUR - 60) {
                for (Spire one : spires(x, z, 100)) {
                    double t = one.near(x, z), up = one.height(t, valley);
                    if (up > all) {
                        all = up;
                        on = one;
                        best = t;
                    }
                }
            }
            spire = on;
            near = best;
            height = middle < 100 ? centre(x, z, all) : all;
        }

        /** The arrival peak: a court of marble, and one turn of ledge winding down to the valley. */
        private double centre(int x, int z, double floor) {
            if (middle <= COURT + 0.5) return PEAK;
            double ledge = ledge(x, z);
            if (middle <= COURT + 9) return Math.ceil(ledge);
            return Math.max(floor, Math.min(ledge - 3, floor + 95 * Math.exp(-(middle - COURT - 9) / 8) + ROUGH.getValue(x / 9.0, z / 9.0) * 6));
        }

        private static double canyon(int x, int z, double rough, double hills) {
            double off = Math.abs(x - course(z)), basin = Math.exp(-Math.pow((z - BrightColdLandmarks.SWORD.getZ()) / 105.0, 2));
            double wide = 42 + EDGE.getValue(x / 60.0, z / 60.0) * 9 + 52 * basin;
            double ridge = Math.pow(1 - Math.abs(RIDGES.getValue(x / 210.0, z / 210.0)), 3);
            double plateau = 142 + hills * 12 + ridge * 58 + rough * 3, floor = 27 + rough * 2.5;
            double t = Mth.clamp((off - wide) / 42, 0, 1) * 3;
            // three cliffs, with a walk along the head of each
            double step = Math.min(3, Math.floor(t) + smooth(0, 0.34, t - Math.floor(t)));
            return Mth.lerp(step / 3, floor, plateau);
        }

        private static double mountains(int x, int z, double rough) {
            double ridge = 1 - Math.abs(RIDGES.getValue(x / 250.0, z / 250.0)), spur = 1 - Math.abs(RIDGES.getValue(x / 88.0 + 40, z / 88.0));
            // they lie down where a dragon passes
            double give = 1 - 0.7 * BrightColdLandmarks.beside(x, z);
            return 53 + (Math.pow(ridge, 3.2) * 112 + spur * spur * ridge * 52) * give + rough * 5;
        }
    }

    /** How high the winding ledge is on this side of the peak. It leaves the court in the south-east. */
    static double ledge(int x, int z) {
        double turn = Mth.positiveModulo(Math.atan2(z, x) - 0.6, Math.PI * 2) / (Math.PI * 2);
        return Math.floor((PEAK - turn * (PEAK - 62)) * 2) / 2;
    }

    static double height(int x, int z) {
        return new Ground(x, z).height;
    }

    // ---- what it is made of ----

    static final class Column extends ImmortalShores.Column {
        private final int x, z;
        final Ground ground;
        final int top, bottom;
        /** The lowest neighbour: everything above it can be seen. */
        private final int bare;
        private final int steep;
        private final List<Island> over = new ArrayList<>();
        private final Bones bones;

        Column(int x, int z) {
            this.x = x;
            this.z = z;
            ground = new Ground(x, z);
            int lowest = 999;
            if (ground.height > -900) {
                top = (int) Math.floor(ground.height);
                for (int[] by : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) lowest = Math.min(lowest, (int) Math.floor(height(x + by[0], z + by[1])));
                double end = smooth(RIM - 170, RIM, ground.reach);
                bottom = (int) (Mth.lerp(end, -46, 62) + ROUGH.getValue(x / 13.0, z / 13.0) * (6 + 20 * end));
                if (bottom <= top) {
                    from = Math.max(MIN_Y, bottom);
                    to = Math.min(TOP, Math.max(top, ground.dragon > 0.5 ? LAKE : top) + 1);
                }
            } else {
                top = MIN_Y - 1;
                bottom = 0;
            }
            bare = Math.max(lowest, top - 90);
            steep = top - lowest;
            for (Island island : islands(x, z, 46)) {
                if (island.kind != Kind.SHARD && island.near(x, z) > 1.2) continue;
                if (island.kind == Kind.SHARD && Math.hypot(x - island.x, z - island.z) > island.radius * 3.4) continue;
                over.add(island);
                reach(island.low(), island.high());
            }
            bones = ground.height > -900 ? BrightColdLandmarks.bones(x, z) : null;
            if (bones != null) reach(bones.low(), bones.high());
        }

        private void reach(int low, int high) {
            if (to < from) {
                from = low;
                to = high;
            }
            from = Math.max(MIN_Y, Math.min(from, low));
            to = Math.min(TOP, Math.max(to, high));
        }

        @Override
        BlockState at(int y) {
            if (bones != null) {
                BlockState bone = bones.at(y);
                if (bone != null) return bone;
            }
            if (y >= bottom && y <= top && top >= bottom) return land(y);
            for (Island island : over) if (island.holds(x, y, z)) return isle(island, y);
            if (top < bottom) return null;
            if (y > top && y <= LAKE && ground.dragon > 0.5) return s(y == LAKE && hash(x, 0, z) % 5 > 1 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
            if (y == top + 1) {
                if (ground.middle > COURT && ground.middle <= COURT + 9 && ledge(x, z) < top) return null;
                if (ground.middle > COURT + 9 && steep < 2 && white()) {
                    return s(Blocks.SNOW).setValue(SnowLayerBlock.LAYERS, 1 + (int) ((ROUGH.getValue(x / 7.0, z / 7.0) + 1) * 1.9));
                }
            }
            return null;
        }

        private boolean white() {
            return ground.spire == null || !ground.spire.falls(x, z, 7) || ground.near < 1;
        }

        private BlockState land(int y) {
            if (ground.middle <= COURT + 0.5 && y > PEAK - 2) return BrightColdLandmarks.court(x, z, y == PEAK);
            if (y < bare - 2 && y < top - 3) return deep(y);
            if (ground.middle <= COURT + 9 && ground.middle > COURT + 0.5 && y == top) {
                boolean kerb = ground.middle > COURT + 8;
                return ledge(x, z) < top ? s(kerb ? Blocks.QUARTZ_SLAB : Blocks.POLISHED_DIORITE_SLAB) : s(kerb ? Blocks.CALCITE : Blocks.POLISHED_DIORITE);
            }
            int pick = hash(x, y, z) % 100;
            // ice where water fell
            if (ground.spire != null && (ground.near > 0.42 && ground.near < 1.1 && ground.spire.falls(x, z, 2.6) || ground.near >= 1 && y == top && ground.spire.falls(x, z, 7))) {
                return ice(pick);
            }
            if (ground.dragon > 0.5 && steep > 2 && Math.abs(VEINS.getValue(x / 130.0, z / 130.0)) < 0.022) return ice(pick);
            if (ground.rift > 0.5) {
                BlockState scar = BrightColdLandmarks.scar(x, y, z, top, pick);
                if (scar != null) return scar;
            }
            // light in the seams of the rock
            double seam = Math.abs(VEINS.getValue(x / 64.0, y / 64.0, z / 64.0));
            if (ground.dragon > 0.4 && steep > 1 && seam < 0.018 || ground.dragon <= 0.4 && y < 74 && seam < 0.011) {
                // the Earth Tribe's canyons run amber and turquoise together
                return ground.dragon > 0.4 && pick < 55 ? BrightColdOutposts.AMBER.get().defaultBlockState() : VEIN.get().defaultBlockState();
            }
            if (y >= top - 1 && steep < 4) {
                return y == top && ground.height < 80 && ground.dragon < 0.5 && ROUGH.getValue(x / 17.0, z / 17.0) > 0.35 ? s(pick < 60 ? SLATE.get() : Blocks.TUFF) : s(Blocks.SNOW_BLOCK);
            }
            if (steep < 7 && y == top && pick < 70) return s(Blocks.SNOW_BLOCK);
            return rock(y, pick);
        }

        private static BlockState ice(int pick) {
            return pick < 6 ? VEIN.get().defaultBlockState() : s(pick < 40 ? Blocks.BLUE_ICE : pick < 88 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK);
        }

        /** Cliffs are banded, and the bands wander. */
        private BlockState rock(int y, int pick) {
            int band = Math.floorMod((int) (y + ROUGH.getValue(x / 40.0, z / 40.0) * 9 + pick % 3), 31);
            if (ground.rift > 0.5) return s(band < 6 ? Blocks.DEEPSLATE : band < 9 ? Blocks.PACKED_ICE : band < 20 ? SLATE.get() : band < 26 ? Blocks.SMOOTH_BASALT : Blocks.TUFF);
            if (ground.dragon > 0.5) return s(band < 11 ? SLATE.get() : band < 14 ? Blocks.CALCITE : band < 24 ? Blocks.DEEPSLATE : Blocks.TUFF);
            return s(band < 9 ? JADE.get() : band < 13 ? Blocks.CALCITE : band < 22 ? SLATE.get() : band < 26 ? Blocks.DIORITE : pick < 60 ? JADE.get() : Blocks.ANDESITE);
        }

        private BlockState deep(int y) {
            if (hash(x, y, z) % 280 == 0) return s(SpiritualSense.SPIRIT_STONE_ORE.get());
            return s(y < 40 ? Blocks.DEEPSLATE : Blocks.STONE);
        }

        private BlockState isle(Island island, int y) {
            int pick = hash(x, y, z) % 100;
            if (island.kind == Kind.JADE) {
                int up = island.top(x, z) - y;
                return s(up == 0 ? Blocks.SNOW_BLOCK : up < 3 ? Blocks.CALCITE : pick < 55 ? JADE.get() : pick < 80 ? SLATE.get() : Blocks.PACKED_ICE);
            }
            if (island.kind == Kind.MIRROR) {
                double t = island.near(x, z);
                int up = island.top(x, z) - y;
                if (t < 0.6 && up < 2) return up == 0 ? s(Blocks.BLUE_ICE) : s(Blocks.PACKED_ICE);
                if (t < 0.67 && up < 2) return s(up == 0 && hash(x, 1, z) % 7 == 0 ? RUNE.get() : Blocks.CALCITE);
                return s(up == 0 ? Blocks.SNOW_BLOCK : up < 4 ? Blocks.CALCITE : pick < 50 ? Blocks.PACKED_ICE : JADE.get());
            }
            // the storm's own light, in cracks
            double crack = Math.abs(VEINS.getValue(x / 21.0, y / 21.0, z / 21.0));
            if (crack < 0.035) return s(pick < 55 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.AMETHYST_BLOCK);
            if (island.kind == Kind.BROKEN && y == island.top(x, z) && pick < 45) return s(pick < 25 ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE);
            // star-glass at the edges
            if (island.kind == Kind.SHARD && Math.abs(y - island.y) > island.radius * 3.4) return s(pick < 60 ? Blocks.PURPLE_STAINED_GLASS : Blocks.BLUE_ICE);
            return s(pick < 42 ? Blocks.OBSIDIAN : pick < 47 ? Blocks.CRYING_OBSIDIAN : pick < 72 ? Blocks.SMOOTH_BASALT : pick < 88 ? Blocks.BLACKSTONE : SLATE.get());
        }
    }

    // ---- being there ----

    /** Whoever drops out of the rim is set down on the nearest of the land that holds. */
    static BlockPos rescue(double x, double z) {
        double r = Math.hypot(x, z);
        if (r < 400) return ARRIVAL;
        double back = Math.min(r, RIM - 130) / r;
        BlockPos best = ARRIVAL;
        int least = 99;
        // look about for somewhere flat
        for (int i = 0; i < 60 && least > 2; i++) {
            double a = i * 2.4, out = i * 1.5;
            int px = (int) (x * back + Math.cos(a) * out), pz = (int) (z * back + Math.sin(a) * out);
            double here = height(px, pz);
            if (here < 60) continue;
            int slope = (int) (Math.abs(height(px + 2, pz) - here) + Math.abs(height(px - 2, pz) - here) + Math.abs(height(px, pz + 2) - here) + Math.abs(height(px, pz - 2) - here));
            if (slope < least) {
                least = slope;
                best = new BlockPos(px, (int) here + 1, pz);
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().dimension() != LEVEL || player.isSpectator()
                || player.getY() > MIN_Y + 6) return;
        ServerLevel level = player.serverLevel();
        BlockPos at = rescue(player.getX(), player.getZ());
        level.getChunk(at);
        int y = Math.max(at.getY(), level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()));
        player.teleportTo(at.getX() + 0.5, y, at.getZ() + 0.5);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.fallDistance = 0;
        if (!player.isCreative()) player.hurt(player.damageSources().magic(), 6);
    }

    // ---- world generation ----

    public static class Zones extends BiomeSource {
        public static final MapCodec<Zones> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RegistryOps.retrieveGetter(Registries.BIOME)).apply(i, Zones::new));
        private final List<Holder<Biome>> biomes = new ArrayList<>();

        Zones(HolderGetter<Biome> from) {
            for (Zone zone : Zone.values()) biomes.add(from.getOrThrow(zone.biome()));
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return CODEC;
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return biomes.stream();
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
            return biomes.get(zone(x * 4 + 2, y * 4 + 2, z * 4 + 2).ordinal());
        }
    }

    public static class Generator extends ChunkGenerator {
        public static final MapCodec<Generator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource)).apply(i, Generator::new));

        Generator(BiomeSource biomes) {
            super(biomes);
        }

        @Override
        protected MapCodec<? extends ChunkGenerator> codec() {
            return CODEC;
        }

        @Override
        public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
                                                           StructureManager structures, ChunkAccess chunk) {
            Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
            Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int left = chunk.getPos().getMinBlockX(), back = chunk.getPos().getMinBlockZ();
            BrightColdLandmarks.Pen pen = new BrightColdLandmarks.Pen() {
                @Override
                public void set(int x, int y, int z, BlockState state) {
                    if (x < left || x > left + 15 || z < back || z > back + 15 || y < MIN_Y || y > TOP) return;
                    chunk.setBlockState(pos.set(x, y, z), state, false);
                    floor.update(x & 15, y, z & 15, state);
                    surface.update(x & 15, y, z & 15, state);
                }

                @Override
                public boolean air(int x, int y, int z) {
                    if (x < left || x > left + 15 || z < back || z > back + 15 || y < MIN_Y || y > TOP) return false;
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    return state.isAir() || state.is(Blocks.SNOW);
                }
            };
            for (int x = left; x < left + 16; x++) {
                for (int z = back; z < back + 16; z++) {
                    Column column = new Column(x, z);
                    for (int y = column.from; y <= column.to; y++) {
                        BlockState state = column.at(y);
                        if (state != null) pen.set(x, y, z, state);
                    }
                }
            }
            BrightColdLandmarks.furnish(pen, left, back);
            return CompletableFuture.completedFuture(chunk);
        }

        @Override
        public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {}

        @Override
        public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes,
                                 StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {}

        @Override
        public void spawnOriginalMobs(WorldGenRegion region) {}

        @Override
        public int getGenDepth() {
            return HEIGHT;
        }

        @Override
        public int getSeaLevel() {
            return MIN_Y;
        }

        @Override
        public int getMinY() {
            return MIN_Y;
        }

        @Override
        public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
            Column column = new Column(x, z);
            for (int y = column.to; y >= column.from; y--) {
                BlockState state = column.at(y);
                if (state != null && !state.isAir()) return y + 1;
            }
            return level.getMinBuildHeight();
        }

        @Override
        public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
            Column column = new Column(x, z);
            BlockState[] states = new BlockState[HEIGHT];
            for (int i = 0; i < HEIGHT; i++) {
                int y = i + MIN_Y;
                BlockState state = y < column.from || y > column.to ? null : column.at(y);
                states[i] = state == null ? Blocks.AIR.defaultBlockState() : state;
            }
            return new NoiseColumn(MIN_Y, states);
        }

        @Override
        public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
            lines.add("Bright Cold: " + zone(pos.getX(), pos.getY(), pos.getZ()));
        }
    }
}

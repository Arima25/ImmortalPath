package com.immortalpath;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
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
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * The sky realm: one great floating isle of spirit forest, a peak riddled with caves, and in the peak's face
 * the sealed arch of the Immortal Ascension Gate. The whole isle is a function of position, so it is generated
 * chunk by chunk and is the same in every world.
 */
public class SkyIsle {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "sky_isle"));

    public static final int RADIUS = 220, SURFACE = 120, TERRACE = 132;
    /** The mountain's centre and reach, and how far its summit stands over the isle. */
    public static final int PEAK_Z = -100, PEAK_RADIUS = 100, PEAK_HEIGHT = 120;
    /** The face the arch is cut into; the doors stand three blocks behind it. */
    public static final int GATE_Z = -55;
    public static final int ARCH_HEIGHT = 28, ARCH_HALF = 6;
    /** Where travellers arrive, at the far end of the avenue that leads to the gate. */
    public static final BlockPos LANDING = new BlockPos(0, SURFACE + 1, 60);

    /** A hollow in the rock. */
    private record Cavern(double x, double y, double z, double rx, double ry, double rz) {}

    /** A passage, which unlike the other caves may break out into the air. */
    private record Tunnel(Vec3 from, Vec3 to) {}

    private static final List<Cavern> CAVERNS = List.of(
            new Cavern(-42, 134, -110, 18, 11, 18), new Cavern(44, 138, -102, 17, 12, 20),
            new Cavern(0, 130, -142, 22, 13, 18), new Cavern(92, 98, 40, 22, 10, 22),
            new Cavern(-100, 96, 30, 24, 10, 20));
    private static final List<Tunnel> TUNNELS = List.of(
            new Tunnel(new Vec3(-112, 123, -80), new Vec3(-42, 130, -110)),
            new Tunnel(new Vec3(112, 123, -80), new Vec3(44, 133, -102)),
            new Tunnel(new Vec3(-42, 132, -112), new Vec3(0, 128, -142)),
            new Tunnel(new Vec3(92, 124, 82), new Vec3(92, 96, 42)),
            new Tunnel(new Vec3(-100, 124, 74), new Vec3(-100, 94, 30)));
    /** Bare, twisted trees along the approach. */
    private static final int[][] DEAD_TREES = {{-17, -6}, {19, 8}, {-23, 24}, {16, 40}, {-15, 55}, {24, -24}};

    private static final SimplexNoise SHAPE = noise(11), ROUGH = noise(23), CAVE_A = noise(37), CAVE_B = noise(41);

    private static SimplexNoise noise(long seed) {
        return new SimplexNoise(new LegacyRandomSource(seed));
    }

    static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, ImmortalPath.MODID);
    static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, ImmortalPath.MODID);

    static void register(IEventBus modBus) {
        GENERATORS.register("sky_isle", () -> Generator.CODEC);
        BIOME_SOURCES.register("sky_isle", () -> Biomes.CODEC);
        GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);
    }

    // ---- the shape of the isle ----

    private static double peakDistance(int x, int z) {
        return Math.sqrt(x * x + (z - PEAK_Z) * (double) (z - PEAK_Z));
    }

    /** Half the width of the pointed arch at this height over the terrace, or -1 where there is none. */
    public static int archHalf(int height) {
        if (height < 1 || height > ARCH_HEIGHT) return -1;
        int spring = 17;
        if (height <= spring) return ARCH_HALF;
        double up = (height - spring) / (double) (ARCH_HEIGHT - spring + 1);
        return (int) Math.round(ARCH_HALF * (1 - Math.pow(up, 1.6)));
    }

    /** The cleft the gate is reached through. */
    private static boolean valley(int x, int z) {
        return z > GATE_Z && Math.abs(x) <= 14 + (z - GATE_Z) / 4;
    }

    /** Height of the walkway up to the doors: the terrace, then stairs falling one block in two. */
    private static int pathTop(int z) {
        int from = GATE_Z + 10;
        return z <= from ? TERRACE : Math.max(SURFACE, TERRACE - (z - from + 1) / 2);
    }

    /** One column of the isle. Everything about it that does not depend on height is worked out once. */
    public static final class Column {
        final int x, z, top, bottom;
        final boolean peak, avenue, outside;

        public Column(int x, int z) {
            this.x = x;
            this.z = z;
            double edge = Math.sqrt(x * x + (double) z * z) / RADIUS + SHAPE.getValue(x / 60.0, z / 60.0) * 0.08;
            outside = edge >= 1;
            avenue = Math.abs(x) <= 12 && z >= GATE_Z && z <= 80;
            int ground = avenue ? SURFACE
                    : SURFACE + (int) Math.round(SHAPE.getValue(x / 70.0, z / 70.0) * 5 + ROUGH.getValue(x / 23.0, z / 23.0) * 1.5);
            double away = peakDistance(x, z) * (1 + ROUGH.getValue(x / 31.0, z / 31.0) * 0.1);
            peak = away < PEAK_RADIUS;
            int high = ground;
            if (peak) {
                double crag = Math.max(0, ROUGH.getValue(x / 9.0, z / 9.0)) * 6;
                high = Math.max(ground, SURFACE + (int) (PEAK_HEIGHT * Math.pow(1 - away / PEAK_RADIUS, 1.15) + crag));
            }
            if (valley(x, z)) high = Math.max(ground, pathTop(z));
            top = high;
            double inward = Math.max(0, 1 - edge);
            bottom = SURFACE - 4 - (int) (Math.pow(inward, 1.4) * 80 + Math.max(0, ROUGH.getValue(x / 14.0, z / 14.0)) * 10 * inward);
        }

        public BlockState at(int y) {
            if (outside) return Blocks.AIR.defaultBlockState();
            BlockState vault = Shipwright.vault(x, y, z);
            if (vault != null) return vault;
            BlockState gate = gatework(y);
            if (gate != null) return gate;
            if (y < bottom) return Blocks.AIR.defaultBlockState();
            if (y > top) return deadTree(y);
            if (carved(y)) return Blocks.AIR.defaultBlockState();
            // a few glowing stones on the floors of the caves
            if (y < top - 3 && Math.floorMod(x * 31 + z * 17 + y * 7, 41) == 0 && carved(y + 1)) {
                return Ascension.RUNE_STONE.get().defaultBlockState();
            }
            if (y == top) return surface();
            if (peak && y > SURFACE) {
                return (y > SURFACE + 72 ? Ascension.CLOUDSTONE : Ascension.PEAK_ROCK).get().defaultBlockState();
            }
            return Ascension.CLOUDSTONE.get().defaultBlockState();
        }

        private BlockState surface() {
            if (valley(x, z) && top > SURFACE && Math.abs(x) <= 3) {
                // the stair up to the doors
                if (z > GATE_Z + 10 && pathTop(z) > pathTop(z + 1)) {
                    return Ascension.STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
                }
                return (x == 0 ? Ascension.RUNE_STONE : Ascension.BLACK_BRICK).get().defaultBlockState();
            }
            if (avenue) {
                if (Math.abs(x) <= 2) return (x == 0 ? Ascension.RUNE_STONE : Ascension.BLACK_BRICK).get().defaultBlockState();
                return Ascension.CLOUDSTONE.get().defaultBlockState();
            }
            if (valley(x, z) && top > SURFACE) return Ascension.CLOUDSTONE.get().defaultBlockState();
            // bare stone round each way into the caves, so no forest hides it
            for (Tunnel tunnel : TUNNELS) {
                double dx = x - tunnel.from.x, dz = z - tunnel.from.z;
                if (tunnel.from.y < SURFACE + 6 && dx * dx + dz * dz < 16 * 16 && Math.abs(tunnel.from.x) > 80) {
                    return Ascension.CLOUDSTONE.get().defaultBlockState();
                }
            }
            if (peak && top > SURFACE + 10) {
                return (top > SURFACE + 70 ? Ascension.CLOUDSTONE : Ascension.PEAK_ROCK).get().defaultBlockState();
            }
            return Ascension.SPIRIT_TURF.get().defaultBlockState();
        }

        /** The arch, its frame, its sealed doors, the lit cleft above it and the pillars before it. */
        private BlockState gatework(int y) {
            int height = y - TERRACE;
            int side = Math.abs(x);
            int half = archHalf(height);
            if (half >= 0 && side <= half) {
                if (z == GATE_Z - 3) {
                    // the seam between the two doors, and three bands of script across them
                    boolean lit = side == 0 || (height == 6 || height == 14 || height == 20) && side < half;
                    return (lit ? Ascension.GATE : Ascension.GATE_DOOR).get().defaultBlockState();
                }
                if (z > GATE_Z - 3 && z <= GATE_Z + 1) return Blocks.AIR.defaultBlockState();
            }
            // the frame stands a block proud of the face and follows the point of the arch
            if (z >= GATE_Z && z <= GATE_Z + 1 && height >= 0 && height <= ARCH_HEIGHT + 2
                    && side <= Math.max(0, archHalf(Math.max(1, height - 2))) + 2 && side > half) {
                boolean rune = z == GATE_Z + 1 && height % 5 == 2 && side == Math.max(0, half) + 1;
                return (rune ? Ascension.RUNE_STONE : Ascension.BLACK_BRICK).get().defaultBlockState();
            }
            // a cleft of light splitting the peak above the arch
            if (x == 0 && height > ARCH_HEIGHT + 2 && y <= SURFACE + 74) {
                if (z == GATE_Z || z == GATE_Z - 1) return Blocks.AIR.defaultBlockState();
                if (z == GATE_Z - 2) return Ascension.RUNE_STONE.get().defaultBlockState();
            }
            // paired pillars up the stair
            if (side == 6 && z > GATE_Z + 6 && z <= 42 && Math.floorMod(z - GATE_Z - 8, 12) == 0) {
                int base = pathTop(z);
                if (y > base && y <= base + 4) return Ascension.BLACK_BRICK.get().defaultBlockState();
                if (y == base + 5) return Ascension.RUNE_STONE.get().defaultBlockState();
            }
            return null;
        }

        private BlockState deadTree(int y) {
            for (int[] tree : DEAD_TREES) {
                int dx = x - tree[0], dz = z - tree[1];
                if (dz != 0 || Math.abs(dx) > 3) continue;
                int rise = y - top;
                boolean trunk = dx == 0 && rise <= 8;
                boolean limb = rise == 6 && dx < 0 || rise == 8 && dx > 0 || rise == 9 && dx == 3 || rise == 7 && dx == -3;
                if (trunk || limb) return Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState();
            }
            return Blocks.AIR.defaultBlockState();
        }

        private boolean carved(int y) {
            // never under the gate or its stair
            if (Math.abs(x) < 26 && z > GATE_Z - 14 && z < GATE_Z + 45 && y > SURFACE - 8) return false;
            for (Tunnel tunnel : TUNNELS) {
                Vec3 along = tunnel.to.subtract(tunnel.from);
                Vec3 to = new Vec3(x, y, z).subtract(tunnel.from);
                double t = Math.max(0, Math.min(1, to.dot(along) / along.lengthSqr()));
                if (to.subtract(along.scale(t)).lengthSqr() < 10.5) return true;
            }
            // elsewhere the caves keep a roof over them and a floor under them
            if (y > top - 4 || y < bottom + 4) return false;
            for (Cavern c : CAVERNS) {
                double dx = (x - c.x) / c.rx, dy = (y - c.y) / c.ry, dz = (z - c.z) / c.rz;
                if (dx * dx + dy * dy + dz * dz < 1 + ROUGH.getValue(x / 8.0, y / 8.0, z / 8.0) * 0.25) return true;
            }
            return Math.abs(CAVE_A.getValue(x / 34.0, y / 22.0, z / 34.0)) < 0.09
                    && Math.abs(CAVE_B.getValue(x / 34.0, y / 22.0, z / 34.0)) < 0.09;
        }
    }

    public static BlockState block(int x, int y, int z) {
        return new Column(x, z).at(y);
    }

    /** Whoever falls from the isle is caught by the sky and set down where they came in, bruised. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level().dimension() == LEVEL
                && player.getY() < 20 && !player.isSpectator() && !player.isCreative()) {
            player.teleportTo(player.serverLevel(), 0.5, LANDING.getY(), LANDING.getZ() + 0.5, 180, 0);
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.fallDistance = 0;
            player.hurt(player.damageSources().fellOutOfWorld(), 6);
        }
    }

    // ---- world generation ----

    public static class Biomes extends BiomeSource {
        public static final MapCodec<Biomes> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Biome.CODEC.fieldOf("forest").forGetter(b -> b.forest),
                Biome.CODEC.fieldOf("peaks").forGetter(b -> b.peaks)
        ).apply(i, Biomes::new));
        private final Holder<Biome> forest, peaks;

        public Biomes(Holder<Biome> forest, Holder<Biome> peaks) {
            this.forest = forest;
            this.peaks = peaks;
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return CODEC;
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return Stream.of(forest, peaks);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
            return peakDistance(x * 4, z * 4) < PEAK_RADIUS - 8 ? peaks : forest;
        }
    }

    public static class Generator extends ChunkGenerator {
        public static final MapCodec<Generator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource)
        ).apply(i, Generator::new));
        private static final int HEIGHT = 320;

        public Generator(BiomeSource biomes) {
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
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    Column column = new Column(chunk.getPos().getBlockX(x), chunk.getPos().getBlockZ(z));
                    if (column.outside) continue;
                    int to = Math.min(HEIGHT - 1, Math.max(column.top + 12, TERRACE + ARCH_HEIGHT + 4));
                    for (int y = Math.max(1, column.bottom - 1); y <= to; y++) {
                        BlockState state = column.at(y);
                        if (state.isAir()) continue;
                        chunk.setBlockState(pos.set(x, y, z), state, false);
                        floor.update(x, y, z, state);
                        surface.update(x, y, z, state);
                    }
                }
            }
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
            return 0;
        }

        @Override
        public int getMinY() {
            return 0;
        }

        @Override
        public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
            Column column = new Column(x, z);
            return column.outside ? level.getMinBuildHeight() : column.top + 1;
        }

        @Override
        public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
            Column column = new Column(x, z);
            BlockState[] states = new BlockState[HEIGHT];
            for (int y = 0; y < HEIGHT; y++) states[y] = column.at(y);
            return new NoiseColumn(0, states);
        }

        @Override
        public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {}
    }
}

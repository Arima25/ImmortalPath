package com.immortalpath;

import com.immortalpath.RealmFork.Shore;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The five shores past the fork besides the {@link BrightColdDimension}, and the one generator that makes them, the void and the
 * fork itself. Each place is a function of position: its {@link Land} says what one column holds.
 */
public class ImmortalShores {
    static final int HEIGHT = 256, REACH = 170;
    private static final SimplexNoise EDGE = noise(501), HILLS = noise(502), ROUGH = noise(503), VEINS = noise(504);

    private static SimplexNoise noise(long seed) {
        return new SimplexNoise(new LegacyRandomSource(seed));
    }

    /** One column: the lowest and highest block it may hold, and what is at each height (null for air). */
    abstract static class Column {
        int from = 1, to = 0;

        abstract BlockState at(int y);
    }

    /** The places the generator knows, by the name in the dimension file. */
    enum Land {
        VOID, FORK, GHOST_BLOOD, BEAST_STAR, ASHEN_SPIRE, MIRROR_SEA, STAR_GRAVE;

        static final Codec<Land> CODEC = Codec.STRING.xmap(s -> valueOf(s.toUpperCase(Locale.ROOT)),
                l -> l.name().toLowerCase(Locale.ROOT));

        Column column(int x, int z) {
            return switch (this) {
                case VOID -> voidColumn(x, z);
                case FORK -> forkColumn(x, z);
                case GHOST_BLOOD -> new GhostBloodDimension(x, z);
                case BEAST_STAR -> new Wilds(x, z);
                case ASHEN_SPIRE -> new Furnace(x, z);
                case MIRROR_SEA -> new Mirror(x, z);
                case STAR_GRAVE -> new Grave(x, z);
            };
        }
    }

    private static BlockState s(Block block) {
        return block.defaultBlockState();
    }

    static int hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return (h ^ h >>> 16) & 0x7FFFFFFF;
    }

    // ---- the void: unseen decks, and a dark isle to the south of each ----

    private static Column voidColumn(int x, int z) {
        int dx = Math.floorMod(x + AscensionPassage.SLOT / 2, AscensionPassage.SLOT) - AscensionPassage.SLOT / 2;
        Column column = new Column() {
            @Override
            BlockState at(int y) {
                return Math.abs(z) < 40 ? CrossingShip.timber(dx, y - AscensionPassage.DECK, z) : darkIsle(dx, y - AscensionPassage.DECK, z - AscensionPassage.SEA);
            }
        };
        boolean ship = Math.abs(dx) <= 8 && Math.abs(z) <= 18;
        boolean isle = Math.abs(dx) <= 9 && Math.abs(z - AscensionPassage.SEA) <= 9;
        if (ship || isle) {
            column.from = AscensionPassage.DECK - 8;
            column.to = AscensionPassage.DECK + 7;
        }
        return column;
    }

    /** Sixteen blocks of wet black stone, with the stumps of someone's pillars. */
    static BlockState darkIsle(int x, int y, int z) {
        if (x < -8 || x > 7 || z < -8 || z > 7 || y > 3) return null;
        double r = Math.hypot(x + 0.5, z + 0.5);
        if (y >= 0) {
            boolean stump = (x == -6 || x == 5) && (z == -5 || z == 4);
            return stump && y <= hash(x, 0, z) % 4 ? s(y == 0 ? Blocks.CHISELED_DEEPSLATE : Blocks.POLISHED_DEEPSLATE) : null;
        }
        if (y < -1 - (int) ((11 - r) * 0.6)) return null;
        int pick = hash(x, y, z) % 12;
        return s(y == -1 ? pick < 2 ? Blocks.CRYING_OBSIDIAN : pick < 6 ? Blocks.SCULK : Blocks.BLACKSTONE : Blocks.DEEPSLATE);
    }

    private static Column forkColumn(int x, int z) {
        Column column = new Column() {
            @Override
            BlockState at(int y) {
                return RealmFork.block(x, y, z);
            }
        };
        if (x * x + z * z < 100 * 100) {
            column.from = RealmFork.BASE - 26;
            column.to = RealmFork.LEDGE + 20;
        }
        return column;
    }

    // ---- the shores ----

    /** A floating land: flat where travellers arrive, ragged at the rim, tapering underneath. */
    private abstract static class Isle extends Column {
        final int x, z;
        final double edge, middle;
        int top, bottom;

        Isle(int x, int z) {
            this.x = x;
            this.z = z;
            middle = Math.hypot(x, z);
            edge = middle / REACH + EDGE.getValue(x / 50.0, z / 50.0) * 0.1;
        }

        void ground(int height, int room) {
            top = height;
            if (edge >= 1) return;
            double inward = 1 - edge;
            bottom = 74 - (int) (Math.pow(inward, 1.3) * 58 + Math.max(0, ROUGH.getValue(x / 12.0, z / 12.0)) * 8 * inward);
            from = Math.max(1, bottom);
            to = Math.min(HEIGHT - 1, top + room);
        }

        /** 0 at the landing, 1 once the land may do as it likes. */
        double free() {
            return Math.clamp((middle - 9) / 16, 0, 1);
        }

        abstract BlockState above(int rise);

        abstract BlockState skin();

        abstract BlockState flesh(int y);

        @Override
        BlockState at(int y) {
            if (y > top) return above(y - top);
            if (middle < 7.5 && y == top) return s(middle > 6.4 ? Blocks.CHISELED_STONE_BRICKS : middle < 1.5 ? Blocks.SEA_LANTERN : Blocks.POLISHED_ANDESITE);
            if (y == top) return skin();
            // the ore that immortals trade in runs richer here
            if (y < top - 5 && hash(x, y, z) % 260 == 0) return s(SpiritualSense.SPIRIT_STONE_ORE.get());
            return flesh(y);
        }
    }

    /** The nearest of a grid of jittered points. */
    private record Spot(int x, int z, int seed, double away) {
        static Spot near(int x, int z, int grid) {
            Spot best = null;
            int cx = Math.floorDiv(x, grid), cz = Math.floorDiv(z, grid);
            for (int i = cx - 1; i <= cx + 1; i++) {
                for (int j = cz - 1; j <= cz + 1; j++) {
                    int seed = hash(i, grid, j);
                    int px = i * grid + grid / 4 + seed % (grid / 2), pz = j * grid + grid / 4 + seed / 97 % (grid / 2);
                    double away = Math.hypot(x - px, z - pz);
                    if (best == null || away < best.away) best = new Spot(px, pz, seed, away);
                }
            }
            return best;
        }
    }

    /** The Beast-Star Current: knife ridges and trees with amber in their crowns. */
    private static class Wilds extends Isle {
        private final Spot tree;
        private final double steep;

        Wilds(int x, int z) {
            super(x, z);
            double ridge = Math.pow(1 - Math.abs(HILLS.getValue(x / 85.0, z / 85.0)), 3);
            steep = ridge * free();
            tree = Spot.near(x, z, 17);
            ground((int) Math.round(80 + steep * 44 * Math.clamp((1 - edge) * 5, 0, 1) + ROUGH.getValue(x / 19.0, z / 19.0) * 2 * free()), 26);
        }

        @Override
        BlockState above(int rise) {
            if (free() < 1 || steep > 0.62 || edge > 0.93) return null;
            int tall = 11 + tree.seed % 7;
            if (tree.away < 1.6 && rise <= tall) return s(Blocks.JUNGLE_LOG);
            double up = (rise - tall) * 1.5;
            if (tree.away * tree.away + up * up < 30) {
                return hash(x, rise, z) % 60 == 0 ? s(Blocks.OCHRE_FROGLIGHT)
                        : s(Blocks.JUNGLE_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
            }
            return rise == 1 && hash(x, 4, z) % 5 == 0 ? s(hash(x, 5, z) % 3 == 0 ? Blocks.FERN : Blocks.SHORT_GRASS) : null;
        }

        @Override
        BlockState skin() {
            return s(steep > 0.62 ? hash(x, 2, z) % 3 == 0 ? Blocks.SANDSTONE : Blocks.TERRACOTTA : Blocks.GRASS_BLOCK);
        }

        @Override
        BlockState flesh(int y) {
            return s(y > top - 3 ? steep > 0.62 ? Blocks.TERRACOTTA : Blocks.DIRT : Blocks.STONE);
        }
    }

    /** The Ashen Spire: black islands and needles in a sea of magma, held by a rim of basalt. */
    private static class Furnace extends Isle {
        private static final int SEA = 66;
        private final Spot spire;
        private final boolean sea;

        Furnace(int x, int z) {
            super(x, z);
            spire = Spot.near(x, z, 38);
            double land = HILLS.getValue(x / 48.0, z / 48.0) + (1 - free()) * 2 + Math.max(0, 1 - spire.away / 12);
            boolean rim = edge > 0.9;
            sea = !rim && land < 0.05;
            int height = sea ? SEA - 5 : SEA + 2 + (int) (Math.min(1, Math.max(0, land)) * 6 * free());
            if (rim) height = SEA + 4;
            else if (free() == 1 && spire.away < 11) height = Math.max(height, SEA + (int) ((11 - spire.away) * (3 + spire.seed % 3)));
            ground(height, sea ? 5 : 2);
        }

        @Override
        BlockState above(int rise) {
            return sea ? top + rise <= SEA ? s(Blocks.LAVA) : null : null;
        }

        @Override
        BlockState skin() {
            int pick = hash(x, 3, z) % 9;
            return s(sea ? Blocks.BASALT : pick == 0 ? Blocks.MAGMA_BLOCK : pick < 4 ? Blocks.TUFF : Blocks.BLACKSTONE);
        }

        @Override
        BlockState flesh(int y) {
            return s(hash(x, y, z) % 30 == 0 ? Blocks.MAGMA_BLOCK : hash(x, y, z) % 45 == 1 ? Blocks.GILDED_BLACKSTONE : Blocks.BASALT);
        }
    }

    /** The Mirror Sea: water a block deep to the horizon, and pagodas on their own reflections. */
    private static class Mirror extends Isle {
        private static final int SEA = 78;
        private final Spot isle;
        private final boolean dry;

        Mirror(int x, int z) {
            super(x, z);
            isle = Spot.near(x, z, 46);
            boolean rim = edge > 0.95;
            dry = rim || middle < 9 || isle.away < 9.5;
            ground(rim ? SEA + 1 : middle < 9 ? SEA + 1 : isle.away < 9.5 ? SEA + 1 + (isle.away < 7.5 ? 1 : 0) : SEA - 1, 20);
        }

        @Override
        BlockState above(int rise) {
            if (!dry) {
                return rise == 1 ? s(Blocks.WATER) : rise == 2 && hash(x, 1, z) % 130 == 0 ? s(Blocks.LILY_PAD) : null;
            }
            if (isle.away > 9.5 || middle < 24) return null;
            return isle.seed % 2 == 0 ? pagoda(rise) : cherry(rise);
        }

        /** Three storeys, each narrower, each with its own eaves. */
        private BlockState pagoda(int rise) {
            int dx = Math.abs(x - isle.x), dz = Math.abs(z - isle.z), far = Math.max(dx, dz);
            for (int storey = 0; storey < 3; storey++) {
                int base = storey * 5, half = 4 - storey;
                int h = rise - base;
                if (h < 1 || h > 5) continue;
                if (h == 5) return far <= half + 1 ? s(far > half - 1 || storey == 2 ? Blocks.CHERRY_PLANKS : Blocks.SMOOTH_QUARTZ) : null;
                if (dx == half && dz == half) return s(Blocks.QUARTZ_PILLAR);
                return h == 3 && far == 0 ? s(Blocks.PEARLESCENT_FROGLIGHT) : null;
            }
            return rise <= 18 && far == 0 ? s(Blocks.END_ROD) : null;
        }

        private BlockState cherry(int rise) {
            if (isle.away < 0.8 && rise <= 6) return s(Blocks.CHERRY_LOG);
            double up = (rise - 7) * 1.7;
            return isle.away * isle.away + up * up < 22 ? s(Blocks.CHERRY_LEAVES).setValue(LeavesBlock.PERSISTENT, true)
                    : rise == 1 && hash(x, 2, z) % 3 == 0 ? s(Blocks.PINK_PETALS) : null;
        }

        @Override
        BlockState skin() {
            return s(dry ? isle.away < 7.5 && middle > 9 ? Blocks.GRASS_BLOCK : Blocks.SMOOTH_QUARTZ : Blocks.WHITE_CONCRETE);
        }

        @Override
        BlockState flesh(int y) {
            return s(y > top - 3 ? Blocks.CALCITE : Blocks.DIORITE);
        }
    }

    /** The Star-Grave: a firmament in pieces, near enough to leap between, with the pillars of dead sects on them. */
    private static class Grave extends Column {
        private final int x, z;
        private final Spot shard;
        private final double away, reach;
        private final int top;

        Grave(int x, int z) {
            this.x = x;
            this.z = z;
            double middle = Math.hypot(x, z);
            Spot near = Spot.near(x, z, 30);
            boolean home = middle < 17 || Math.hypot(near.x, near.z) < 22;
            shard = near;
            away = home ? middle : near.away;
            reach = (home ? 17 : 11 + near.seed % 6) + ROUGH.getValue(x / 7.0, z / 7.0) * 1.8;
            top = home ? 80 : 80 + (int) Math.round(HILLS.getValue(near.x / 90.0, near.z / 90.0) * 9);
            if (away < reach && middle < REACH + 20) {
                from = top - 2 - (int) ((reach - away) * 1.3);
                to = top + 12;
            }
        }

        @Override
        BlockState at(int y) {
            int pick = hash(x, y, z) % 40;
            if (y > top) {
                // broken colonnades
                int dx = Math.floorMod(x - shard.x, 6), dz = Math.floorMod(z - shard.z, 6);
                int tall = hash(x, 7, z) % 11;
                boolean pillar = dx == 3 && dz == 3 && away > 7 && away < reach - 2;
                return pillar && y - top <= tall ? s(Blocks.PURPUR_PILLAR) : y == top + 1 && hash(x, 8, z) % 70 == 0 ? s(Blocks.AMETHYST_CLUSTER) : null;
            }
            if (y == top) return s(away < 1.5 && shard.seed % 3 == 0 ? Blocks.CRYING_OBSIDIAN : pick < 14 ? Blocks.END_STONE : pick < 18 ? Blocks.PURPUR_BLOCK : Blocks.OBSIDIAN);
            return s(pick == 0 ? SpiritualSense.SPIRIT_STONE_ORE.get() : pick < 6 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
        }
    }

    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, ImmortalPath.MODID);

    static void register(IEventBus modBus) {
        GENERATORS.register("immortal_shore", () -> Generator.CODEC);
        GENERATORS.register(modBus);
    }

    // ---- being there ----

    static Land land(Shore shore) {
        return Land.valueOf(shore.name());
    }

    static BlockPos landing(Shore shore) {
        Column column = land(shore).column(0, 0);
        int y = column instanceof Isle isle ? isle.top : 80;
        return new BlockPos(0, y + 1, 0);
    }

    /** What a shore has to say to a newcomer. */
    static void greet(Player player, Shore shore) {
        player.displayClientMessage(Component.translatable("shore.immortalpath." + shore.name().toLowerCase(Locale.ROOT) + ".arrival"), false);
        if (shore == Shore.ASHEN_SPIRE && marked(player)) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.ember_mark").withColor(0xFF6A1E), false);
        }
    }

    /** Surtr's kin smell his child's blood on whoever felled Suruhtra. */
    static boolean marked(Player player) {
        return Cultivation.of(player).social.suruhtra > 0;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        Shore shore = Shore.of(player.level().dimension());
        if (shore == null || shore == Shore.BRIGHT_COLD) return;
        if (player.getY() < 4 && !player.isCreative()) {
            BlockPos at = landing(shore);
            player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.fallDistance = 0;
            player.hurt(player.damageSources().magic(), 6);
        }
        if (shore == Shore.STAR_GRAVE) VoidCreatures.haunt(player);
        if (shore == Shore.ASHEN_SPIRE && player.tickCount % 900 == 300 && marked(player) && !player.isCreative()) hunt(player);
    }

    /** Ember disciples come for the marked, two at a time and never more than four. */
    static int hunt(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (level.getDifficulty() == Difficulty.PEACEFUL || level.getEntitiesOfClass(SectContent.SectFighter.class,
                new AABB(player.blockPosition()).inflate(40)).size() >= 4) return 0;
        int came = 0;
        for (int tries = 0; tries < 12 && came < 2; tries++) {
            double turn = player.getRandom().nextDouble() * Math.PI * 2;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.blockPosition().offset(
                    (int) (Math.cos(turn) * 16), 0, (int) (Math.sin(turn) * 16)));
            if (at.getY() < 10 || !level.getBlockState(at.below()).isCollisionShapeFullBlock(level, at.below())) continue;
            var hunter = SectContent.DISCIPLE.get().spawn(level, at, MobSpawnType.EVENT);
            if (hunter == null) continue;
            hunter.setTarget(player);
            came++;
        }
        return came;
    }

    // ---- world generation ----

    public static class Generator extends ChunkGenerator {
        public static final MapCodec<Generator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
                Land.CODEC.fieldOf("land").forGetter(g -> g.land)
        ).apply(i, Generator::new));
        private final Land land;

        Generator(BiomeSource biomes, Land land) {
            super(biomes);
            this.land = land;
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
                    Column column = land.column(chunk.getPos().getBlockX(x), chunk.getPos().getBlockZ(z));
                    for (int y = column.from; y <= column.to; y++) {
                        BlockState state = column.at(y);
                        if (state == null || state.isAir()) continue;
                        chunk.setBlockState(pos.set(x, y, z), state, false);
                        if (land == Land.GHOST_BLOOD && state.is(GhostBloodBlocks.EYE.get())) {
                            var at = new BlockPos(chunk.getPos().getBlockX(x), y, chunk.getPos().getBlockZ(z));
                            chunk.setBlockEntity(new GhostBloodBlocks.Node(at, state));
                        }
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
            Column column = land.column(x, z);
            for (int y = column.to; y >= column.from; y--) {
                BlockState state = column.at(y);
                if (state != null && !state.isAir()) return y + 1;
            }
            return level.getMinBuildHeight();
        }

        @Override
        public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
            Column column = land.column(x, z);
            BlockState[] states = new BlockState[HEIGHT];
            for (int y = 0; y < HEIGHT; y++) {
                BlockState state = y < column.from || y > column.to ? null : column.at(y);
                states[y] = state == null ? Blocks.AIR.defaultBlockState() : state;
            }
            return new NoiseColumn(0, states);
        }

        @Override
        public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {}
    }
}

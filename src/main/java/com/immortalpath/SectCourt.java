package com.immortalpath;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntBinaryOperator;

/**
 * The great sects' seats: a stair up from the land, disciples on the way, an arena where the master waits, a hall
 * behind. Two float above the mountains; the Ghost Valley lies in a chasm it cuts for itself. The pieces are written by
 * gen_thunder_court.py, gen_loom_court.py and gen_ghost_valley.py.
 *
 * <p>The heart block in the arena floor runs a court: it posts the disciples, sets the master in his place once, and
 * guards the arena while he lives. A sect's invitation makes its disciples let the bearer pass until one is struck.
 *
 * <p>Places below are given from the heart: north is -z, and the way in is from the south.
 */
public class SectCourt {
    /** Half the thunder arena's floor, where its four spires stand, and how high they reach. */
    public static final int ARENA = 20, SPIRE = 22;
    /** The loom's round platform, its five pillars and the circle they stand on. */
    public static final int ROUND = 19, PILLAR = 12;
    public static final double PILLARS = 16.5;
    private static final int FLIGHT = 8, MAX_FLIGHTS = 12, LANDING = 7, JOG = 8;
    private static final String GUARD = "ip_court";

    public enum Kind {
        /** The Gilded Thunder Court and Thunder Lord Kang. */
        THUNDER("thunder", 56, 0, new int[][]{{-4, 1, 53}, {4, 1, 53}, {-7, 1, 46}, {7, 1, 46}, {-3, 1, 28}, {3, 1, 28},
                {-42, 1, 6}, {-38, 1, 2}, {42, 1, 6}, {38, 1, 2}}),
        /** The Cerulean Loom Pavilion and Lan Zhen, the Azure Tiger. */
        LOOM("loom", 41, 0, new int[][]{{-3, 1, 37}, {3, 1, 37}, {-3, 1, 24}, {3, 1, 24}, {33, 1, -4}, {39, 1, 4},
                {45, 1, -2}, {-3, 1, -30}, {3, 21, -50},
                // patrols on the landings of the winding stair, wherever it is long enough to have them
                {4, -15, 59}, {4, -31, 82}, {4, -47, 105}}),
        /** The Ghost Valley and the White Bone Ghost Devil. Its disciples stand well back from the altar. */
        GHOST("ghost", 58, 8, new int[][]{{-2, 9, 53}, {2, 9, 53}, {-2, 1, 37}, {2, 1, 37}, {36, 1, 2}, {37, 1, -2},
                {-36, 1, 2}, {-37, 1, -2}, {-10, 11, -31}, {10, 11, -31}});

        public final String sect;
        /** Where the stair outside begins: how far south, and how high above the heart. */
        final int stairZ, stairY;
        final int[][] posts;

        Kind(String sect, int stairZ, int stairY, int[][] posts) {
            this.sect = sect;
            this.stairZ = stairZ;
            this.stairY = stairY;
            this.posts = posts;
        }

        public HeartBlock heart() {
            return (switch (this) {
                case THUNDER -> HEART_BLOCK;
                case LOOM -> AZURE_HEART_BLOCK;
                case GHOST -> GHOST_HEART_BLOCK;
            }).get();
        }

        public Item invitation() {
            return (switch (this) {
                case THUNDER -> INVITATION;
                case LOOM -> AZURE_INVITATION;
                case GHOST -> GHOST_INVITATION;
            }).get();
        }

        EntityType<SectContent.SectFighter> disciple() {
            return (switch (this) {
                case THUNDER -> Foes.THUNDER_DISCIPLE;
                case LOOM -> Foes.LOOM_DISCIPLE;
                case GHOST -> Foes.GHOST_DISCIPLE;
            }).get();
        }

        EntityType<SectContent.SectFighter> master() {
            return (switch (this) {
                case THUNDER -> Foes.THUNDER_ELDER;
                case LOOM -> Foes.LOOM_ELDER;
                case GHOST -> Foes.GHOST_ELDER;
            }).get();
        }

        /** Where the master waits, from the heart. */
        BlockPos seat() {
            return switch (this) {
                case THUNDER -> new BlockPos(0, 3, -24);
                case LOOM -> new BlockPos(0, 1, 0);
                case GHOST -> new BlockPos(0, 2, 0);
            };
        }

        /** What its lines to a comer are filed under. */
        String voice() {
            return this == LOOM ? "azure" : sect;
        }

        /** Whether this place is within the walls, where stepping brings the master out. */
        boolean within(int x, int y, int z) {
            if (this == GHOST) return y >= -2 && y <= 14 && x * x + z * z <= 23 * 23;
            if (y < 0 || y > 14) return false;
            return this == THUNDER ? Math.abs(x) <= 21 && z >= -27 && z <= 22 : x * x + z * z <= 26 * 26;
        }

        /** What of the arena is kept whole while the master lives. */
        boolean keeps(int x, int y, int z) {
            if (this == GHOST) {
                int flat = x * x + z * z;
                // the floor, the altar with its obelisks, and the ribs that ring them
                return y >= 0 && y <= 1 && flat <= 22 * 22 || y >= 0 && y <= 5 && Math.abs(x) <= 4 && Math.abs(z) <= 4
                        || y >= 0 && y <= 16 && flat >= 14 * 14 && flat <= 23 * 23;
            }
            if (this == THUNDER) {
                boolean floor = y == 0 && Math.abs(x) <= 22 && Math.abs(z) <= 22;
                return floor || y >= 0 && y <= SPIRE && Math.abs(Math.abs(x) - ARENA) <= 1 && Math.abs(Math.abs(z) - ARENA) <= 1;
            }
            if (y == 0 && x * x + z * z <= ROUND * ROUND + 4) return true;
            if (y < 0 || y > PILLAR + 1) return false;
            for (int i = 0; i < 5; i++) {
                BlockPos at = pillar(i);
                if (Math.abs(x - at.getX()) <= 1 && Math.abs(z - at.getZ()) <= 1) return true;
            }
            return false;
        }
    }

    /** The five pillars, metal wood water fire earth, as gen_loom_court.py stands them. */
    public static BlockPos pillar(int i) {
        double angle = Math.toRadians(36 + i * 72);
        return new BlockPos((int) Math.round(Math.cos(angle) * PILLARS), 0, (int) Math.round(Math.sin(angle) * PILLARS));
    }

    private static final DeferredRegister<StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, ImmortalPath.MODID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, ImmortalPath.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);

    private static final DeferredHolder<StructureType<?>, StructureType<Compound>> THUNDER_TYPE =
            STRUCTURES.register("thunder_court", () -> () -> Compound.THUNDER);
    private static final DeferredHolder<StructureType<?>, StructureType<Compound>> LOOM_TYPE =
            STRUCTURES.register("loom_court", () -> () -> Compound.LOOM);
    private static final DeferredHolder<StructureType<?>, StructureType<Compound>> GHOST_TYPE =
            STRUCTURES.register("ghost_court", () -> () -> Compound.GHOST);
    private static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE =
            PIECES.register("sect_court", () -> (StructurePieceType.StructureTemplateType) Piece::new);

    private static DeferredBlock<HeartBlock> heartBlock(String name, Kind kind) {
        return SectContent.BLOCKS.registerBlock(name, p -> new HeartBlock(p, kind),
                BlockBehaviour.Properties.of().strength(-1, 3600000).noLootTable().sound(SoundType.STONE).lightLevel(s -> 10));
    }

    public static final DeferredBlock<HeartBlock> HEART_BLOCK = heartBlock("thunder_anchor", Kind.THUNDER);
    public static final DeferredBlock<HeartBlock> AZURE_HEART_BLOCK = heartBlock("azure_anchor", Kind.LOOM);
    /** The revival altar: the Ghost Devil's third life rises from here. */
    public static final DeferredBlock<HeartBlock> GHOST_HEART_BLOCK = heartBlock("revival_altar_anchor", Kind.GHOST);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Heart>> HEART =
            BLOCK_ENTITIES.register("sect_anchor", () -> BlockEntityType.Builder
                    .of(Heart::new, HEART_BLOCK.get(), AZURE_HEART_BLOCK.get(), GHOST_HEART_BLOCK.get()).build(null));
    public static final DeferredItem<Item> INVITATION = SectContent.ITEMS.registerSimpleItem("thunder_invitation",
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> AZURE_INVITATION = SectContent.ITEMS.registerSimpleItem("azure_invitation",
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> GHOST_INVITATION = SectContent.ITEMS.registerSimpleItem("ghost_invitation",
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Laid on the Loom's heart after its master has fallen, it calls him back for another bout. */
    public static final DeferredItem<Item> CHALLENGE = SectContent.ITEMS.registerSimpleItem("azure_challenge",
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    static void register(IEventBus modBus) {
        GhostValley.init();
        STRUCTURES.register(modBus);
        PIECES.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        NeoForge.EVENT_BUS.register(SectCourt.class);
        if (FMLEnvironment.dist.isClient()) SectCourtClient.register(modBus);
    }

    // ---- the shape of the place ----

    /** One template and where its low corner goes. */
    public record Part(ResourceLocation template, BlockPos corner) {}

    private static Part part(BlockPos heart, String name, int x, int y, int z) {
        return new Part(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name), heart.offset(x, y, z));
    }

    /** The corners here are those of the two generator scripts. */
    public static List<Part> layout(Kind kind, BlockPos heart, IntBinaryOperator ground) {
        List<Part> parts = new ArrayList<>();
        if (kind == Kind.THUNDER) {
            parts.add(part(heart, "thunder_court/thunder_arena", -22, -20, -27));
            parts.add(part(heart, "thunder_court/thunder_main_hall", -21, -14, -55));
            parts.add(part(heart, "thunder_court/thunder_bridge", -4, -5, 23));
            parts.add(part(heart, "thunder_court/thunder_bridge", -4, -5, 33));
            parts.add(part(heart, "thunder_court/thunder_bridge_side", -32, -5, -4));
            parts.add(part(heart, "thunder_court/thunder_bridge_side", 23, -5, -4));
            parts.add(part(heart, "thunder_court/thunder_pagoda_west", -52, -16, -10));
            parts.add(part(heart, "thunder_court/thunder_pagoda_east", 32, -16, -10));
            parts.add(part(heart, "thunder_court/thunder_gate", -15, -14, 43));
        } else if (kind == Kind.GHOST) {
            // the corners of gen_ghost_valley.py's cuts
            parts.add(part(heart, "ghost_court/ghost_altar_arena", -23, -18, -23));
            parts.add(part(heart, "ghost_court/ghost_fortress_hall", -23, -18, -57));
            parts.add(part(heart, "ghost_court/ghost_bridge_path", -23, -18, 24));
            parts.add(part(heart, "ghost_court/ghost_side_shrine_west", -57, -18, -23));
            parts.add(part(heart, "ghost_court/ghost_side_shrine_east", 24, -18, -23));
            parts.add(part(heart, "ghost_court/ghost_cliff_northwest", -57, -18, -57));
            parts.add(part(heart, "ghost_court/ghost_cliff_northeast", 24, -18, -57));
            parts.add(part(heart, "ghost_court/ghost_cliff_southwest", -57, -18, 24));
            parts.add(part(heart, "ghost_court/ghost_cliff_southeast", 24, -18, 24));
        } else {
            parts.add(part(heart, "loom_court/azure_main_hall", -30, -28, -64));
            parts.add(part(heart, "loom_court/azure_bridge_waterfall", -30, -22, -39));
            parts.add(part(heart, "loom_court/azure_arena", -22, -34, -21));
            parts.add(part(heart, "loom_court/azure_disciple_courtyard", 20, -26, -16));
            parts.add(part(heart, "loom_court/azure_gatehouse", -9, -18, 20));
        }
        int flights = flights(kind, heart, ground);
        for (int i = 0; i < (flights < 0 ? MAX_FLIGHTS : flights); i++) {
            int y = kind.stairY - FLIGHT * i, z = flightStart(kind, i), x = flightShift(kind, i);
            if (kind == Kind.GHOST) {
                parts.add(part(heart, "ghost_court/ghost_stair", -4, y - 11, z));
                continue;
            }
            if (kind == Kind.THUNDER) {
                parts.add(part(heart, "thunder_court/thunder_stair", -3, y - 11, z));
                continue;
            }
            parts.add(part(heart, "loom_court/azure_stairway", x - 3, y - 11, z));
            // after every second flight the way turns aside, alternately east and west
            if (i % 2 == 1 && i + 1 < (flights < 0 ? MAX_FLIGHTS : flights)) {
                boolean east = i % 4 == 1;
                parts.add(part(heart, "loom_court/azure_landing_" + (east ? "east" : "west"), -3, y - FLIGHT - 9, z + FLIGHT));
            }
        }
        return parts;
    }

    private static int flightStart(Kind kind, int i) {
        return kind.stairZ + FLIGHT * i + (kind == Kind.LOOM ? LANDING * (i / 2) : 0);
    }

    private static int flightShift(Kind kind, int i) {
        return kind == Kind.LOOM && (i / 2) % 2 == 1 ? JOG : 0;
    }

    /** How many stair flights it takes to meet the ground, or -1 if it is out of reach. */
    public static int flights(Kind kind, BlockPos heart, IntBinaryOperator ground) {
        for (int i = 0; i < MAX_FLIGHTS; i++) {
            int x = heart.getX() + flightShift(kind, i), z = heart.getZ() + flightStart(kind, i) + FLIGHT - 1;
            if (ground.applyAsInt(x, z) - 1 >= heart.getY() + kind.stairY - FLIGHT * (i + 1)) return i + 1;
        }
        return -1;
    }

    private static StructurePlaceSettings settings() {
        return new StructurePlaceSettings().setIgnoreEntities(true);
    }

    /** Raises the whole compound about this heart, for operators and tests. */
    public static void build(ServerLevel level, Kind kind, BlockPos heart, IntBinaryOperator ground) {
        for (Part part : layout(kind, heart, ground)) {
            level.getStructureManager().getOrCreate(part.template())
                    .placeInWorld(level, part.corner(), part.corner(), settings(), level.random, 2);
        }
    }

    /** /immortalpath buildsect thundercourt or loomcourt: before the builder, high enough for a stair. */
    static BlockPos buildAhead(ServerLevel level, Kind kind, BlockPos from) {
        IntBinaryOperator ground = (x, z) -> {
            level.getChunk(x >> 4, z >> 4);
            return level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        };
        int z = from.getZ() - kind.stairZ - 40;
        int y = Mth.clamp(ground.applyAsInt(from.getX(), z + kind.stairZ + 39) + 39, level.getMinBuildHeight() + 40,
                level.getMaxBuildHeight() - 60);
        // the valley sits in the land, its floor level with it
        if (kind == Kind.GHOST) {
            y = Math.max(level.getMinBuildHeight() + 20, ground.applyAsInt(from.getX(), z + kind.stairZ + 39) - 1);
        }
        BlockPos heart = new BlockPos(from.getX(), y, z);
        build(level, kind, heart, ground);
        return heart;
    }

    public static class Compound extends Structure {
        public static final MapCodec<Compound> THUNDER = simpleCodec(s -> new Compound(s, Kind.THUNDER));
        public static final MapCodec<Compound> LOOM = simpleCodec(s -> new Compound(s, Kind.LOOM));
        public static final MapCodec<Compound> GHOST = simpleCodec(s -> new Compound(s, Kind.GHOST));
        private final Kind kind;

        public Compound(StructureSettings settings, Kind kind) {
            super(settings);
            this.kind = kind;
        }

        @Override
        protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
            ChunkGenerator generator = context.chunkGenerator();
            IntBinaryOperator ground = (x, z) -> generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState());
            // the start chunk lies in the middle of hall and stair together, so both stay within reach of it
            int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
            // the floating courts' halls and stairs lie to either side of the start chunk; the valley is centred on it
            if (kind != Kind.GHOST) z -= 48;
            int highest = 0, lowest = Integer.MAX_VALUE;
            for (int dx = -50; dx <= 50; dx += 25) {
                for (int dz = -50; dz <= 50; dz += 25) {
                    int here = ground.applyAsInt(x + dx, z + dz);
                    highest = Math.max(highest, here);
                    lowest = Math.min(lowest, here);
                }
            }
            int y;
            if (kind == Kind.GHOST) {
                // sunk into quiet, low land: its own cliffs make the ravine
                y = Mth.clamp(ground.applyAsInt(x, z) - 1, 64, 95);
                if (highest - y > 14 || y - lowest > 14) return Optional.empty();
            } else if (kind == Kind.THUNDER) {
                // above every peak it covers, and high above the foot of its stair
                y = Mth.clamp(Math.max(highest + 12, ground.applyAsInt(x, z + kind.stairZ + 14) + 24), 150, 230);
                if (y - highest < 6) return Optional.empty();
            } else {
                // among the mountains: above the land about its arena, though peaks may stand over it
                y = Mth.clamp(ground.applyAsInt(x, z) + 24, 100, 150);
                if (y - ground.applyAsInt(x, z) < 8 || highest - y > 24) return Optional.empty();
            }
            BlockPos heart = new BlockPos(x, y, z);
            if (flights(kind, heart, ground) < 0) return Optional.empty();
            return Optional.of(new GenerationStub(new BlockPos(x, ground.applyAsInt(x, z), z), builder -> {
                for (Part part : layout(kind, heart, ground)) {
                    builder.addPiece(new Piece(context.structureTemplateManager(), part.template(), part.corner()));
                }
            }));
        }

        @Override
        public StructureType<?> type() {
            return (switch (kind) {
                case THUNDER -> THUNDER_TYPE;
                case LOOM -> LOOM_TYPE;
                case GHOST -> GHOST_TYPE;
            }).get();
        }
    }

    public static class Piece extends TemplateStructurePiece {
        Piece(StructureTemplateManager templates, ResourceLocation template, BlockPos corner) {
            super(PIECE.get(), 0, templates, template, template.toString(), settings(), corner);
        }

        Piece(StructureTemplateManager templates, CompoundTag tag) {
            super(PIECE.get(), tag, templates, id -> settings());
        }

        @Override
        protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random,
                BoundingBox box) {}
    }

    // ---- the heart ----

    public static class HeartBlock extends Block implements EntityBlock {
        final Kind kind;

        public HeartBlock(Properties properties, Kind kind) {
            super(properties);
            this.kind = kind;
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (stack.is(RematchTokens.forKind(kind)) && level.getBlockEntity(pos) instanceof Heart heart
                    && heart.bossDead) {
                if (!level.isClientSide) {
                    heart.callBack();
                    stack.consume(1, player);
                    level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 2, 0.8f);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Heart(pos, state);
        }

        @Override
        @Nullable
        @SuppressWarnings("unchecked")
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (level.isClientSide || type != HEART.get()) return null;
            return (BlockEntityTicker<T>) (BlockEntityTicker<Heart>) (world, pos, s, heart) -> heart.tick((ServerLevel) world);
        }
    }

    /** Hearts that are loaded, for the protection of their floors. */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> LOADED = new HashMap<>();

    public static class Heart extends BlockEntity {
        private boolean bossSpawned, bossDead;
        private int posted;
        private final Set<UUID> inside = new HashSet<>();
        private long nextRumble;

        public Heart(BlockPos pos, BlockState state) {
            super(HEART.get(), pos, state);
        }

        public boolean bossSpawned() {
            return bossSpawned;
        }

        public boolean bossDead() {
            return bossDead;
        }

        private void listed() {
            if (level != null && !level.isClientSide) {
                LOADED.computeIfAbsent(level.dimension(), d -> new HashSet<>()).add(worldPosition.immutable());
            }
        }

        @Override
        public void onLoad() {
            super.onLoad();
            listed();
        }

        @Override
        public void setRemoved() {
            if (level != null && !level.isClientSide) {
                LOADED.getOrDefault(level.dimension(), new HashSet<>()).remove(worldPosition);
            }
            super.setRemoved();
        }

        public Kind kind() {
            return ((HeartBlock) getBlockState().getBlock()).kind;
        }

        /** The master may be fought again. */
        public void callBack() {
            bossSpawned = bossDead = false;
            setChanged();
        }

        private void tick(ServerLevel level) {
            if (level.getGameTime() % 10 == 0) {
                step(level, level.players().stream().filter(p -> p.isAlive() && !p.isSpectator()).toList());
            }
        }

        /** One look about the place: who has come, and what must be there to meet them. */
        public void step(ServerLevel level, List<? extends Player> players) {
            listed();
            Player near = null, within = null;
            Set<UUID> here = new HashSet<>();
            for (Player player : players) {
                int x = Mth.floor(player.getX()) - worldPosition.getX(), y = Mth.floor(player.getY()) - worldPosition.getY(),
                        z = Mth.floor(player.getZ()) - worldPosition.getZ();
                if (Math.abs(x) > 90 || z < -90 || z > 160 || y < -100 || y > 70) continue;
                near = player;
                // within the arena's walls: that is stepping inside
                if (kind().within(x, y, z)) within = player;
                if (Math.abs(x) <= 55 && Math.abs(z) <= 55 && y >= -4) {
                    here.add(player.getUUID());
                    if (!inside.contains(player.getUUID())) chime(player);
                }
            }
            inside.clear();
            inside.addAll(here);
            if (!here.isEmpty()) rumble(level, players);
            if (near == null || level.getDifficulty() == Difficulty.PEACEFUL) return;
            post(level, near);
            if (within != null) {
                seat(level, within);
                Wanderers.visit(within, kind());
            }
        }

        private void post(ServerLevel level, Player player) {
            int[][] posts = kind().posts;
            for (int i = 0; i < posts.length; i++) {
                BlockPos at = worldPosition.offset(posts[i][0], posts[i][1], posts[i][2]);
                // a post with no floor under it is a landing this stair was too short to have
                if ((posted & 1 << i) != 0 || !level.isLoaded(at) || level.getBlockState(at.below()).isAir()) continue;
                SectContent.SectFighter guard = kind().disciple().spawn(level, at, MobSpawnType.MOB_SUMMONED);
                if (guard == null) continue;
                guard.setPersistenceRequired();
                if (guard instanceof MortalSectNpc npc) npc.setGateRank(Cultivation.of(player).sectWins);
                guard.restrictTo(at, 10);
                guard.getPersistentData().putLong(GUARD, worldPosition.asLong());
                posted |= 1 << i;
                setChanged();
                if (i == 0) LoreSites.courtTablet(level, at, kind());
            }
        }

        private void seat(ServerLevel level, Player player) {
            Kind kind = kind();
            BlockPos seat = worldPosition.offset(kind.seat());
            if (bossSpawned || bossDead || !level.isLoaded(seat)) return;
            SectContent.SectFighter fighter = kind.master().spawn(level, seat, MobSpawnType.MOB_SUMMONED);
            if (!(fighter instanceof CourtMaster master)) return;
            fighter.setPersistenceRequired();
            if (fighter instanceof MortalSectNpc npc) npc.setGateRank(Cultivation.of(player).sectWins + 1);
            fighter.setCustomName(Component.translatable("entity.immortalpath.master_name_" + kind.sect));
            fighter.setCustomNameVisible(true);
            fighter.getPersistentData().putLong(GUARD, worldPosition.asLong());
            master.enthrone(worldPosition);
            bossSpawned = true;
            setChanged();
            player.displayClientMessage(Component.translatable(kind.voice() + ".immortalpath."
                    + (welcomed(player, worldPosition.asLong(), kind) ? "guest" : "intruder")), false);
        }

        /** The sect's bells answer whoever steps into the court. */
        private void chime(Player player) {
            if (player instanceof ServerPlayer server) {
                server.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, 0.35f,
                        kind() == Kind.THUNDER ? 1.6f : kind() == Kind.LOOM ? 1.1f : 0.5f);
                server.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 0.8f, 0.7f);
            }
        }

        /** Thunder rolling far off; or, at the Loom, falling water and now and then a flute or a wooden clack. */
        private void rumble(ServerLevel level, List<? extends Player> players) {
            long now = level.getGameTime();
            if (now < nextRumble) return;
            if (kind() == Kind.GHOST) {
                haunt(level, players, now);
                return;
            }
            boolean thunder = kind() == Kind.THUNDER;
            nextRumble = now + (thunder ? 140 + level.random.nextInt(160) : 30);
            boolean note = !thunder && level.random.nextInt(6) == 0;
            for (Player player : players) {
                if (!inside.contains(player.getUUID()) || !(player instanceof ServerPlayer server)) continue;
                if (thunder) {
                    server.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.AMBIENT, 0.2f,
                            0.5f + level.random.nextFloat() * 0.2f);
                } else {
                    // louder the nearer the falls
                    double away = Math.sqrt(player.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ() - 39));
                    server.playNotifySound(SoundEvents.WATER_AMBIENT, SoundSource.AMBIENT,
                            (float) Mth.clamp(1.4 - away / 60, 0.2, 1.2), 0.8f);
                    if (note) {
                        boolean flute = level.random.nextBoolean();
                        server.playNotifySound((flute ? SoundEvents.NOTE_BLOCK_FLUTE : SoundEvents.NOTE_BLOCK_BASEDRUM).value(),
                                SoundSource.AMBIENT, 0.25f, flute ? 0.7f + level.random.nextInt(4) * 0.12f : 1.8f);
                    }
                }
            }
        }

        /** The last string plucked in the valley, for its echo. */
        private float pluck;

        /** Wind in the canyon, something whispering, and now and then one string of a pipa, answered by the rock. */
        private void haunt(ServerLevel level, List<? extends Player> players, long now) {
            RandomSource random = level.random;
            nextRumble = now + 20;
            boolean echo = pluck > 0, string = !echo && random.nextInt(6) == 0;
            // a pentatonic handful, low
            float[] notes = {0.5f, 0.561f, 0.667f, 0.749f, 0.891f, 1};
            float pitch = echo ? pluck : notes[random.nextInt(notes.length)];
            pluck = string ? pitch : 0;
            for (Player player : players) {
                if (!inside.contains(player.getUUID()) || !(player instanceof ServerPlayer server)) continue;
                if (string || echo) {
                    server.playNotifySound(SoundEvents.NOTE_BLOCK_BANJO.value(), SoundSource.AMBIENT, echo ? 0.18f : 0.55f, pitch);
                }
                if (random.nextInt(5) == 0) {
                    server.playNotifySound(SoundEvents.ELYTRA_FLYING, SoundSource.AMBIENT, 0.08f, 0.5f + random.nextFloat() * 0.2f);
                }
                if (random.nextInt(9) == 0) {
                    server.playNotifySound(SoundEvents.SOUL_ESCAPE.value(), SoundSource.AMBIENT, 0.9f, 0.5f + random.nextFloat() * 0.4f);
                }
                if (random.nextInt(14) == 0) server.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.5f, 0.7f);
                // by the altar, something beats
                if (!bossDead && server.blockPosition().closerThan(worldPosition, 14)) {
                    server.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 0.5f, 0.8f);
                }
            }
        }

        private void bossGone(boolean dead) {
            if (dead) bossDead = true;
            else bossSpawned = false;
            setChanged();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.saveAdditional(tag, provider);
            tag.putBoolean("boss_spawned", bossSpawned);
            tag.putBoolean("boss_dead", bossDead);
            tag.putInt("posted", posted);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.loadAdditional(tag, provider);
            bossSpawned = tag.getBoolean("boss_spawned");
            bossDead = tag.getBoolean("boss_dead");
            posted = tag.getInt("posted");
        }
    }

    // ---- protection ----

    /** A court's arena and its standing stones, for as long as its master lives. */
    public static boolean protects(Level level, BlockPos pos) {
        Set<BlockPos> hearts = LOADED.get(level.dimension());
        if (hearts == null) return false;
        for (BlockPos heart : hearts) {
            int x = pos.getX() - heart.getX(), y = pos.getY() - heart.getY(), z = pos.getZ() - heart.getZ();
            if (Math.abs(x) > 24 || Math.abs(z) > 24 || y < 0 || y > SPIRE) continue;
            if (level.isLoaded(heart) && level.getBlockEntity(heart) instanceof Heart h && !h.bossDead
                    && h.kind().keeps(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Inside a protected court where no one is fighting this player: the player is a welcomed guest, or none of the
     * court has turned on anyone. No offensive array may be raised there.
     */
    static boolean atPeace(Level level, BlockPos pos, Player player) {
        if (!protects(level, pos)) return false;
        for (BlockPos heart : LOADED.getOrDefault(level.dimension(), Set.of())) {
            if (!(level.getBlockEntity(heart) instanceof Heart h) || heart.distSqr(pos) > 64 * 64) continue;
            if (welcomed(player, heart.asLong(), h.kind())) return true;
            return level.getEntitiesOfClass(Mob.class, new AABB(heart).inflate(40, SPIRE, 40),
                    m -> m.getPersistentData().getLong(GUARD) == heart.asLong() && m.getTarget() != null).isEmpty();
        }
        return false;
    }

    /** A device sits in the air above the protected floor. Check the full arena and its own master. */
    static boolean forbidsDevice(Level level, BlockPos pos, Player player) {
        for (BlockPos heart : LOADED.getOrDefault(level.dimension(), Set.of())) {
            if (!level.isLoaded(heart) || !(level.getBlockEntity(heart) instanceof Heart h) || h.bossDead) continue;
            int x = pos.getX() - heart.getX(), y = pos.getY() - heart.getY(), z = pos.getZ() - heart.getZ();
            if (!h.kind().within(x, y, z) && !h.kind().keeps(x, y, z)) continue;
            if (player == null || !h.bossSpawned || welcomed(player, heart.asLong(), h.kind())) return true;
            if (level.getEntitiesOfClass(Mob.class, new AABB(heart).inflate(40, SPIRE, 40),
                    mob -> mob instanceof CourtMaster && mob.getPersistentData().getLong(GUARD) == heart.asLong()
                            && mob.getTarget() != null).isEmpty()) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void explode(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> protects(event.getLevel(), pos));
    }

    /** A summoned beast that eats stone may not eat the arena. */
    @SubscribeEvent
    public static void gnawing(LivingDestroyBlockEvent event) {
        if (protects(event.getEntity().level(), event.getPos())) event.setCanceled(true);
    }

    /** One of the ten places along the inner edge of the ribs where the Ghost Devil's summons rise. */
    public static BlockPos summonPoint(BlockPos heart, int i) {
        double angle = Math.PI * 2 * Math.floorMod(i, 10) / 10 + Math.PI / 10;
        return heart.offset((int) Math.round(Math.cos(angle) * 17), 1, (int) Math.round(Math.sin(angle) * 17));
    }

    @SubscribeEvent
    public static void breaking(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level level && !event.getPlayer().isCreative() && protects(level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    // ---- guests and intruders ----

    private static String offence(long heart) {
        return "ip_offended_" + heart;
    }

    /** Carrying an invitation, and no blood spilled here since. */
    public static boolean welcomed(Player player, long heart, Kind kind) {
        return player.getInventory().hasAnyOf(Set.of(kind.invitation())) && !player.getPersistentData().getBoolean(offence(heart));
    }

    /** A blow against one of the court, even one that does no harm, ends the player's welcome. */
    static void offend(Entity member, Player player) {
        CompoundTag data = member.getPersistentData();
        if (data.contains(GUARD)) player.getPersistentData().putBoolean(offence(data.getLong(GUARD)), true);
    }

    @SubscribeEvent
    public static void target(LivingChangeTargetEvent event) {
        CompoundTag data = event.getEntity().getPersistentData();
        if (data.contains(GUARD) && event.getNewAboutToBeSetTarget() instanceof Player player
                && heartOf(event.getEntity()) instanceof Heart heart && welcomed(player, data.getLong(GUARD), heart.kind())) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("msg.immortalpath.invitation_seen"), true);
        }
    }

    @SubscribeEvent
    public static void struck(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof Player player) offend(event.getEntity(), player);
    }

    @Nullable
    private static Heart heartOf(Entity entity) {
        CompoundTag data = entity.getPersistentData();
        if (!data.contains(GUARD)) return null;
        BlockPos pos = BlockPos.of(data.getLong(GUARD));
        return entity.level().isLoaded(pos) && entity.level().getBlockEntity(pos) instanceof Heart heart ? heart : null;
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof CourtMaster && heartOf(event.getEntity()) instanceof Heart heart) heart.bossGone(true);
    }

    /** Put away without being slain (peaceful difficulty, a command): the master may take his place again. */
    @SubscribeEvent
    public static void left(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof CourtMaster
                && event.getEntity() instanceof LivingEntity master && !master.isDeadOrDying()
                && master.getRemovalReason() == Entity.RemovalReason.DISCARDED && heartOf(master) instanceof Heart heart) {
            heart.bossGone(false);
        }
    }

    /** Each court's invitations are carried by its disciples, one in ten. */
    @SubscribeEvent
    public static void drops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(event.getSource().getEntity() instanceof Player)) return;
        for (Kind kind : Kind.values()) {
            if (dead.getType() == kind.disciple() && dead.getRandom().nextFloat() < 0.1f) {
                event.getDrops().add(new ItemEntity(dead.level(), dead.getX(), dead.getY(), dead.getZ(),
                        new ItemStack(kind.invitation())));
            }
        }
    }
}

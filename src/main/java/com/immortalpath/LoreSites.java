package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/** Where the story is found: lore steles, the small ruins that hold them, and the fragments the great ones leave. */
public class LoreSites {
    public static final DeferredBlock<LoreSteleBlock> STELE = SectContent.BLOCKS.registerBlock("lore_stele",
            LoreSteleBlock::new, BlockBehaviour.Properties.of().strength(2f, 6f).sound(SoundType.STONE).noOcclusion()
                    .noLootTable().lightLevel(s -> 5));
    public static final DeferredBlock<PastLifeEcho.SteleBlock> PAST_LIFE = SectContent.BLOCKS.registerBlock(
            "past_life_stele", PastLifeEcho.SteleBlock::new, BlockBehaviour.Properties.of().strength(1f, 3f)
                    .sound(SoundType.STONE).noOcclusion().noLootTable().lightLevel(s -> 4));

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PastLifeEcho.SteleEntity>> PAST_LIFE_ENTITY =
            BLOCK_ENTITIES.register("past_life_stele",
                    () -> BlockEntityType.Builder.of(PastLifeEcho.SteleEntity::new, PAST_LIFE.get()).build(null));

    /** The pieces of the covenant the three masters and Suruhtra carry. */
    public static final Map<StoryArc.Entry, DeferredItem<FragmentItem>> REMNANTS = new EnumMap<>(StoryArc.Entry.class);

    static {
        for (StoryArc.Entry entry : new StoryArc.Entry[]{StoryArc.Entry.REMNANT_LOOM, StoryArc.Entry.REMNANT_THUNDER,
                StoryArc.Entry.REMNANT_GHOST, StoryArc.Entry.FINAL_COVENANT, StoryArc.Entry.CELESTIAL_MADNESS}) {
            REMNANTS.put(entry, SectContent.ITEMS.register(entry.name().toLowerCase(Locale.ROOT),
                    () -> new FragmentItem(entry)));
        }
    }

    /** The small places. Each holds a tablet. */
    public enum Kind {
        SWORD_SHRINE, LIGHTNING_CRATER, BONE_CAIRN, BATTLEFIELD, WANDERER_CAMP;

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, ImmortalPath.MODID);

    static {
        for (Kind kind : Kind.values()) FEATURES.register(kind.id(), () -> new Site(kind));
    }

    public static final ResourceKey<LootTable> BATTLEFIELD_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "chests/battlefield"));

    static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
        FEATURES.register(modBus);
    }

    // ---- showing a page ----

    public record Open(Component title, Component body) implements CustomPacketPayload {
        public static final Type<Open> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "lore_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC, Open::title,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Open::body,
                Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Open.TYPE, Open.CODEC, (payload, context) -> LoreClient.open(payload));
    }

    static void show(Player player, Component title, Component body) {
        if (player instanceof ServerPlayer server && server.connection != null
                && server.connection.hasChannel(Open.TYPE)) {
            PacketDistributor.sendToPlayer(server, new Open(title, body));
        }
    }

    // ---- tablets and fragments ----

    public static class LoreSteleBlock extends Block {
        /** Which {@link StoryArc.Entry} is cut into this stone. */
        public static final IntegerProperty ENTRY = IntegerProperty.create("entry", 0, 31);
        private static final VoxelShape SHAPE = Block.box(3, 0, 5, 13, 16, 11);

        public LoreSteleBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(ENTRY, StoryArc.Entry.COVENANT_BROKEN.ordinal()));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(ENTRY);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                   BlockHitResult hit) {
            StoryArc.Entry[] all = StoryArc.Entry.values();
            if (!level.isClientSide) StoryArc.read(player, all[Math.min(state.getValue(ENTRY), all.length - 1)]);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    public static class FragmentItem extends Item {
        private final StoryArc.Entry entry;

        FragmentItem(StoryArc.Entry entry) {
            super(new Item.Properties().stacksTo(1).fireResistant());
            this.entry = entry;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide) StoryArc.read(player, entry);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.immortalpath.fragment.hint"));
        }
    }

    static BlockState stele(StoryArc.Entry entry) {
        return STELE.get().defaultBlockState().setValue(LoreSteleBlock.ENTRY, entry.ordinal());
    }

    /** Stands a court's own tablet on firm floor beside the given spot, unless one is already there. */
    static void courtTablet(Level level, BlockPos near, SectCourt.Kind kind) {
        StoryArc.Entry entry = switch (kind) {
            case LOOM -> StoryArc.Entry.COURT_LOOM;
            case THUNDER -> StoryArc.Entry.COURT_THUNDER;
            case GHOST -> StoryArc.Entry.COURT_GHOST;
        };
        BlockPos free = null;
        for (BlockPos pos : BlockPos.withinManhattan(near, 3, 1, 3)) {
            if (level.getBlockState(pos).is(STELE.get())) return;
            if (free == null && !pos.equals(near) && level.getBlockState(pos).isAir()
                    && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                free = pos.immutable();
            }
        }
        if (free != null) level.setBlockAndUpdate(free, stele(entry));
    }

    // ---- the small places ----

    static class Site extends Feature<NoneFeatureConfiguration> {
        private final Kind kind;

        Site(Kind kind) {
            super(NoneFeatureConfiguration.CODEC);
            this.kind = kind;
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            WorldGenLevel level = context.level();
            BlockPos at = context.origin();
            IntBinaryOperator ground = (x, z) -> level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
            int y = ground.applyAsInt(at.getX(), at.getZ());
            BlockPos center = at.atY(y);
            // not in water, and not across a cliff
            if (!level.getFluidState(center).isEmpty()) return false;
            for (int[] corner : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) {
                if (Math.abs(ground.applyAsInt(at.getX() + corner[0], at.getZ() + corner[1]) - y) > 2) return false;
            }
            raise(level, kind, center, ground, context.random());
            return true;
        }
    }

    /**
     * Lays one place out over the land. {@code ground} gives the first open height of a column, so that the pieces
     * follow the slope.
     */
    static void raise(WorldGenLevel level, Kind kind, BlockPos center, IntBinaryOperator ground, RandomSource random) {
        Builder b = new Builder(level, center, ground, random);
        switch (kind) {
            case SWORD_SHRINE -> {
                b.floor(5, 0.7f, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE);
                // the giant blade, point down in the broken stone
                for (int y = 0; y < 9; y++) b.set(0, y, 0, y < 7 ? Blocks.IRON_BLOCK : Blocks.POLISHED_DEEPSLATE);
                for (int x = -2; x <= 2; x++) b.set(x, 7, 0, Blocks.POLISHED_DEEPSLATE);
                b.set(0, 9, 0, Blocks.GOLD_BLOCK);
                for (int y = 4; y < 7; y++) b.set(-2, y, 0, Blocks.WHITE_WOOL);
                for (int y = 5; y < 7; y++) b.set(2, y, 0, Blocks.WHITE_WOOL);
                b.set(1, 0, 0, Blocks.COBBLESTONE);
                b.set(-1, 0, 1, Blocks.COBBLESTONE);
                b.tablet(0, 3, StoryArc.Entry.LOOM);
            }
            case LIGHTNING_CRATER -> {
                b.floor(5, 0.9f, Blocks.BLACKSTONE, Blocks.COARSE_DIRT, Blocks.BASALT);
                for (int x = -5; x <= 5; x++) {
                    for (int z = -5; z <= 5; z++) {
                        int d = x * x + z * z;
                        if (d >= 17 && d <= 26 && random.nextInt(3) > 0) b.set(x, 0, z, Blocks.OBSIDIAN);
                    }
                }
                for (int[] shard : new int[][]{{2, 2}, {-3, 1}, {1, -3}, {-1, -2}}) {
                    b.set(shard[0], 0, shard[1], Blocks.WEATHERED_CUT_COPPER_SLAB);
                }
                b.set(0, -1, 0, Blocks.MAGMA_BLOCK);
                b.set(3, 1, -3, Blocks.LIGHTNING_ROD);
                b.set(3, 0, -3, Blocks.OXIDIZED_COPPER);
                b.tablet(0, 2, StoryArc.Entry.THUNDER);
            }
            case BONE_CAIRN -> {
                b.floor(4, 0.6f, Blocks.DEEPSLATE_TILES, Blocks.COBBLED_DEEPSLATE, Blocks.SOUL_SOIL);
                for (int x = -1; x <= 1; x++) b.set(x, 0, -2, Blocks.COBBLED_DEEPSLATE);
                b.set(0, 1, -2, Blocks.DEEPSLATE_BRICKS);
                b.set(0, 2, -2, Blocks.BONE_BLOCK);
                for (int x : new int[]{-3, 3}) {
                    b.set(x, 0, 0, Blocks.DEEPSLATE_BRICK_WALL);
                    b.set(x, 1, 0, Blocks.SOUL_LANTERN);
                }
                // withered trees
                for (int[] tree : new int[][]{{-4, -3}, {4, 2}, {3, -4}}) {
                    for (int y = 0; y < 4; y++) b.set(tree[0], y, tree[1], Blocks.STRIPPED_DARK_OAK_LOG);
                    b.set(tree[0] + 1, 3, tree[1], Blocks.DARK_OAK_FENCE);
                }
                b.tablet(0, 0, StoryArc.Entry.GHOST);
            }
            case BATTLEFIELD -> {
                b.floor(6, 0.35f, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.ROOTED_DIRT);
                for (int i = 0; i < 9; i++) {
                    int x = random.nextInt(11) - 5, z = random.nextInt(11) - 5;
                    if (Math.abs(x) < 2 && Math.abs(z) < 2) continue;
                    // a rusted spear still standing
                    b.set(x, 0, z, Blocks.IRON_BARS);
                    b.set(x, 1, z, Blocks.IRON_BARS);
                    b.set(x, 2, z, Blocks.LIGHTNING_ROD);
                }
                for (int x : new int[]{-4, 4}) {
                    for (int y = 0; y < 3; y++) b.set(x, y, -4, Blocks.COBBLESTONE_WALL);
                    b.set(x, 3, -4, Blocks.BROWN_WOOL);
                }
                b.chest(-1, 0);
                b.tablet(1, 0, random.nextBoolean() ? StoryArc.Entry.BATTLEFIELD : StoryArc.Entry.COVENANT_WARDEN);
            }
            case WANDERER_CAMP -> {
                b.floor(3, 0.4f, Blocks.COARSE_DIRT, Blocks.DIRT_PATH, Blocks.COARSE_DIRT);
                b.set(0, 0, 0, Blocks.CAMPFIRE);
                b.set(2, 0, 0, Blocks.SPRUCE_LOG);
                b.set(-2, 0, 1, Blocks.SPRUCE_LOG);
                b.set(0, 0, 2, Blocks.BARREL);
                b.tablet(0, -2, StoryArc.Entry.COVENANT_BROKEN);
            }
        }
    }

    private record Builder(WorldGenLevel level, BlockPos center, IntBinaryOperator ground, RandomSource random) {
        /** A position {@code up} blocks above the land in that column. */
        private BlockPos at(int x, int up, int z) {
            int px = center.getX() + x, pz = center.getZ() + z;
            return new BlockPos(px, ground.applyAsInt(px, pz) + up, pz);
        }

        /**
         * Low pieces follow the land; the tall ones are measured from the middle, so that they stay whole on a slope.
         */
        void set(int x, int up, int z, Block block) {
            BlockPos pos = up <= 0 ? at(x, up, z) : center.offset(x, up, z);
            level.setBlock(pos, block.defaultBlockState(), 2);
        }

        /** Scatters broken ground over a rough circle, replacing the top layer. */
        void floor(int radius, float cover, Block... blocks) {
            // read every height first: replacing the top block does not move it, clearing grass must not either
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + z * z > radius * radius) continue;
                    // clear grass and snow so the ruin is seen
                    for (int y = 0; y <= 2; y++) {
                        BlockPos over = at(x, y, z);
                        if (level.getBlockState(over).canBeReplaced()) level.setBlock(over, Blocks.AIR.defaultBlockState(), 2);
                    }
                    if (random.nextFloat() > cover) continue;
                    BlockPos under = at(x, -1, z);
                    if (level.getBlockEntity(under) == null) {
                        level.setBlock(under, blocks[random.nextInt(blocks.length)].defaultBlockState(), 2);
                    }
                }
            }
        }

        void tablet(int x, int z, StoryArc.Entry entry) {
            BlockPos pos = at(x, 0, z);
            level.setBlock(pos.below(), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 2);
            level.setBlock(pos, stele(entry), 2);
        }

        void chest(int x, int z) {
            BlockPos pos = at(x, 0, z);
            level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
            RandomizableContainer.setBlockEntityLootTable(level, random, pos, BATTLEFIELD_LOOT);
        }
    }
}

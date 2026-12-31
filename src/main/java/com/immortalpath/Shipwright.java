package com.immortalpath;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * How a crossing ship comes to be: bamboo grown hard beside running water and gathered qi, sails of talisman silk,
 * warded bronze, and the Void-Heart that only the vault under the Ascension Gate gives up. The cradle joins them.
 */
public class Shipwright {
    public static final DeferredItem<Item> BAMBOO_TIMBER = SectContent.ITEMS.registerSimpleItem("iron_bamboo_timber");
    public static final DeferredItem<Item> SAIL = SectContent.ITEMS.registerSimpleItem("talisman_silk_sail");
    public static final DeferredItem<Item> PLATE = SectContent.ITEMS.registerSimpleItem("warded_bronze_plate");
    /** What settles where the five elements meet in stillness. */
    public static final DeferredItem<Item> RESIDUE = SectContent.ITEMS.registerSimpleItem("rite_residue");
    /** The residue bound in spirit ash: what the pill furnace fires onto bronze. */
    public static final DeferredItem<Item> FLUX = SectContent.ITEMS.registerSimpleItem("warding_flux");
    public static final DeferredItem<Item> CORE = SectContent.ITEMS.register("void_heart_core", CoreItem::new);

    public static final DeferredBlock<Shoots> SHOOTS = SectContent.BLOCKS.registerBlock("iron_bamboo_shoots", Shoots::new,
            BlockBehaviour.Properties.of().noCollission().randomTicks().instabreak().sound(SoundType.BAMBOO));
    public static final DeferredBlock<CradleBlock> CRADLE = SectContent.BLOCKS.registerBlock("shipwright_cradle",
            CradleBlock::new, BlockBehaviour.Properties.of().strength(3).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 6));
    public static final DeferredBlock<VaultDoor> DOOR = SectContent.BLOCKS.registerBlock("vault_door", VaultDoor::new,
            BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.NETHERITE_BLOCK).noLootTable().lightLevel(s -> 5));
    public static final DeferredBlock<HeartBlock> HEART = SectContent.BLOCKS.registerBlock("void_heart_shrine", HeartBlock::new,
            BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.AMETHYST).noLootTable().noOcclusion()
                    .lightLevel(s -> 13));

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Cradle>> CRADLE_ENTITY = ENTITIES.register(
            "shipwright_cradle", () -> BlockEntityType.Builder.of(Cradle::new, CRADLE.get()).build(null));

    static {
        SectContent.ITEMS.registerSimpleBlockItem(SHOOTS);
        SectContent.ITEMS.registerSimpleBlockItem(CRADLE);
        SectContent.ITEMS.registerSimpleBlockItem(DOOR);
        SectContent.ITEMS.registerSimpleBlockItem(HEART);
    }

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
    }

    private static class CoreItem extends Item {
        CoreItem() {
            super(new Item.Properties().stacksTo(1).fireResistant());
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.immortalpath.void_heart_core.hint"));
        }
    }

    // ---- the grove ----

    /** Iron bamboo in the ground. It only hardens with an aqueduct in reach, and faster in a Spirit-Gathering Array. */
    public static class Shoots extends BushBlock {
        static final IntegerProperty AGE = IntegerProperty.create("age", 0, 3);
        private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 15, 13);

        public Shoots(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(AGE, 0));
        }

        @Override
        protected MapCodec<Shoots> codec() {
            return simpleCodec(Shoots::new);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
            return state.is(SpiritSoil.SOIL.get()) || super.mayPlaceOn(state, level, pos);
        }

        @Override
        protected boolean isRandomlyTicking(BlockState state) {
            return state.getValue(AGE) < 3;
        }

        static boolean watered(Level level, BlockPos pos) {
            for (BlockPos at : BlockPos.betweenClosed(pos.offset(-4, -1, -4), pos.offset(4, 2, 4))) {
                if (level.getBlockState(at).is(CourtyardBlocks.AQUEDUCT.get())) return true;
            }
            return false;
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(AGE) == 3 || !watered(level, pos)) return;
            int chance = SpiritSoil.field(level, pos.below()).gathering() ? 60 : 15;
            if (random.nextInt(100) < chance) level.setBlockAndUpdate(pos, state.cycle(AGE));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (state.getValue(AGE) < 3) {
                if (!level.isClientSide && !watered(level, pos)) Progression.tell(player, "bamboo_dry");
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (!level.isClientSide) {
                popResource(level, pos, new ItemStack(BAMBOO_TIMBER.get(), 2));
                level.setBlockAndUpdate(pos, state.setValue(AGE, 0));
                level.playSound(null, pos, SoundEvents.BAMBOO_BREAK, SoundSource.BLOCKS, 1, 0.7f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    /** Stillness where three or more elements meet leaves a pinch of residue. Called once a second. */
    static void settle(Player player, boolean meditating) {
        if (!meditating || player.tickCount % 400 >= 20
                || Cultivation.of(player).realm().ordinal() < RealmTier.FIVE_ENERGIES.ordinal()
                || Integer.bitCount(ElementalRite.near(player)) < ElementalRite.NEEDED) return;
        player.getInventory().placeItemBackInInventory(RESIDUE.toStack());
        Progression.tell(player, "residue_settles");
    }

    // ---- the cradle ----

    record Part(Supplier<? extends Item> item, int count) {}

    /** Everything a ship takes. The heart comes last in the list. */
    static final List<Part> PARTS = List.of(
            new Part(BAMBOO_TIMBER, 16), new Part(SAIL, 4), new Part(PLATE, 8),
            new Part(() -> Formations.FLAG.asItem(), 4), new Part(() -> QiSignal.WIRE.asItem(), 16),
            new Part(SectReputation.SPIRIT_STONE, 16), new Part(CORE, 1));
    static final int ASSEMBLY = 200;

    public static class CradleBlock extends BaseEntityBlock {
        private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 12, 16);

        public CradleBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<CradleBlock> codec() {
            return simpleCodec(CradleBlock::new);
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Cradle(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide ? null
                    : createTickerHelper(type, CRADLE_ENTITY.get(), (l, p, s, cradle) -> cradle.tick((ServerLevel) l));
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (!(level.getBlockEntity(pos) instanceof Cradle cradle) || PARTS.stream().noneMatch(p -> stack.is(p.item.get()))) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide) cradle.offer(player, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Cradle cradle) cradle.report(player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof Cradle cradle) cradle.spill();
            super.onRemove(state, level, pos, next, moving);
        }
    }

    public static class Cradle extends BlockEntity {
        private int[] held = new int[PARTS.size()];
        private int left;

        public Cradle(BlockPos pos, BlockState state) {
            super(CRADLE_ENTITY.get(), pos, state);
        }

        /** The four posts the hull is slung between: any logs, two blocks out on the diagonals. */
        boolean framed() {
            for (int x : new int[]{-2, 2}) {
                for (int z : new int[]{-2, 2}) {
                    if (!level.getBlockState(worldPosition.offset(x, 0, z)).is(BlockTags.LOGS)) return false;
                }
            }
            return true;
        }

        boolean full() {
            for (int i = 0; i < held.length; i++) if (held[i] < PARTS.get(i).count) return false;
            return true;
        }

        void offer(Player player, ItemStack stack) {
            if (left > 0) {
                Progression.tell(player, "cradle_busy");
                return;
            }
            for (int i = 0; i < held.length; i++) {
                Part part = PARTS.get(i);
                if (!stack.is(part.item.get())) continue;
                int takes = Math.min(stack.getCount(), part.count - held[i]);
                if (takes <= 0) break;
                held[i] += takes;
                stack.consume(takes, player);
                level.playSound(null, worldPosition, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8f, 0.8f);
                break;
            }
            setChanged();
            report(player);
        }

        /** Says what is still missing, or lights the array once nothing is. */
        void report(Player player) {
            if (left > 0) {
                Progression.tell(player, "cradle_busy");
                return;
            }
            if (full()) {
                if (!framed()) {
                    Progression.tell(player, "cradle_frame");
                    return;
                }
                left = ASSEMBLY;
                level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1, 0.6f);
                setChanged();
                return;
            }
            MutableComponent list = Component.empty();
            for (int i = 0; i < held.length; i++) {
                Part part = PARTS.get(i);
                if (held[i] >= part.count) continue;
                if (!list.getSiblings().isEmpty()) list.append(Component.literal("  "));
                list.append(part.item.get().getDescription()).append(Component.literal(" " + held[i] + "/" + part.count));
            }
            player.displayClientMessage(Component.translatable("msg.immortalpath.cradle_needs", list)
                    .withStyle(ChatFormatting.GRAY), false);
        }

        void tick(ServerLevel level) {
            if (left <= 0) return;
            double x = worldPosition.getX() + 0.5, y = worldPosition.getY(), z = worldPosition.getZ() + 0.5;
            if (left % 4 == 0) {
                double turn = left * 0.13, reach = 0.4 + left / 90.0;
                for (int i = 0; i < 4; i++) {
                    double a = turn + i * Math.PI / 2;
                    level.sendParticles(ParticleTypes.END_ROD, x + Math.cos(a) * reach, y + 1 + (ASSEMBLY - left) / 100.0,
                            z + Math.sin(a) * reach, 1, 0, 0, 0, 0);
                }
                level.sendParticles(ParticleTypes.ENCHANT, x, y + 2, z, 6, 0.8, 0.4, 0.8, 0.3);
            }
            if (left % 25 == 0) level.playSound(null, worldPosition, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.7f, 0.7f);
            if (--left > 0) return;
            held = new int[PARTS.size()];
            Containers.dropItemStack(level, x, y + 1.2, z, CrossingShip.ITEM.toStack());
            level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.4f, 1.3f);
            level.sendParticles(ParticleTypes.WAX_ON, x, y + 1.4, z, 40, 0.7, 0.5, 0.7, 0.4);
            setChanged();
        }

        void spill() {
            for (int i = 0; i < held.length; i++) {
                if (held[i] > 0) {
                    Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 0.5, worldPosition.getZ(),
                            new ItemStack(PARTS.get(i).item.get(), held[i]));
                }
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.saveAdditional(tag, provider);
            tag.putIntArray("held", held);
            tag.putInt("left", left);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.loadAdditional(tag, provider);
            int[] saved = tag.getIntArray("held");
            held = java.util.Arrays.copyOf(saved, PARTS.size());
            left = tag.getInt("left");
        }
    }

    // ---- the vault under the gate ----

    private static final int FLOOR = SkyIsle.SURFACE - 10, DOOR_Z = -24;
    /** Where the heart hangs. */
    static final BlockPos SHRINE = new BlockPos(0, FLOOR + 2, -35);

    static boolean sealed(BlockPos pos) {
        return Math.abs(pos.getX()) <= 11 && pos.getZ() >= -41 && pos.getZ() <= -5 && pos.getY() >= FLOOR && pos.getY() < FLOOR + 9;
    }

    /** Its part of the isle: a sunken stair beside the avenue, a passage, a sealed door and one room. Null elsewhere. */
    static BlockState vault(int x, int y, int z) {
        if (Math.abs(x) > 11 || z < -41 || z > -5 || y < FLOOR - 1 || y > SkyIsle.SURFACE + 1) return null;
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState brick = Ascension.BLACK_BRICK.get().defaultBlockState(), rune = Ascension.RUNE_STONE.get().defaultBlockState();
        if (z > DOOR_Z) {
            // the stair down, and the passage to the door
            if (x < 7 || x > 11) return null;
            int floor = Math.max(FLOOR, SkyIsle.SURFACE + z + 5);
            boolean open = z >= -14;
            int roof = open ? SkyIsle.SURFACE + 1 : floor + 4;
            if (x == 7 || x == 11) return y <= Math.min(SkyIsle.SURFACE, roof) ? y == floor + 2 && z % 4 == 0 ? rune : brick : null;
            if (y < floor) return brick;
            if (y == floor) {
                return floor > FLOOR ? Ascension.STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH) : brick;
            }
            if (y < roof || open) return air;
            return y == roof ? brick : null;
        }
        int side = Math.abs(x);
        if (z == DOOR_Z) {
            if (x >= 8 && x <= 10 && y > FLOOR && y <= FLOOR + 3) return DOOR.get().defaultBlockState();
            return y <= FLOOR + 9 ? brick : null;
        }
        if (y > FLOOR + 9) return null;
        if (side == 11 || z == -41 || y == FLOOR + 9 || y < FLOOR) return brick;
        if (y == FLOOR) return (side + Math.abs(z - SHRINE.getZ())) % 5 == 0 ? rune : brick;
        if (x == SHRINE.getX() && z == SHRINE.getZ()) {
            if (y == SHRINE.getY() - 1) return rune;
            if (y == SHRINE.getY()) return HEART.get().defaultBlockState();
        }
        // pillars between which nothing has moved for an age
        if (side == 7 && (z == -29 || z == -35 || z == -39)) return y == FLOOR + 4 ? rune : brick;
        return air;
    }

    /** The covenant's own terms, in the order they are met. Null when all are. */
    static String barred(Player player) {
        Cultivation c = Cultivation.of(player);
        if (c.masters == 0) return "vault_master";
        boolean fragment = c.story.knows(StoryArc.Entry.REMNANT_LOOM) || c.story.knows(StoryArc.Entry.REMNANT_THUNDER)
                || c.story.knows(StoryArc.Entry.REMNANT_GHOST);
        if (!fragment) return "vault_fragment";
        return c.social.suruhtra == 0 ? "vault_suruhtra" : null;
    }

    /** It opens for one at a time, and closes behind them. The way out is never barred. */
    public static class VaultDoor extends Block {
        public VaultDoor(Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) pass(player, pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        static boolean pass(Player player, BlockPos door) {
            boolean outside = player.getZ() > door.getZ() + 0.5;
            String problem = outside ? barred(player) : null;
            if (problem != null) {
                Progression.tell(player, problem);
                return false;
            }
            player.teleportTo(door.getX() + 0.5, door.getY() - (door.getY() - FLOOR - 1), door.getZ() + 0.5 + (outside ? -2 : 2));
            player.level().playSound(null, door, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1, 0.5f);
            return true;
        }
    }

    public static class HeartBlock extends Block {
        private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 15, 14);
        /** A lost heart comes back to the shrine after three days. */
        static final long RETURNS = 72000;

        public HeartBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) take(player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        /** The one way to a Void-Heart. One a crossing; a voyage or a new life frees the next. */
        static boolean take(Player player) {
            String problem = barred(player);
            AscensionPassage.State s = Cultivation.of(player).passage;
            long now = Math.max(1, player.level().getGameTime());
            if (problem == null && s.core > 0 && now - s.core < RETURNS) problem = "vault_empty";
            if (problem != null) {
                Progression.tell(player, problem);
                return false;
            }
            s.core = now;
            player.getInventory().placeItemBackInInventory(CORE.toStack());
            player.displayClientMessage(Component.translatable("msg.immortalpath.vault_heart")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC), false);
            player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.5f, 0.6f);
            Network.sync(player);
            return true;
        }
    }

    /** Isles generated before there was a vault get one, once, when someone comes near. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 100 != 0
                || player.level().dimension() != SkyIsle.LEVEL || player.distanceToSqr(SHRINE.getCenter()) > 64 * 64) return;
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(SHRINE) || level.getBlockState(SHRINE).is(HEART.get())) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -11; x <= 11; x++) {
            for (int z = -41; z <= -5; z++) {
                for (int y = FLOOR - 1; y <= SkyIsle.SURFACE + 1; y++) {
                    BlockState want = vault(x, y, z);
                    if (want != null && level.getBlockState(pos.set(x, y, z)) != want) level.setBlock(pos, want, Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}

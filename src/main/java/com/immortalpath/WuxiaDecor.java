package com.immortalpath;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import static com.immortalpath.CourtyardBlocks.*;

public final class WuxiaDecor {
    static final DeferredBlock<Arch> ARCH = SectContent.BLOCKS.registerBlock("moon_gate_block", Arch::new, stone());
    static final DeferredBlock<Facing> PILLAR = piece("cedar_pillar", box(2, 0, 2, 14, 16, 14));
    static final DeferredBlock<Facing> BRACKET = piece("dougong_bracket", box(0, 0, 0, 16, 16, 16));
    static final DeferredBlock<FenceBlock> FENCE = SectContent.BLOCKS.registerBlock("bamboo_fence", FenceBlock::new, wood());
    static final DeferredBlock<Facing> SCREEN = piece("folded_silk_screen", box(0, 0, 6, 16, 16, 10));
    static final DeferredBlock<Facing> ROCK = SectContent.BLOCKS.registerBlock("taihu_rock",
            p -> new Facing(p, box(2, 0, 1, 14, 16, 15)), stone());
    static final DeferredBlock<Facing> STEP = SectContent.BLOCKS.registerBlock("garden_stepping_stone",
            p -> new Facing(p, box(0, 0, 0, 16, 3, 16)), stone());
    static final DeferredBlock<Lotus> LOTUS = SectContent.BLOCKS.registerBlock("lotus_lantern", Lotus::new,
            wood().noCollission().lightLevel(s -> 12));
    static final DeferredBlock<Bell> BELL = SectContent.BLOCKS.registerBlock("bronze_wind_chime", Bell::new, wood().noCollission());
    static final DeferredBlock<Desk> DESK = SectContent.BLOCKS.registerBlock("calligraphy_desk", Desk::new, wood());
    static final DeferredBlock<Stand> STAND = SectContent.BLOCKS.registerBlock("instrument_stand", Stand::new, wood());
    static final DeferredBlock<Banner> BANNER = SectContent.BLOCKS.registerBlock("courtyard_banner", Banner::new, wood().noCollission());
    static final DeferredBlock<Plum> PLUM = SectContent.BLOCKS.registerBlock("pale_plum_tree", Plum::new, wood().randomTicks());
    static final DeferredItem<SparringPost.PostItem> DUMMY =
            SectContent.ITEMS.register("wooden_dummy", () -> new SparringPost.PostItem(true));
    static final DeferredBlock<Blossoms> BLOOM = SectContent.BLOCKS.registerBlock("pale_plum_blossoms", Blossoms::new,
            BlockBehaviour.Properties.of().strength(0.2f).noOcclusion().noCollission().sound(SoundType.CHERRY_LEAVES));
    static final DeferredBlock<Burner> BURNER = SectContent.BLOCKS.registerBlock("incense_burner", Burner::new,
            wood().lightLevel(s -> s.getValue(BlockStateProperties.POWERED) ? 7 : 0));

    private static BlockBehaviour.Properties stone() {
        return BlockBehaviour.Properties.of().strength(1.8f).sound(SoundType.STONE).noOcclusion();
    }

    private static DeferredBlock<Facing> piece(String name, VoxelShape shape) {
        return SectContent.BLOCKS.registerBlock(name, p -> new Facing(p, shape), wood());
    }

    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FloatLight>> LIGHT = TYPES.register(
            "lotus_lantern", () -> BlockEntityType.Builder.of(FloatLight::new, LOTUS.get()).build(null));

    static void register(IEventBus bus) {
        TYPES.register(bus);
        for (DeferredBlock<?> block : List.of(ARCH, PILLAR, BRACKET, FENCE, SCREEN, ROCK, STEP, BELL, DESK, STAND,
                BANNER, PLUM, BLOOM, BURNER)) SectContent.ITEMS.registerSimpleBlockItem(block);
        SectContent.ITEMS.register("lotus_lantern", () -> new PlaceOnWaterBlockItem(LOTUS.get(), new Item.Properties()));
    }

    static boolean serene(BlockState state) {
        return state.is(PLUM.get()) || state.is(BLOOM.get()) || state.is(FENCE.get()) || state.is(LOTUS.get()) || state.is(BELL.get());
    }

    static void windStep(ServerLevel level, BlockPos pos) {
        var bells = HomesteadData.near(level, pos, BELL.get(), 8);
        for (int i = 0; i < Math.min(3, bells.size()); i++) Bell.ring(level, bells.get(i));
    }

    /** Eight segments around a three-by-three opening, clockwise from the upper left. */
    static final class Arch extends Facing {
        static final IntegerProperty PART = IntegerProperty.create("part", 0, 7);
        private static final VoxelShape[][] SHAPES = new VoxelShape[4][8];

        static {
            int[] dx = {0, 1, 2, 2, 2, 1, 0, 0}, dy = {2, 2, 2, 1, 0, 0, 0, 1};
            for (Direction face : Direction.Plane.HORIZONTAL) {
                for (int i = 0; i < 8; i++) {
                    VoxelShape shape = Shapes.empty();
                    for (int x = 0; x < 16; x += 2) for (int y = 0; y < 16; y += 2) {
                        double r = Math.hypot(dx[i] * 16 + x - 23, dy[i] * 16 + y - 23);
                        if (r < 19 || r > 24) continue;
                        int u = face == Direction.NORTH || face == Direction.EAST ? 14 - x : x;
                        shape = Shapes.or(shape, face.getAxis() == Direction.Axis.Z
                                ? box(u, y, 4, u + 2, y + 2, 12) : box(4, y, u, 12, y + 2, u + 2));
                    }
                    SHAPES[face.get2DDataValue()][i] = shape;
                }
            }
        }

        Arch(Properties p) { super(p, Shapes.block()); }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PART);
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext ctx) {
            return SHAPES[s.getValue(FACE).get2DDataValue()][s.getValue(PART)];
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
            if (!l.isClientSide) l.setBlockAndUpdate(p, s.cycle(PART));
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
    }

    static final class Banner extends Facing {
        static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 3);

        Banner(Properties p) { super(p, box(1, 0, 7, 15, 16, 9)); }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(COLOR);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
            if (!l.isClientSide) l.setBlockAndUpdate(p, s.cycle(COLOR));
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
    }

    static final class FloatLight extends BlockEntity {
        FloatLight(BlockPos pos, BlockState state) { super(LIGHT.get(), pos, state); }
    }

    static final class Lotus extends Block implements EntityBlock {
        Lotus(Properties p) { super(p); }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FloatLight(pos, state); }

        @Override
        protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext ctx) {
            return box(2, 0, 2, 14, 7, 14);
        }

        @Override
        protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
            return l.getFluidState(p.below()).is(FluidTags.WATER);
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction side, BlockState next, LevelAccessor level,
                                          BlockPos pos, BlockPos other) {
            return side == Direction.DOWN && !canSurvive(s, level, pos) ? Blocks.AIR.defaultBlockState() : s;
        }
    }

    static final class Desk extends Facing {
        Desk(Properties p) { super(p, box(0, 0, 0, 16, 11, 16)); }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos,
                                                  Player player, InteractionHand hand, BlockHitResult hit) {
            if (!(stack.is(MortalFarming.SLIP.get()) || stack.is(Talismans.PAPER.get())
                    || stack.getItem() instanceof LoreSites.FragmentItem)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!level.isClientSide) {
                var data = player.getPersistentData();
                if (level.getGameTime() >= data.getLong("ip_desk_ready")) {
                    Cultivation.addTraining(player, HomesteadData.resting(player) ? 2 : 1);
                    data.putLong("ip_desk_ready", level.getGameTime() + 1200);
                    Network.sync(player);
                }
                int hint = level.random.nextInt(5);
                player.displayClientMessage(Component.translatable("tea.immortalpath.hint." + hint), false);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class Stand extends Facing {
        private static final IntegerProperty NOTE = IntegerProperty.create("note", 0, 3);
        private static final int[] NOTES = {0, 7, 4, 9};

        Stand(Properties p) { super(p, box(0, 0, 2, 16, 12, 14)); }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(NOTE);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos pos, Player player, BlockHitResult hit) {
            if (l instanceof ServerLevel server && !l.getBlockTicks().hasScheduledTick(pos, this)) tick(s, server, pos, l.random);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }

        @Override
        protected void tick(BlockState s, ServerLevel l, BlockPos pos, RandomSource random) {
            int note = s.getValue(NOTE);
            l.playSound(null, pos, SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.BLOCKS, 0.45f,
                    (float) Math.pow(2, (NOTES[note] - 3) / 12.0));
            l.setBlock(pos, s.cycle(NOTE), UPDATE_CLIENTS);
            if (note < 3) l.scheduleTick(pos, this, note == 2 ? 7 : 4);
        }
    }

    static final class Bell extends Marker {
        Bell(Properties p) {
            super(p, box(5, 0, 5, 11, 16, 11));
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.POWERED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(BlockStateProperties.POWERED);
        }

        @Override
        protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
            BlockState above = level.getBlockState(pos.above());
            return above.is(SLATE.get()) || above.is(JADE.get()) || above.is(BRACKET.get())
                    || above.isFaceSturdy(level, pos.above(), Direction.DOWN);
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction side, BlockState next, LevelAccessor level,
                                          BlockPos pos, BlockPos other) {
            return side == Direction.UP && !canSurvive(s, level, pos) ? Blocks.AIR.defaultBlockState() : s;
        }

        static void ring(ServerLevel server, BlockPos pos) {
            server.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS,
                    0.35f, 1.1f + server.random.nextFloat() * 0.4f);
        }

        @Override
        protected void onPlace(BlockState s, Level l, BlockPos pos, BlockState old, boolean moved) {
            if (!old.is(this) && l instanceof ServerLevel server) {
                l.scheduleTick(pos, this, 120 + l.random.nextInt(180));
                check(server, pos, s);
            }
        }

        @Override
        protected void neighborChanged(BlockState s, Level l, BlockPos pos, Block b, BlockPos from, boolean moved) {
            if (l instanceof ServerLevel server) check(server, pos, s);
        }

        private void check(ServerLevel level, BlockPos pos, BlockState s) {
            boolean high = QiSignal.input(level, pos, false) == 15 || level.hasNeighborSignal(pos);
            if (s.getValue(BlockStateProperties.POWERED) == high) return;
            level.setBlock(pos, s.setValue(BlockStateProperties.POWERED, high), UPDATE_CLIENTS);
            if (high) ring(level, pos);
        }

        @Override
        protected void tick(BlockState s, ServerLevel l, BlockPos pos, RandomSource random) {
            if (l.isThundering() || l.isRaining() || random.nextInt(5) == 0) ring(l, pos);
            l.scheduleTick(pos, this, 120 + random.nextInt(180));
        }
    }

    static final class Burner extends Facing {
        Burner(Properties p) {
            super(p, box(3, 0, 3, 13, 9, 13));
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.POWERED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(BlockStateProperties.POWERED);
        }

        @Override
        protected void onPlace(BlockState s, Level l, BlockPos pos, BlockState old, boolean moved) {
            if (!old.is(this)) neighborChanged(s, l, pos, this, pos, moved);
        }

        @Override
        protected void neighborChanged(BlockState s, Level l, BlockPos pos, Block b, BlockPos from, boolean moved) {
            if (l instanceof ServerLevel server) {
                boolean high = QiSignal.input(server, pos, false) == 15 || l.hasNeighborSignal(pos);
                if (s.getValue(BlockStateProperties.POWERED) != high) {
                    l.setBlock(pos, s.setValue(BlockStateProperties.POWERED, high), UPDATE_CLIENTS);
                }
            }
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (s.getValue(BlockStateProperties.POWERED)) l.addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,
                    p.getX() + 0.5, p.getY() + 0.65, p.getZ() + 0.5, 0, 0.02, 0);
        }
    }

    static final class Blossoms extends Block {
        Blossoms(Properties p) { super(p); }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (random.nextInt(7) == 0 && level.getBlockState(pos.below()).isAir()) WuxiaClient.petal(level, pos);
        }
    }

    static final class Plum extends Block implements BonemealableBlock {
        static final IntegerProperty AGE = BlockStateProperties.AGE_2;
        Plum(Properties p) { super(p); }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(AGE); }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return state.getValue(AGE) == 2 ? box(3, 0, 3, 13, 16, 13) : box(5, 0, 5, 11, 13, 11);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            var bed = level.getBlockState(pos.below());
            return bed.is(BlockTags.DIRT) || bed.is(SpiritSoil.SOIL.get());
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction side, BlockState next, LevelAccessor level,
                                          BlockPos pos, BlockPos other) {
            return side == Direction.DOWN && !canSurvive(s, level, pos) ? Blocks.AIR.defaultBlockState() : s;
        }

        @Override
        protected boolean isRandomlyTicking(BlockState state) { return state.getValue(AGE) < 2; }

        @Override
        public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) { return isRandomlyTicking(state); }

        @Override
        public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) { return true; }

        @Override
        protected void randomTick(BlockState s, ServerLevel server, BlockPos pos, RandomSource random) {
            if (server.getRawBrightness(pos.above(), 0) >= 9 && random.nextBoolean()) performBonemeal(server, random, pos, s);
        }

        @Override
        public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState s) {
            if (s.getValue(AGE) == 2) return;
            if (s.getValue(AGE) == 1) {
                if (!level.isLoaded(pos.above(4)) || !level.getBlockState(pos.above()).isAir()
                        || !level.getBlockState(pos.above(2)).isAir() || !level.getBlockState(pos.above(3)).isAir()) return;
                level.setBlockAndUpdate(pos.above(), Blocks.CHERRY_LOG.defaultBlockState());
                level.setBlockAndUpdate(pos.above(2), Blocks.CHERRY_LOG.defaultBlockState());
                for (BlockPos leaf : BlockPos.betweenClosed(pos.offset(-2, 2, -2), pos.offset(2, 4, 2))) {
                    int dy = leaf.getY() - pos.getY();
                    if (level.isLoaded(leaf) && leaf.distSqr(pos.above(3)) <= (dy == 4 ? 3 : 6)
                            && level.getBlockState(leaf).isAir()) level.setBlockAndUpdate(leaf, BLOOM.get().defaultBlockState());
                }
            }
            level.setBlockAndUpdate(pos, s.cycle(AGE));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos pos, Player player, BlockHitResult hit) {
            if (s.getValue(AGE) != 2) return InteractionResult.PASS;
            if (!l.isClientSide && !l.getBlockTicks().hasScheduledTick(pos, this)) {
                player.getInventory().placeItemBackInInventory(MortalFarming.PETAL.toStack());
                l.scheduleTick(pos, this, 1200);
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
    }
}

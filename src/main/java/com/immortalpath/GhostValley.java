package com.immortalpath;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The things that make the Ghost Valley what it is: heaped skulls, ghost lanterns, the shrouded hung from chains, faces
 * in the rock, talismans and runes written in blood. Their looks are written by gen_ghost_valley.py.
 */
public class GhostValley {
    public static final DeferredBlock<FacingBlock> SKULL_PILE = facing("skull_pile",
            BlockBehaviour.Properties.of().strength(1).sound(SoundType.BONE_BLOCK).noOcclusion(),
            Block.box(1, 0, 1, 15, 7, 15), true);
    public static final DeferredBlock<HangingBlock> JADE_LANTERN = hanging("jade_ghost_lantern",
            BlockBehaviour.Properties.of().strength(1).sound(SoundType.LANTERN).lightLevel(s -> 11).noOcclusion(),
            Block.box(3.5, 2.5, 3.5, 12.5, 16, 12.5));
    public static final DeferredBlock<HangingBlock> CRIMSON_LANTERN = hanging("crimson_ghost_lantern",
            BlockBehaviour.Properties.of().strength(1).sound(SoundType.LANTERN).lightLevel(s -> 10).noOcclusion(),
            Block.box(3.5, 2.5, 3.5, 12.5, 16, 12.5));
    public static final DeferredBlock<HangingBlock> CORPSE = hanging("shrouded_corpse",
            BlockBehaviour.Properties.of().strength(0.8f).sound(SoundType.WOOL).noOcclusion().noCollission(),
            Block.box(3, 0, 4, 13, 16, 12));
    public static final DeferredBlock<FacingBlock> WAILING_FACE = facing("wailing_face",
            BlockBehaviour.Properties.of().strength(3, 6).sound(SoundType.DEEPSLATE).lightLevel(s -> 3),
            Shapes.block(), true);
    public static final DeferredBlock<FacingBlock> TALISMAN = facing("blood_talisman",
            BlockBehaviour.Properties.of().strength(0.1f).sound(SoundType.CHERRY_WOOD).noOcclusion().noCollission(),
            Block.box(5, 0, 15, 11, 16, 16), false);
    public static final DeferredBlock<Block> RUNE = SectContent.BLOCKS.registerBlock("blood_rune", Block::new,
            BlockBehaviour.Properties.of().strength(4, 8).sound(SoundType.DEEPSLATE).lightLevel(s -> 7));

    private static DeferredBlock<FacingBlock> facing(String name, BlockBehaviour.Properties properties, VoxelShape north,
            boolean square) {
        DeferredBlock<FacingBlock> block = SectContent.BLOCKS.registerBlock(name,
                p -> new FacingBlock(p, north, square), properties);
        SectContent.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredBlock<HangingBlock> hanging(String name, BlockBehaviour.Properties properties, VoxelShape shape) {
        DeferredBlock<HangingBlock> block = SectContent.BLOCKS.registerBlock(name, p -> new HangingBlock(p, shape), properties);
        SectContent.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    /** Loads this class, so that its blocks are on the list before the registers close. */
    static void init() {
        SectContent.ITEMS.registerSimpleBlockItem(RUNE);
    }

    /** A thing with a front, turned to its placer. */
    public static class FacingBlock extends HorizontalDirectionalBlock {
        private final VoxelShape north;
        private final boolean square;

        public FacingBlock(Properties properties, VoxelShape north, boolean square) {
            super(properties);
            this.north = north;
            this.square = square;
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
            return simpleCodec(p -> new FacingBlock(p, north, square));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            if (square) return north;
            // a slip on a wall lies against the side it turns its back to
            return switch (state.getValue(FACING)) {
                case SOUTH -> Block.box(5, 0, 0, 11, 16, 1);
                case EAST -> Block.box(0, 0, 5, 1, 16, 11);
                case WEST -> Block.box(15, 0, 5, 16, 16, 11);
                default -> north;
            };
        }
    }

    /** Something that hangs: no rules of its own, only a shape. */
    public static class HangingBlock extends Block {
        private final VoxelShape shape;

        public HangingBlock(Properties properties, VoxelShape shape) {
            super(properties);
            this.shape = shape;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }
    }
}

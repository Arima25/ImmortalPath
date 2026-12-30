package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CourtyardBlocks {
    static final DirectionProperty FACE = BlockStateProperties.HORIZONTAL_FACING;
    static final DeferredBlock<Marker> PLAQUE = SectContent.BLOCKS.registerBlock("manor_plaque", Marker::new, wood());
    static final DeferredBlock<Facing> AQUEDUCT = SectContent.BLOCKS.registerBlock("bamboo_aqueduct",
            p -> new Facing(p, box(3, 0, 0, 13, 8, 16)), wood());
    static final DeferredBlock<Facing> SLATE = eave("slate_grey_eaves");
    static final DeferredBlock<Facing> JADE = eave("jade_glazed_eaves");
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HomesteadData>> MARKER = TYPES.register(
            "courtyard_marker", () -> BlockEntityType.Builder.of(HomesteadData::new, PLAQUE.get(), WuxiaDecor.BELL.get()).build(null));

    static void register(IEventBus bus) {
        TYPES.register(bus);
        SectContent.ITEMS.registerSimpleBlockItem(PLAQUE);
        SectContent.ITEMS.registerSimpleBlockItem(AQUEDUCT);
        SectContent.ITEMS.registerSimpleBlockItem(SLATE);
        SectContent.ITEMS.registerSimpleBlockItem(JADE);
    }

    static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().strength(1.5f).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK);
    }

    static DeferredBlock<Facing> eave(String id) {
        return SectContent.BLOCKS.registerBlock(id, p -> new Facing(p, box(0, 0, 0, 16, 15, 16)),
                BlockBehaviour.Properties.of().strength(2).sound(SoundType.TUFF_BRICKS).noOcclusion());
    }

    static VoxelShape box(double x, double y, double z, double X, double Y, double Z) {
        return Block.box(x, y, z, X, Y, Z);
    }

    static class Facing extends Block {
        private final VoxelShape alongX, alongZ;

        Facing(Properties properties, VoxelShape shape) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(FACE, Direction.NORTH));
            alongZ = shape;
            var b = shape.bounds();
            alongX = net.minecraft.world.phys.shapes.Shapes.box(b.minZ, b.minY, 1-b.maxX, b.maxZ, b.maxY, 1-b.minX);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACE);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACE, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(FACE).getAxis() == Direction.Axis.Z ? alongZ : alongX;
        }
    }

    static class Marker extends Facing implements EntityBlock {
        Marker(Properties properties) {
            this(properties, box(1, 0, 5, 15, 16, 11));
        }

        Marker(Properties properties, VoxelShape shape) {
            super(properties, shape);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new HomesteadData(pos, state);
        }
    }
}

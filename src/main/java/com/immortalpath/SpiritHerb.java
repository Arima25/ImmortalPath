package com.immortalpath;

import com.immortalpath.ElementalRite.Element;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemHandlerHelper;

public final class SpiritHerb extends FlowerBlock {
    static final IntegerProperty AGE = IntegerProperty.create("age", 0, 3);
    final Element element;

    SpiritHerb(String name, Holder<MobEffect> effect, Properties properties) {
        super(effect, 4, properties);
        // Existing flowers and wild patch states have no age property. Only planting starts young.
        registerDefaultState(defaultBlockState().setValue(AGE, 3));
        element = switch (name) {
            case "iron_root" -> Element.METAL;
            case "moon_lotus", "dew_grass" -> Element.WATER;
            case "ember_ginseng" -> Element.FIRE;
            case "venom_lily" -> Element.EARTH;
            default -> Element.WOOD;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AGE, 0);
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(SpiritSoil.SOIL.get()) || super.mayPlaceOn(state, level, pos);
    }

    static boolean isPure(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BlockItem item
                && item.getBlock() instanceof SpiritHerb && PillFurnace.pure(stack);
    }

    static boolean mature(BlockState state) {
        return state.getBlock() instanceof SpiritHerb && state.getValue(AGE) == 3;
    }

    int source(BlockState state) {
        return mature(state) ? 4 + element.ordinal() : 0;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !mature(state);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (mature(state) || level.getRawBrightness(pos, 0) < 8) return;
        SpiritSoil.Field field = SpiritSoil.field(level, pos.below());
        int growth = 12 + 3 * field.purity() + (field.has(element) ? 18 + 3 * field.pressure() : 0);
        if (random.nextInt(100) < growth) level.setBlockAndUpdate(pos, state.cycle(AGE));
    }

    private ItemStack pick(ServerLevel level, BlockPos pos) {
        BlockPos bed = pos.below();
        SpiritSoil.Field field = SpiritSoil.field(level, bed);
        ItemStack crop = new ItemStack(this);
        if (level.random.nextInt(100) < field.chance(element)) PillFurnace.purify(crop);
        SpiritSoil.exhaust(level, bed, element);
        return crop;
    }

    /** What the Dragon Vein under a herb sometimes puts into it. */
    private static void mutate(ServerLevel level, BlockPos pos) {
        ItemStack extra = DragonVeinZone.mutation(level, pos.getX(), pos.getZ(), level.random.nextFloat());
        if (!extra.isEmpty()) popResource(level, pos, extra);
    }

    // A ripe plant provides one cutting to replant as well as the harvested herb.
    private ItemStack replant(ServerLevel level, BlockPos pos, BlockState state) {
        ItemStack crop = pick(level, pos);
        mutate(level, pos);
        level.setBlockAndUpdate(pos, state.setValue(AGE, 0));
        return crop;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!mature(state)) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) player.getInventory().placeItemBackInInventory(replant(server, pos, state));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, BlockEntity entity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, entity, tool);
        if (level instanceof ServerLevel server && mature(state)) {
            popResource(level, pos, pick(server, pos));
            mutate(server, pos);
        }
    }

    static void glean(ServerLevel level, BlockPos node) {
        for (BlockPos pos : BlockPos.betweenClosed(node.offset(-3, -3, -3), node.offset(3, 3, 3))) {
            if (pos.distSqr(node) > 9 || !level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (!mature(state) || SectCourt.forbidsDevice(level, pos, null)) continue;
            ItemStack crop = ((SpiritHerb) state.getBlock()).replant(level, pos, state);
            for (Direction side : Direction.values()) {
                BlockPos at = node.relative(side);
                if (!level.isLoaded(at)) continue;
                var storage = level.getCapability(Capabilities.ItemHandler.BLOCK, at, side.getOpposite());
                if (storage != null) crop = ItemHandlerHelper.insertItemStacked(storage, crop, false);
                if (crop.isEmpty()) break;
            }
            if (!crop.isEmpty()) Containers.dropItemStack(level, node.getX() + 0.5, node.getY() + 1, node.getZ() + 0.5, crop);
        }
    }
}

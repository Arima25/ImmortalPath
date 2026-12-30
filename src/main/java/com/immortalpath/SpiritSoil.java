package com.immortalpath;

import com.immortalpath.ElementalRite.Element;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.neoforged.neoforge.registries.DeferredBlock;

/** A bed remembers its last crop even when dug up above the roots. */
public final class SpiritSoil extends Block {
    static final IntegerProperty PURITY = IntegerProperty.create("purity", 0, 7);
    static final IntegerProperty LAST = IntegerProperty.create("last", 0, 5);
    static final DeferredBlock<SpiritSoil> SOIL = SectContent.BLOCKS.registerBlock("spirit_soil", SpiritSoil::new,
            BlockBehaviour.Properties.of().strength(0.6f).sound(SoundType.ROOTED_DIRT).randomTicks());

    static void register() {
        SectContent.ITEMS.registerSimpleBlockItem(SOIL);
    }

    SpiritSoil(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PURITY, 7));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PURITY, LAST);
    }

    record Field(int elements, int pressure, int purity, boolean gathering) {
        boolean has(Element element) {
            return (elements & ElementalRite.bit(element)) != 0;
        }

        boolean balanced(Element crop) {
            // The element which generates the crop, or the one that restrains it.
            return gathering || switch (crop) {
                case METAL -> has(Element.EARTH) || has(Element.FIRE);
                case WOOD -> has(Element.WATER) || has(Element.METAL);
                case WATER -> has(Element.METAL) || has(Element.EARTH);
                case FIRE -> has(Element.WOOD) || has(Element.WATER);
                case EARTH -> has(Element.FIRE) || has(Element.WOOD);
            };
        }

        int chance(Element crop) {
            return purity * (has(crop) ? 3 + pressure / 2 : 1);
        }
    }

    /** Only on random ticks and harvest. Inspect the bed and plant layers, never load a neighbour. */
    static Field field(ServerLevel level, BlockPos bed) {
        int elements = 0, pressure = 0;
        boolean gathering = false;
        for (BlockPos at : BlockPos.betweenClosed(bed.offset(-2, 0, -2), bed.offset(2, 2, 2))) {
            if (!level.isLoaded(at)) continue;
            BlockState state = level.getBlockState(at);
            elements |= ElementalRite.elements(state);
            if (state.is(Blocks.PACKED_MUD) || state.is(Blocks.TERRACOTTA) || state.is(Blocks.CLAY)) {
                elements |= ElementalRite.bit(Element.EARTH);
            }
            if (state.is(Formations.FLAG.get())) {
                int power = state.getValue(QiSignal.POWER);
                Formations.Core core = Formations.coreOf(level, at);
                if (core != null && core.type == Formations.Type.GATHERING && core.pressure > 0) {
                    gathering = true;
                    power = Math.max(power, core.pressure);
                }
                pressure = Math.max(pressure, power);
            }
        }
        return new Field(elements, pressure, level.getBlockState(bed).getOptionalValue(PURITY).orElse(3), gathering);
    }

    // A brief pulse can end between random ticks. Queue one recovery tick per nearby depleted bed.
    static void pulse(ServerLevel level, java.util.List<BlockPos> flags) {
        for (BlockPos flag : flags) {
            for (BlockPos bed : BlockPos.betweenClosed(flag.offset(-2, -2, -2), flag.offset(2, 0, 2))) {
                if (!level.isLoaded(bed)) continue;
                BlockState state = level.getBlockState(bed);
                if (state.is(SOIL.get()) && state.getValue(PURITY) < 7) level.scheduleTick(bed, SOIL.get(), 100);
            }
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(PURITY) < 7) level.setBlockAndUpdate(pos, state.setValue(PURITY, state.getValue(PURITY) + 1));
    }

    static void exhaust(ServerLevel level, BlockPos bed, Element crop) {
        BlockState state = level.getBlockState(bed);
        if (!state.is(SOIL.get())) return;
        int id = crop.ordinal() + 1;
        int change = state.getValue(LAST) == id ? -2 : 1;
        level.setBlockAndUpdate(bed, state.setValue(LAST, id)
                .setValue(PURITY, Math.clamp(state.getValue(PURITY) + change, 0, 7)));
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(PURITY) < 7 && state.getValue(LAST) != 0;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (isRandomlyTicking(state) && field(level, pos).balanced(Element.values()[state.getValue(LAST) - 1])) {
            tick(state, level, pos, random);
        }
    }
}

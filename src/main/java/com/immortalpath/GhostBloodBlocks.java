package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.*;

public final class GhostBloodBlocks {
    static final DeferredBlock<Block> LOG = block("wither_wood_log", SoundType.WOOD, 0),
            BARK = block("veined_flesh_bark", SoundType.NETHER_WART, 0),
            TURF = block("flesh_turf", SoundType.MUD, 0),
            STONE = block("coagulated_blood_stone", SoundType.BASALT, 0),
            SLUDGE = block("marrow_sludge", SoundType.MUD, 0),
            TENDRIL = block("living_sinew_tentacle", SoundType.SLIME_BLOCK, 3),
            RIB = block("rib_calcified_bone", SoundType.BONE_BLOCK, 0),
            SPINE = block("spine_column_block", SoundType.BONE_BLOCK, 0),
            MOSS = block("bleeding_weeping_moss", SoundType.WEEPING_VINES, 0),
            VINE = block("flesh_leaf_vines", SoundType.WEEPING_VINES, 0),
            LANTERN = block("skin_lantern", SoundType.LANTERN, 13),
            TEETH = block("tooth_gravel", SoundType.GRAVEL, 0),
            CRYSTAL = block("weeping_marrow_crystal", SoundType.AMETHYST, 11),
            FLAG = block("prayer_flag_tattered", SoundType.WOOL, 0),
            SNARE = block("snare_tendon_trap", SoundType.MUD, 0),
            MAW = block("maw_fungus", SoundType.FUNGUS, 0),
            COLLAPSE = block("collapsing_bone_floor", SoundType.BONE_BLOCK, 0),
            WIRE = block("blood_bell_wire", SoundType.WOOL, 0),
            PLATE = block("cursed_offering_plate", SoundType.METAL, 9),
            CAGE = block("sinew_cage", SoundType.SLIME_BLOCK, 3),
            SHALE = block("mourning_shale", SoundType.DEEPSLATE, 0),
            ASH = block("incense_ash", SoundType.SOUL_SOIL, 0),
            TILE = block("widow_roof_tile", SoundType.TUFF, 0),
            POST = block("funeral_cedar", SoundType.WOOD, 0),
            CLOTH = block("sutra_streamer", SoundType.WOOL, 3),
            TABLET = block("nameless_tablet", SoundType.STONE, 0),
            MOURNER = block("faceless_mourner", SoundType.CALCITE, 3),
            WICK = block("wandering_wick", SoundType.CANDLE, 11),
            TIP = block("hooked_rib", SoundType.BONE_BLOCK, 0);
    static final DeferredBlock<Eye> EYE = SectContent.BLOCKS.registerBlock("occular_vein_node", Eye::new,
            BlockBehaviour.Properties.of().strength(.65f).sound(SoundType.SLIME_BLOCK).lightLevel(s -> 8).noOcclusion());
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Node>> NODE = TYPES.register("occular_vein_node",
            () -> BlockEntityType.Builder.of(Node::new,EYE.get()).build(null));

    private static final DeferredRegister<FluidType> LIQUIDS = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, ImmortalPath.MODID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, ImmortalPath.MODID);
    static final DeferredHolder<FluidType, FluidType> TYPE = LIQUIDS.register("spirit_blood_fluid",
            () -> new FluidType(FluidType.Properties.create().viscosity(3500).density(1400).lightLevel(5)) {});
    static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SOURCE = FLUIDS.register("spirit_blood_fluid",
            () -> new BaseFlowingFluid.Source(bloodProperties()));
    static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOW = FLUIDS.register("flowing_spirit_blood",
            () -> new BaseFlowingFluid.Flowing(bloodProperties()));
    static final DeferredBlock<LiquidBlock> BLOOD = SectContent.BLOCKS.register("spirit_blood_fluid",
            () -> new LiquidBlock(SOURCE.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).lightLevel(s -> 5)));

    private static BaseFlowingFluid.Properties bloodProperties() {
        return new BaseFlowingFluid.Properties(TYPE,SOURCE,FLOW).block(BLOOD).tickRate(24).levelDecreasePerBlock(2);
    }

    static void register(IEventBus bus) {
        SectContent.ITEMS.registerSimpleBlockItem(EYE);
        TYPES.register(bus);
        LIQUIDS.register(bus);
        FLUIDS.register(bus);
    }

    static class Eye extends Block implements EntityBlock {
        Eye(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Node(pos,state); }
    }

    static class Node extends BlockEntity {
        Node(BlockPos pos, BlockState state) { super(NODE.get(),pos,state); }
    }

    private static DeferredBlock<Block> block(String id, SoundType sound, int glow) {
        var props = BlockBehaviour.Properties.of().sound(sound).strength(1.4f).lightLevel(s -> glow);
        VoxelShape shape = switch (id) {
            case "sutra_streamer" -> Block.box(2,0,7,14,16,9);
            case "nameless_tablet" -> Block.box(1,0,4,15,16,12);
            case "faceless_mourner" -> Block.box(1,0,1,15,24,15);
            case "wandering_wick" -> Block.box(4,0,4,12,11,12);
            case "hooked_rib" -> Block.box(3,0,3,13,14,13);
            case "skin_lantern" -> Block.box(3,1,3,13,16,13);
            case "living_sinew_tentacle", "sinew_cage" -> Block.box(2,0,2,14,16,14);
            case "weeping_marrow_crystal" -> Block.box(2,0,2,14,15,14);
            case "cursed_offering_plate" -> Block.box(1,0,1,15,9,15);
            case "blood_bell_wire" -> Block.box(0,3,7,16,5,9);
            case "prayer_flag_tattered", "flesh_leaf_vines", "bleeding_weeping_moss" -> Block.box(2,0,2,14,16,14);
            default -> null;
        };
        if (shape != null) props.noOcclusion();
        switch (id) {
            case "sutra_streamer", "blood_bell_wire", "prayer_flag_tattered", "flesh_leaf_vines", "bleeding_weeping_moss" ->
                    props.noCollission().instabreak();
            case "marrow_sludge" -> props.speedFactor(.38f);
            case "snare_tendon_trap", "sinew_cage" -> props.strength(.3f);
        }
        DeferredBlock<Block> entry = SectContent.BLOCKS.registerBlock(id, p -> new Block(p) {
            @Override protected VoxelShape getShape(BlockState state, BlockGetter l, BlockPos pos, CollisionContext c) {
                return shape == null ? super.getShape(state,l,pos,c) : shape;
            }
            @Override public void stepOn(Level l, BlockPos pos, BlockState state, Entity e) {
                if (e instanceof ServerPlayer p) GhostBloodTraps.step(p,pos,state);
            }
            @Override protected void entityInside(BlockState state, Level l, BlockPos pos, Entity e) {
                if (state.is(WIRE.get()) && e instanceof ServerPlayer p) GhostBloodTraps.step(p,pos,state);
            }
            @Override protected InteractionResult useWithoutItem(BlockState state, Level l, BlockPos pos, Player p, BlockHitResult hit) {
                if (!state.is(PLATE.get())) return InteractionResult.PASS;
                if (p instanceof ServerPlayer sp) {
                    GhostBloodTraps.offer(sp,pos);
                }
                return InteractionResult.sidedSuccess(l.isClientSide);
            }
            @Override protected void tick(BlockState s, ServerLevel l, BlockPos pos, RandomSource r) {
                if (s.is(CAGE.get())) l.removeBlock(pos,false);
            }
            @Override public void playerDestroy(Level l, Player p, BlockPos pos, BlockState state, BlockEntity be, ItemStack tool) {
                super.playerDestroy(l,p,pos,state,be,tool);
                if (p instanceof ServerPlayer sp && l.dimension()==GhostBloodDimension.LEVEL && state.is(LOG.get()) && l.random.nextInt(5)==0)
                    GhostBloodEntities.pack(sp,pos,GhostBloodEntities.Kind.CENTIPEDE,3);
            }
            @Override public void animateTick(BlockState s, Level l, BlockPos pos, RandomSource r) {
                if (s.is(WICK.get()) && r.nextInt(3)==0)
                    l.addParticle(ParticleTypes.SOUL_FIRE_FLAME,pos.getX()+.5,pos.getY()+.55,pos.getZ()+.5,0,.014,0);
                if (s.is(MOURNER.get()) && r.nextInt(8)==0)
                    l.addParticle(ParticleTypes.ASH,pos.getX()+.5,pos.getY()+1.15,pos.getZ()+.88,0,0,0);
                if ((s.is(MOSS.get()) || s.is(VINE.get()) || s.is(BARK.get())) && r.nextInt(5)==0 && l.isEmptyBlock(pos.below()))
                    l.addParticle(ParticleTypes.FALLING_LAVA,pos.getX()+r.nextDouble(),pos.getY()-.05,pos.getZ()+r.nextDouble(),0,0,0);
            }
        },props);
        if (!id.equals("sinew_cage")) SectContent.ITEMS.registerSimpleBlockItem(entry);
        return entry;
    }
}

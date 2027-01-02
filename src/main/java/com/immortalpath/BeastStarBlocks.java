package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.registries.*;

final class BeastStarBlocks {
    static final DeferredBlock<Block> LOG = make("primordial_bark_log",SoundType.WOOD,6,0),
            HEART = make("ironwood_heart",SoundType.CHERRY_WOOD,9,0),
            BEAM = make("ironwood_beam",SoundType.WOOD,8,0),
            MOSS = make("star_moss_carpet",SoundType.MOSS_CARPET,.2f,2),
            VINE = make("hanging_amber_vine",SoundType.VINE,.3f,5),
            CAP = make("giant_bracket_fungus",SoundType.FUNGUS,.8f,4),
            LEAF = make("biolum_canopy_leaves",SoundType.GRASS,.35f,4),
            ORE = make("star_iron_ore",SoundType.METAL,6,2),
            GEM = make("amber_star_crystal",SoundType.AMETHYST,4,13),
            TOTEM = make("weathered_beast_totem",SoundType.COPPER,7,7),
            BRONZE = make("petrified_bronze",SoundType.COPPER,5,0),
            ROOT = make("obsidian_buttress",SoundType.BASALT,5,0),
            LILY = make("marrow_lily",SoundType.BIG_DRIPLEAF,.4f,1);
    static final DeferredItem<Item> SAP = SectContent.ITEMS.registerSimpleItem("blood_resin_sap"),
            SHAFT = SectContent.ITEMS.registerSimpleItem("ironwood_shaft");

    private static DeferredBlock<Block> make(String id, SoundType sound, float hardness, int glow) {
        var props = BlockBehaviour.Properties.of().strength(hardness,hardness*2).sound(sound).lightLevel(s -> glow);
        boolean vine=id.equals("hanging_amber_vine"), thin=vine || id.equals("star_moss_carpet") || id.equals("marrow_lily");
        if (thin || id.equals("biolum_canopy_leaves")) props.noOcclusion();
        if (vine) props.noCollission();
        if (id.equals("star_iron_ore")) props.requiresCorrectToolForDrops();
        var result = SectContent.BLOCKS.<Block>registerBlock(id,p -> {
            if (id.equals("weathered_beast_totem")) return new Block(p) {
                @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
                    if (!BeastStarQualification.here(player) || BeastStarDimension.ring(pos.getX(),pos.getZ())>2
                            || pos.getY()!=124 || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
                    if (player instanceof ServerPlayer sp) BeastStarEntities.challenge(sp,pos);
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
            };
            if (thin) return new Block(p) {
                @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
                    if (!vine || !player.getMainHandItem().isEmpty() || !player.onClimbable()) return InteractionResult.PASS;
                    if (player instanceof ServerPlayer sp) {
                        var way=sp.getLookAngle().multiply(1,0,1).normalize();
                        sp.setDeltaMovement(way.scale(1.38).add(0,.66,0));
                        sp.hurtMarked=true;
                        sp.fallDistance=0;
                    }
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
                @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos at, CollisionContext c) {
                    return vine ? box(4,0,4,12,16,12) : box(0,0,0,16,1,16);
                }
            };
            if (id.equals("giant_bracket_fungus")) return new SlimeBlock(p);
            return new Block(p);
        },props);
        SectContent.ITEMS.registerSimpleBlockItem(result);
        return result;
    }

    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, ImmortalPath.MODID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, ImmortalPath.MODID);
    static final DeferredHolder<FluidType,FluidType> TYPE = TYPES.register("primal_mineral_spring_fluid",
            () -> new FluidType(FluidType.Properties.create().lightLevel(8).canSwim(true).fallDistanceModifier(0)) {});
    static final DeferredHolder<Fluid,BaseFlowingFluid.Source> SOURCE = FLUIDS.register("primal_mineral_spring_fluid",
            () -> new BaseFlowingFluid.Source(properties()));
    static final DeferredHolder<Fluid,BaseFlowingFluid.Flowing> FLOW = FLUIDS.register("flowing_primal_mineral_spring",
            () -> new BaseFlowingFluid.Flowing(properties()));
    static final DeferredBlock<LiquidBlock> SPRING = SectContent.BLOCKS.register("primal_mineral_spring_fluid",
            () -> new LiquidBlock(SOURCE.get(),BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).lightLevel(s -> 8)));
    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(TYPE,SOURCE,FLOW).block(SPRING).tickRate(12).levelDecreasePerBlock(2);
    }
    static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
        BodyRefinement.register();
    }
}

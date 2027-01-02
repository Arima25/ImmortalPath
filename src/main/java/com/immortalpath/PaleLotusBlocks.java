package com.immortalpath;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.fluids.*;

final class PaleLotusBlocks {
    static final DeferredBlock<Block> JADE=make("ivory_jade_brick",0), PANE=make("silver_glass_pane",3),
            SEAL=make("dome_sky_seal_block",9), TILE=make("lotus_pagoda_tile",0), LANTERN=make("glowing_lotus_lantern",15),
            FLOWER=make("pale_lotus_blossom",5), VEIN=make("ancient_stone_vein",8), CLUSTER=make("ancient_stone_cluster",13),
            MARROW=make("void_marrow_calcified",6), FRACTURE=make("lost_history_fracture",15);
    static final DeferredItem<AncientStoneItem> STONE=SectContent.ITEMS.register("ancient_stone",AncientStoneItem::new);
    static final DeferredItem<Item> TEA=usable("clear_heart_tea"), SLIP=usable("head_realm_slip");

    static DeferredBlock<Block> make(String id,int light) {
        boolean delicate=id.contains("blossom") || id.contains("mote") || id.contains("lantern");
        boolean fixed=id.contains("seal_block") || id.contains("pedestal") || id.contains("stele") || id.equals("lost_history_fracture");
        var props=BlockBehaviour.Properties.of().lightLevel(s->light).strength(fixed?-1:delicate?.2f:4,fixed || id.contains("vein")?3600000:24)
                .sound(id.contains("glass")?SoundType.GLASS:SoundType.STONE);
        if(delicate) props.noCollission();
        if(delicate || id.contains("glass") || id.contains("seal_block") || id.equals("lost_history_fracture")) props.noOcclusion();
        if(id.contains("seal_block")) props.noCollission().noLootTable();
        var block=SectContent.BLOCKS.<Block>registerBlock(id,p->{
            if(id.equals("severed_sect_marble")) return new Block(p){
                @Override protected void tick(net.minecraft.world.level.block.state.BlockState s,ServerLevel l,BlockPos a,net.minecraft.util.RandomSource r){
                    if(l.isEmptyBlock(a.above(5))) l.setBlockAndUpdate(a.above(5),StarGraveBlocks.WARD.get().defaultBlockState());
                }
            };
            if(id.endsWith("_slab")) return new SlabBlock(p);
            if(id.endsWith("_pane")) return new IronBarsBlock(p);
            if(id.contains("seal_block") || id.contains("monolith")) return new TransparentBlock(p);
            return new Block(p);
        },props);
        if(!fixed) SectContent.ITEMS.registerSimpleBlockItem(block);
        return block;
    }
    static DeferredItem<Item> usable(String id) {
        return SectContent.ITEMS.register(id,()->new Item(new Item.Properties()){
            @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand){
                var stack=p.getItemInHand(hand);
                if(p instanceof ServerPlayer sp && AncientForceSystem.use(sp,id)) stack.consume(1,sp);
                return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
            }
        });
    }
    static final DeferredRegister<FluidType> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES,"immortalpath");
    static final DeferredRegister<Fluid> FLUIDS=DeferredRegister.create(Registries.FLUID,"immortalpath");
    static final DeferredHolder<FluidType,FluidType> TYPE=TYPES.register("mirror_pool_water",
            ()->new FluidType(FluidType.Properties.create().lightLevel(5).canSwim(true)) {});
    static final DeferredHolder<Fluid,BaseFlowingFluid.Source> SOURCE=FLUIDS.register("mirror_pool_water",()->new BaseFlowingFluid.Source(properties()));
    static final DeferredHolder<Fluid,BaseFlowingFluid.Flowing> FLOW=FLUIDS.register("flowing_mirror_pool_water",()->new BaseFlowingFluid.Flowing(properties()));
    static final DeferredBlock<LiquidBlock> POOL=SectContent.BLOCKS.register("mirror_pool_water",
            ()->new LiquidBlock(SOURCE.get(),BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).lightLevel(s->5)));
    static BaseFlowingFluid.Properties properties(){
        return new BaseFlowingFluid.Properties(TYPE,SOURCE,FLOW).block(POOL).tickRate(12);
    }
    static void register(IEventBus bus){ TYPES.register(bus); FLUIDS.register(bus); }
}

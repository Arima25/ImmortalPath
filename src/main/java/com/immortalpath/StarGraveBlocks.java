package com.immortalpath;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.*;
import static com.immortalpath.PaleLotusBlocks.make;
import static com.immortalpath.PaleLotusBlocks.usable;

final class StarGraveBlocks {
    static final DeferredBlock<Block> SLAB=make("fractured_obsidian_slab",0), GLASS=make("star_glass_monolith",10),
            THREAD=make("spatial_thread_block",15), MARBLE=make("severed_sect_marble",0), ORE=make("void_iron_ore",6),
            SHARD=make("tribulation_shard_cluster",12), WARD=make("star_glass_ward_core",15),
            PEDESTAL=make("broken_artifact_pedestal",8), MOTE=make("drifting_debris_mote",4), STELE=make("silent_grave_stele",4),
            CORE=make("tribulation_remnant_core",15);
    static final DeferredItem<Item> RELIC=SectContent.ITEMS.registerSimpleItem("broken_immortal_artifact"),
            SLIP=usable("ancient_dao_slip"), CATALYST=usable("ascendant_catalyst"), CUT=usable("space_cutting_talisman");
    static final DeferredItem<Arsenal.Blade> BLADE=SectContent.ITEMS.register("firmament_cleaver",()->
            new Arsenal.Blade(Mastery.Weapon.SWORD,16,-2.65f,1,true,Arsenal.SUNDERED,86));
    static void register(){}
}

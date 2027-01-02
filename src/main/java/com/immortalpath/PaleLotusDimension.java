package com.immortalpath;

import net.minecraft.world.level.block.*;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import static com.immortalpath.ImmortalShores.hash;

import static com.immortalpath.PaleLotusBlocks.*;
import static com.immortalpath.SeaDomainGenerator.*;

final class PaleLotusDimension extends ShoreColumn {
    static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> LEVEL=RealmFork.Shore.MIRROR_SEA.level;
    enum Zone { WATER_FLOW, DAO_DEPARTURE, XIEZHI_CONTINENT }
    static Zone zone(int x,int z){
        return land(x,z)?Zone.XIEZHI_CONTINENT:Math.hypot(x,z)<=188?Zone.DAO_DEPARTURE:Zone.WATER_FLOW;
    }
    static final class Zones extends BiomeSource {
        static final MapCodec<Zones> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
                RegistryOps.retrieveGetter(Registries.BIOME)).apply(i,Zones::new));
        private final List<Holder<Biome>> all=new ArrayList<>();
        Zones(HolderGetter<Biome> source) {
            for(var zone:Zone.values()) all.add(source.getOrThrow(ResourceKey.create(Registries.BIOME,
                    ResourceLocation.fromNamespaceAndPath("immortalpath","pale_lotus_"+zone.name().toLowerCase(Locale.ROOT)))));
        }
        @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
        @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return all.stream(); }
        @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler) {
            return all.get(zone(x*4+2,z*4+2).ordinal());
        }
    }

    PaleLotusDimension(int x,int z){
        var bubble=SeaDomainGenerator.at(x,z);
        int roof=bubble.roof(x,z), seed=hash(x,57,z);
        int floor=12+(int)(5*Math.sin(x*.051)+3*Math.cos(z*.16));
        int spine=(int)Math.abs(x+9*Math.sin(.04*z));
        boolean rib=Math.abs(wrap(z,42))<3 && spine<76;
        if(spine<9) floor+=23-spine;
        else if(rib) floor+=Math.max(1,19-spine/5);
        fill(0,0,Blocks.BEDROCK);
        fill(1,floor,Blocks.DEEPSLATE);
        if(spine<9 || rib) fill(floor-3,floor,spine<9 && Math.abs(z)<150?MARROW.get():Blocks.BONE_BLOCK);
        fill(floor+1,SEA,Blocks.WATER);
        if(seed%31==0) fill(floor,floor+1+seed%3,CLUSTER.get());
        if(seed%477==0 && spine<32) put(floor+2,FRACTURE.get());
        // A watertight lens separates the ocean above from each pocket of air.
        if(roof>SEA) {
            int edge=Math.max(Math.max(bubble.roof(x+1,z),bubble.roof(x-1,z)),Math.max(bubble.roof(x,z+1),bubble.roof(x,z-1)));
            fill(roof,Math.max(roof,edge),SEAL.get());
        }
        fill(Math.max(roof,to)+1,214,Blocks.WATER);
        if(Math.abs(wrap(z,64))<4) {
            int h=219+(int)(24*Math.cos(x*.025));
            fill(h,h+5,Blocks.BONE_BLOCK);
        }
        int dx=x-bubble.x(), dz=z-bubble.z();
        if(land(x,z)) {
            // Arch a solid continental shelf over the heart trench. Stone piers meet the spine.
            int vault=spine<=3?floor+1:Math.min(83,50+spine);
            fill(vault,98,Blocks.CALCITE);
            if(vault>floor+1 && seed%9==0) put(vault-1,Blocks.SEA_LANTERN);
            put(99,Blocks.MOSS_BLOCK);
            put(100,Math.abs(x)<=4 || Math.abs(z)<=4?JADE.get():Blocks.MOSS_CARPET);
            if(Math.abs(z)>22 && Math.abs(z)<37 && Math.abs(x)<=32 && Math.abs(x)>4){
                put(100,null);
                put(99,Math.abs(x)==32 || Math.abs(x)==5 || Math.abs(z)==23 || Math.abs(z)==36?JADE.get():POOL.get());
                if(seed%17==0) put(100,LANTERN.get());
            }
            // Paired old cherry courtyards around the sanctuary.
            int tx=Math.abs(x)-37,tz=wrap(z,23);
            if(Math.abs(z)<31 && Math.abs(tx)<=5 && Math.abs(tz)<=5){
                if(tx==0 && tz==0) fill(100,107,Blocks.CHERRY_LOG);
                double crown=Math.hypot(tx,tz);
                if(crown<5+Math.sin(.46*x+z)){
                    cherry(105+(int)(crown*.29),110-(int)(crown*.46));
                    if(seed%8==0) put(104,LANTERN.get());
                }
            }
            if(seed%127==0 && Math.abs(x)>10 && Math.abs(z)>10 && at(99).is(Blocks.MOSS_BLOCK)) put(101,FLOWER.get());
            if(Math.abs(x)==18 && Math.abs(z)==18) put(101,FRACTURE.get());
            pagoda(x,z,13,5);
            return;
        }
        if(roof<=SEA) return;
        if(seed%57==0) put(91,seed%4==0?FLOWER.get():LANTERN.get());
        int stride=bubble.radius()>140?104:55;
        int a=wrap(dx,stride), b=wrap(dz,stride);
        if(Math.hypot(dx-a,dz-b)+19>bubble.radius()) return;
        int d=Math.max(Math.abs(a),Math.abs(b));
        if(d<=12 && Math.hypot(a,b)<=14){
            fill(94+d/3,99,Blocks.CALCITE);
            if(Math.abs(a)<=1 && Math.abs(b)<=1) put(94,VEIN.get());
            put(100,JADE.get());
            if(d==11 && Math.min(Math.abs(a),Math.abs(b))>5) put(101,LANTERN.get());
            pagoda(a,b,6,2);
        } else if(Math.abs(a)<=1 && Math.abs(dz-b)+stride+19<=bubble.radius() && b>0 ||
                  Math.abs(a)<=1 && Math.abs(dz-b-stride)+19<=bubble.radius() && b<0) put(100,TILE.get());
    }
    private void pagoda(int x,int z,int size,int tiers){
        int a=Math.abs(x), b=Math.abs(z), r=Math.max(a,b), m=Math.min(a,b);
        if(r>size+3) return;
        if(r<=size) {
            fill(99,100,JADE.get());
            if(r==size-2 && m>1) put(100,POOL.get());
            if(r==size-1 && m==size-1) put(101,LANTERN.get());
        }
        for(int t=0;t<tiers;t++){
            int y=101+9*t,w=size-t;
            if(r==w && (m==w || m==w/2)) {
                fill(y,y+6,JADE.get());
                put(y,Blocks.CHISELED_QUARTZ_BLOCK);
                put(y+5,Blocks.GOLD_BLOCK);
            }
            if(r==w && m<=w) put(y+5,TILE.get());
            if(r==w+2 && m==w-1) put(y+5,LANTERN.get());
            if(r==w && m>2 && m<w/2) fill(y+2,y+5,PANE.get());
            if(r==w && m==w) put(y+5,LANTERN.get());
            if(r<=w+3){
                int h=y+6+Math.max(0,(w-r)/3)+Math.max(0,m-w);
                put(h,TILE.get());
                if(r<=w && t<tiers-1) put(y+8,JADE.get());
                if(r==0 && t==tiers-1) fill(h+1,h+6,LANTERN.get());
            }
        }
    }
}

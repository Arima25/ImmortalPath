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

import static com.immortalpath.StarGraveBlocks.*;

final class StarGraveDimension extends ShoreColumn {
    static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> LEVEL=RealmFork.Shore.STAR_GRAVE.level;
    static final BlockPos ARRIVAL=new BlockPos(0,121,16);
    enum Zone { SECT_RUINS, CRYSTAL_FIELD, RELIC_VAULTS, VOID_RIM }
    static Zone zone(int x,int z) {
        if(Math.hypot(x,z)>556) return Zone.VOID_RIM;
        int a=x-wrap(x,144), b=z-wrap(z,144);
        if(a==0 && b==0) return Zone.SECT_RUINS;
        if(a==0 && b==-144) return Zone.RELIC_VAULTS;
        return Zone.values()[hash(a,5,b)%3];
    }
    static final class Zones extends BiomeSource {
        static final MapCodec<Zones> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
                RegistryOps.retrieveGetter(Registries.BIOME)).apply(i,Zones::new));
        private final List<Holder<Biome>> all=new ArrayList<>();
        Zones(HolderGetter<Biome> source) {
            for(var zone:Zone.values()) all.add(source.getOrThrow(ResourceKey.create(Registries.BIOME,
                    ResourceLocation.fromNamespaceAndPath("immortalpath","star_grave_"+zone.name().toLowerCase(Locale.ROOT)))));
        }
        @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
        @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return all.stream(); }
        @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler) {
            return all.get(zone(x*4+2,z*4+2).ordinal());
        }
    }

    StarGraveDimension(int x,int z){
        int a=wrap(x,144), b=wrap(z,144), cx=x-a, cz=z-b;
        int seed=hash(cx,21,cz), grit=hash(x,22,z);
        Zone zone=zone(x,z);
        boolean start=cx==0 && cz==0, rim=zone==Zone.VOID_RIM;
        int base=start?120:97+seed%52;
        double d=Math.hypot(a,b*1.1)+3*Math.sin(x*.22)+4*Math.cos(z*.16);
        int size=rim?24+seed%12:start?65:48+seed%12;
        int h=base+(int)(Math.max(0,Math.abs(a)-18)*Math.signum(a)*.29);
        boolean split=Math.abs(a-26-4*Math.sin(.14*z))<3;
        if(d<size && !split){
            int low=h-4-(int)((size-d)*.44)-grit%4;
            fill(low,h-1,Blocks.DEEPSLATE);
            put(h,rim||zone==Zone.CRYSTAL_FIELD?Blocks.OBSIDIAN:MARBLE.get());
            if(grit%23==0) put(low,ORE.get());
            if(grit%51==0) put(h,SHARD.get());
            if(zone==Zone.CRYSTAL_FIELD){
                int q=Math.abs(wrap(x,14))+Math.abs(wrap(z,14));
                int peak=26+hash(x-wrap(x,14),4,z-wrap(z,14))%48;
                if(q<5) fill(h,h+(5-q)*peak/5,grit%7==0?SHARD.get():GLASS.get());
                else if(grit%11==0) put(h,ORE.get());
            }
            if(!rim && zone!=Zone.CRYSTAL_FIELD) StarGraveLandmarks.build(this,a,b,base,zone,start);
            if(rim && grit%373==0) put(h+3,CORE.get());
        } else if(split && Math.abs(b)%11==2 && d<size) put(h-3,THREAD.get());
        else {
            double trail=9*Math.sin(x*.074+seed%13)+b;
            if(Math.abs(trail)<4 && grit%5<2) fill(base-3,base-1,grit%9==0?ORE.get():Blocks.TUFF);
            if(grit%101==0) put(base-24+grit%45,MOTE.get());
        }
        if(start && Math.abs(a)<3 && b< -48) put(base,THREAD.get());
        if(cx==0 && cz==-144 && Math.abs(a)<3 && b>=40)
            put(120+(base-120)*(72-b)/32,THREAD.get());
    }
}

package com.immortalpath;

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
import static com.immortalpath.MuspelheimBlocks.*;
import static com.immortalpath.ImmortalShores.hash;

/** The approach faces north. Columns are pure functions of global coordinates, even inside the castle. */
final class MuspelheimDimension extends ImmortalShores.Column {
    static final ResourceKey<Level> LEVEL=RealmFork.Shore.ASHEN_SPIRE.level;
    static final BlockPos ARRIVAL=new BlockPos(0,83,0);
    static final int CALDERA=-176, SEA=49;
    enum Zone { ASH_PLAINS, FURNACE_SPIRES, MOLTEN_RIVERS, SOVEREIGN_CITADEL }
    static final class Zones extends BiomeSource {
        static final MapCodec<Zones> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
                RegistryOps.retrieveGetter(Registries.BIOME)).apply(i,Zones::new));
        private final List<Holder<Biome>> all=new ArrayList<>();
        Zones(HolderGetter<Biome> source) {
            for(var zone:Zone.values()) all.add(source.getOrThrow(ResourceKey.create(Registries.BIOME,
                    ResourceLocation.fromNamespaceAndPath("immortalpath","muspelheim_"+zone.name().toLowerCase(Locale.ROOT)))));
        }
        @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
        @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return all.stream(); }
        @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler) {
            return all.get(zone(x*4+2,z*4+2).ordinal());
        }
    }
    static int wrap(int a,int size) { return Math.floorMod(a+size/2,size)-size/2; }
    static double radius(int x,int z) { return Math.hypot(x,z-CALDERA); }
    static double river(int x,int z) {
        return Math.abs(wrap(x-62-(int)(20*Math.sin(z*.032)+6*Math.cos(z*.071)),300));
    }
    static double oasis(int x,int z) { return Math.hypot(wrap(x+39,300),wrap(z-16,300)); }
    static Zone zone(int x,int z) {
        if(radius(x,z)<115) return Zone.SOVEREIGN_CITADEL;
        if(river(x,z)<22) return Zone.MOLTEN_RIVERS;
        if(Math.abs(wrap(x-154,300))<61) return Zone.FURNACE_SPIRES;
        return Zone.ASH_PLAINS;
    }
    static int ground(int x,int z) {
        double r=radius(x,z), river=river(x,z);
        double h=75+6*Math.sin(.031*x+.048*z)+5*Math.sin(.025*z-.06*x)+2*Math.cos(.12*x+.072*z);
        h+=Math.min(1,Math.max(0,(64-Math.abs(wrap(x-154,300)))/34.))*14;
        h=Math.floor(h*.48)*2;
        if(river<29) h+=(37+river*.78-h)*Math.min(1,(29-river)/14);
        if(r<125) h+=(32-h)*Math.min(1,(125-r)/14);
        if(r>122 && oasis(x,z)<24) h+=(66-h)*Math.min(1,(24-oasis(x,z))/11);
        return (int)h;
    }
    final BlockState[] blocks=new BlockState[384];
    @Override BlockState at(int y) { return blocks[y]; }
    void put(int y,Block block) {
        if(y<1 || y>=384) return;
        blocks[y]=block==null?null:block.defaultBlockState();
        to=Math.max(to,y);
    }
    void fill(int lo,int hi,Block b) {
        if(lo>hi) return;
        Arrays.fill(blocks,lo,hi+1,b==null?null:b.defaultBlockState());
        to=Math.max(to,hi);
    }
    MuspelheimDimension(int x,int z) {
        int h=ground(x,z), seed=hash(x,131,z);
        from=0;
        blocks[0]=Blocks.BEDROCK.defaultBlockState();
        fill(1,h-6,Blocks.DEEPSLATE);
        fill(h-5,h-1,BASALT.get());
        double vein=Math.abs(5*Math.cos(x*.1)+6*Math.sin(z*.13)+3*Math.sin((x-z)*.2));
        put(h,vein<.56?SLAG.get():vein<1.25?OBSIDIAN.get():seed%9==0?Blocks.TUFF:ASH.get());
        if(h<SEA) fill(h+1,SEA,MAGMA.get());
        if(h>=SEA && h<55 && seed%6==0) put(h+1,seed%3==0 && seed%4!=0?HERB.get():LOTUS.get());
        if(h>59 && seed%21==0) put(h+1,SLAB.get());
        if(radius(x,z)<128) MuspelheimLandmarks.castle(this,x,z);
        else {
            if(oasis(x,z)<=14) MuspelheimLandmarks.oasis(this,wrap(x+39,300),wrap(z-16,300),seed);
            else if(Math.abs(wrap(x-154,300))<=65) MuspelheimLandmarks.spire(this,x,z,h,seed);
            else if(river(x,z)<36) MuspelheimLandmarks.bridge(this,x,z,h);
            else MuspelheimLandmarks.plain(this,x,z,h,seed);
        }
        if(z>=-84 && z<=10 && Math.abs(x)<=10) MuspelheimLandmarks.approach(this,x,z,h);
        if(z>10 && z<=28 && Math.abs(x)<=5) {
            int y=92-z;
            if(h<y) { fill(h,y-1,BASALT.get()); put(y,BRICK.get()); }
        }
    }
    static BlockPos safeArrival(ServerLevel l) {
        for(int i=0;i<=6;i++) for(int x=-i;x<=i;x++) {
            BlockPos p=ARRIVAL.offset(x,0,i);
            if(l.getBlockState(p.below()).isCollisionShapeFullBlock(l,p.below()) &&
                    l.isEmptyBlock(p) && l.isEmptyBlock(p.above())) return p;
        }
        for(int i=84;i<381;i++) {
            var at=new BlockPos(0,i,0);
            if(l.isEmptyBlock(at) && l.isEmptyBlock(at.above())) {
                if(l.isEmptyBlock(at.below())) l.setBlockAndUpdate(at.below(),BRICK.get().defaultBlockState());
                return at;
            }
        }
        return ARRIVAL;
    }
}

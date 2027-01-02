package com.immortalpath;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import static com.immortalpath.BeastStarBlocks.*;
import static com.immortalpath.ImmortalShores.hash;

final class BeastStarDimension extends ImmortalShores.Column {
    static final BlockPos ARRIVAL = new BlockPos(0,173,0);
    enum Zone { ANCIENT_FOREST, RIDGES, SWAMP, APEX_GROUNDS }
    enum Wind { STILL, HEAVY, UPDRAFT }
    static final class Zones extends BiomeSource {
        static final MapCodec<Zones> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RegistryOps.retrieveGetter(Registries.BIOME)).apply(i,Zones::new));
        final List<Holder<Biome>> biomes = new ArrayList<>();
        Zones(HolderGetter<Biome> from) {
            for (Zone zone:Zone.values()) biomes.add(from.getOrThrow(ResourceKey.create(Registries.BIOME,
                    ResourceLocation.fromNamespaceAndPath("immortalpath","beast_star_"+zone.name().toLowerCase(Locale.ROOT)))));
        }
        protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
        protected Stream<Holder<Biome>> collectPossibleBiomes() { return biomes.stream(); }
        public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler) {
            return biomes.get(zone(x*4+2,z*4+2).ordinal());
        }
    }

    static BlockPos safeLanding(ServerLevel l) {
        // Old visits may have generated the original, much lower island.
        for (int r=0;r<=4;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            BlockPos p=ARRIVAL.offset(dx,0,dz);
            if (l.getBlockState(p.below()).isCollisionShapeFullBlock(l,p.below())
                    && l.isEmptyBlock(p) && l.isEmptyBlock(p.above())) return p;
        }
        for (int y=l.getMaxBuildHeight()-4;y>0;y--) {
            BlockPos p=new BlockPos(0,y,0);
            if (l.getBlockState(p.below()).isCollisionShapeFullBlock(l,p.below()) && l.isEmptyBlock(p) && l.isEmptyBlock(p.above())) return p;
        }
        l.setBlock(ARRIVAL.below(),TOTEM.get().defaultBlockState(),3);
        return ARRIVAL;
    }

    static int wrap(int n,int size) { return Math.floorMod(n+size/2,size)-size/2; }
    static double ring(int x,int z) { return Math.hypot(wrap(x-144,480),wrap(z+120,480)); }
    static double river(int x,int z) { return Math.abs(wrap(z-141-(int)(17*Math.sin(x*.035)+7*Math.sin(x*.067)),480)); }
    static double ridge(int x,int z) {
        return Math.min(Math.abs(wrap(x-154-(int)(23*Math.sin(z*.025)),480)),
                Math.abs(wrap(z+173-(int)(18*Math.sin(x*.031)),480)));
    }
    static Zone zone(int x,int z) {
        if (ring(x,z)<48) return Zone.APEX_GROUNDS;
        if (river(x,z)<57) return Zone.SWAMP;
        return ridge(x,z)<66 ? Zone.RIDGES : Zone.ANCIENT_FOREST;
    }
    static Wind wind(int x,int z) {
        if (Math.hypot(wrap(x-10,64),wrap(z+6,64))<=4.5) return Wind.UPDRAFT;
        return Math.abs(wrap(x+z/3+(int)(6*Math.sin(z*.07))+18,64))<=6 ? Wind.HEAVY : Wind.STILL;
    }
    static double spring(int x,int z) {
        int dx=wrap(x,80), sx=x-dx;
        return Math.hypot(dx,wrap(z-141-(int)(17*Math.sin(sx*.035)+7*Math.sin(sx*.067))+24,480));
    }
    static int ground(int x,int z) {
        double r=ring(x,z), stream=river(x,z), ridge=ridge(x,z);
        double floor=67+6*Math.sin(x*.054+z*.04)+4*Math.sin(z*.092-x*.03)+1.5*Math.cos(z*.24+x*.2);
        if (stream<62) floor+=(43+Math.min(stream,26)*.52+2*Math.sin(x*.17)-floor)*Math.min(1,(62-stream)/31);
        else if (ridge<78) {
            double fang=Math.hypot(wrap(x+(int)(5*Math.sin(z*.09)),38),wrap(z,42));
            double crest=102+90*Math.max(0,1-fang/18)+14*Math.sin(x*.13+z*.12);
            floor+=crest*Math.min(1,Math.min((stream-62)/24,(78-ridge)/54));
        }
        if(r<76) floor+=(124-floor)*Math.min(1,(76-r)/31);
        return (int)Math.min(275,floor);
    }

    final BlockState[] states = new BlockState[320];
    @Override BlockState at(int y) { return states[y]; }
    void put(int y,Block b) {
        if (y<=0 || y>=320) return;
        states[y]=b==null?null:b.defaultBlockState();
        to=Math.max(y,to);
    }
    void span(int a,int b,Block block) {
        if (a>b) return;
        Arrays.fill(states,Math.max(1,a),Math.min(320,b+1),block.defaultBlockState());
        to=Math.max(to,Math.min(319,b));
    }
    BeastStarDimension(int x,int z) {
        int h=ground(x,z), seed=hash(x,33,z);
        Zone zone=zone(x,z);
        from=0;
        states[0]=Blocks.BEDROCK.defaultBlockState();
        span(1,h-6,Blocks.DEEPSLATE);
        if (zone==Zone.RIDGES) {
            for(int y=46;y<=h;y++) {
                int layer=Math.floorMod(y+(int)(3*Math.sin(x*.09+z*.07)),23);
                put(y,layer<4 ? BRONZE.get() : layer==4 && seed%4==0 ? ORE.get() :
                        layer<12 ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE);
            }
            int u=wrap(x,19),v=wrap(z,19);
            double shard=Math.min(Math.hypot(u,v),Math.min(Math.hypot(u+3,v-1)+.7,Math.hypot(u-2,v+2)+1));
            if (shard<3.6) {
                span(h-5,h+1,ORE.get());
                if (shard<2.5) span(h+2,h+2+(int)((2.5-shard)*4),GEM.get());
            }
        } else if(zone==Zone.APEX_GROUNDS) {
            span(h-5,h,seed%7==0 ? BRONZE.get() : Blocks.POLISHED_BASALT);
            double r=ring(x,z), a=Math.atan2(wrap(z+120,480),wrap(x-144,480));
            double side=Math.abs(Math.sin(9*a))*r/9;
            if (r>17 && r<37 && side<2.5) for(int i=0;i<33;i++) {
                double t=i/32.;
                if (Math.hypot(r-33+13*t*t*t,side)<3-t*2) put(h+i+1,Blocks.BONE_BLOCK);
            }
            if(r<8 && (r>6 || r<2)) put(h,TOTEM.get());
        } else {
            boolean wet=zone==Zone.SWAMP;
            span(h-5,h-1,wet?Blocks.PACKED_MUD:Blocks.DIRT);
            put(h,wet ? Blocks.MUD : seed%6==0 ? Blocks.PODZOL : Blocks.MOSS_BLOCK);
            if (wet && h<51) {
                span(h+1,51,Blocks.WATER);
                if(Math.hypot(wrap(x,14),wrap(z,17))<3.3 && (x%14!=0 || wrap(z,17)<1)) put(52,LILY.get());
            } else if(seed%4==0) put(h+1,seed%12==0?Blocks.FERN:MOSS.get());
            int dx=wrap(x+28,96), dz=wrap(z-20,96);
            double court=Math.hypot(dx,dz);
            if(!wet && court<=10 && zone(x-dx,z-dz)==Zone.ANCIENT_FOREST) {
                int y=ground(x-dx,z-dz)+1;
                span(h-5,y-1,Blocks.MOSSY_STONE_BRICKS);
                put(y,court>8 || court<2 ? BRONZE.get() : Blocks.CHISELED_STONE_BRICKS);
                for (int j=y+1;j<=h+1;j++) put(j,null);
                if (court>8 && (dx==0 || dz==0)) span(y+1,y+4,TOTEM.get());
            }
            BeastStarTrees.grow(this,x,z,h,seed);
            double pool=spring(x,z);
            if (pool<6.5) {
                span(42,52,BRONZE.get());
                if (pool<5) span(51,52,SPRING.get());
                for(int y=53;y<=65;y++) put(y,null);
                if (pool>=5 && seed%6==0) put(53,GEM.get());
            }
        }
        if (wind(x,z)==Wind.UPDRAFT && zone==Zone.ANCIENT_FOREST)
            for(int y=h+2;y<=to;y++) states[y]=null;
        double radius=Math.hypot(x,z);
        if(radius<8 || Math.abs(x)<=2 && z>0 && z<=14) {
            span(169+(int)(radius/4),171,BRONZE.get());
            put(172,radius<1 || radius>5 && radius<6 ? TOTEM.get() : Blocks.CUT_SANDSTONE);
            for(int y=173;y<198;y++) put(y,null);
            if (Math.abs(x)==5 && Math.abs(z)==4) {
                span(173,175,TOTEM.get());
                put(176,GEM.get());
            }
        }
        if(x==-8 && Math.abs(z)<2) span(h+1,172,VINE.get());
    }
}

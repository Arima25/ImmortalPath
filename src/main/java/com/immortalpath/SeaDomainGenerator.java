package com.immortalpath;

import net.minecraft.world.level.block.*;
import net.minecraft.core.BlockPos;
import static com.immortalpath.ImmortalShores.hash;

/** The larger central bubble pins a lattice of progressively smaller satellites. */
final class SeaDomainGenerator {
    static final int SEA=90;
    record Bubble(int x,int z,int radius) {
        double distance(int a,int b){ return Math.hypot(a-x,b-z); }
        int roof(int a,int b){
            double d=distance(a,b);
            return d>radius?SEA:SEA+1+(int)(Math.min(100,radius)*Math.sqrt(1-d*d/(radius*radius)));
        }
        BlockPos dock(){ return new BlockPos(x,101,z+8); }
    }
    static Bubble at(int x,int z) {
        int cx=x-ShoreColumn.wrap(x,384), cz=z-ShoreColumn.wrap(z,384);
        if(cx==0 && cz==0) return new Bubble(0,0,188);
        double d=Math.hypot(cx,cz);
        int pull=(int)Math.min(32,9000/d);
        return new Bubble(cx-(int)(pull*cx/d),cz-(int)(pull*cz/d),Math.max(68,132-(int)(d/16)));
    }
    static boolean deep(BlockPos p) {
        int x=p.getX(), z=p.getZ(), y=p.getY();
        return y<SEA-6 || y>at(x,z).roof(x,z) || at(x,z).distance(x,z)>at(x,z).radius;
    }
    static boolean land(int x,int z){ return Math.hypot(x,z)<64+5*Math.cos(.1*x)+4*Math.sin(.15*z); }
    static final BlockPos ARRIVAL=at(384,0).dock();
    static BlockPos dock(BlockPos p){
        int x=p.getX(),z=p.getZ();
        var best=at(x,z);
        // Lattice cells are displaced toward the center. Compare adjacent surfaces at their seams.
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++){
            var b=at(x+i*384,z+j*384);
            if(b.distance(x,z)-b.radius()<best.distance(x,z)-best.radius()) best=b;
        }
        return best.dock();
    }
}

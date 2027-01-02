package com.immortalpath;

import net.minecraft.world.level.block.*;
import net.minecraft.core.BlockPos;
import static com.immortalpath.ImmortalShores.hash;

import static com.immortalpath.StarGraveBlocks.*;

final class StarGraveLandmarks {
    static void build(ShoreColumn c,int x,int z,int y,StarGraveDimension.Zone zone,boolean start){
        int a=Math.abs(x), b=Math.abs(z), r=Math.max(a,b), m=Math.min(a,b);
        boolean tomb=zone==StarGraveDimension.Zone.RELIC_VAULTS || start;
        int w=start?14:10;
        if(r<=w+3){
            c.put(y,(r==w+2 || r==w-2)?Blocks.CUT_COPPER:MARBLE.get());
            if(r==w && (m==w || m==w/2)) {
                c.fill(y+1,tomb?y+11:y+12-Math.floorMod(x+z,5),MARBLE.get());
                c.put(y+2,Blocks.CHISELED_COPPER);
            }
            if(tomb){
                if(r==w && m>2 && m<w) c.fill(y+4,y+8,GLASS.get());
                int roof=y+10+(w+3-r)/2;
                c.put(roof,r%4==0?Blocks.CUT_COPPER:SLAB.get());
                if(r==0) {
                    c.put(y+1,PEDESTAL.get());
                    c.put(y+6,WARD.get());
                    c.fill(roof+1,roof+7,THREAD.get());
                }
            } else if(x+z<0 && r>=w-3) c.put(y+11,SLAB.get());
            if(a==6 && z==6) c.put(y+1,STELE.get());
        }
        double radius=Math.hypot(x,z);
        if(Math.abs(radius-31)<1.8) c.put(y,SLAB.get());
        // The blade leans over its impact scar, with a separate gilded guard and broken grip.
        int dz=z+25;
        if(Math.abs(dz)<=2 && x>=-16 && x<=13){
            for(int j=1;j<=56;j++){
                int off=Math.abs(x+12-j/4);
                if(j<39 && off<=4) c.put(y+j,off==4?GLASS.get():off==0?THREAD.get():MARBLE.get());
                if(j>=39 && j<=42 && off<13) c.put(y+j,Blocks.GOLD_BLOCK);
                if(j>42 && off<2) c.put(y+j,j%4==0?Blocks.CUT_COPPER:Blocks.OBSIDIAN);
            }
        }
    }
}

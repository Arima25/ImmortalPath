package com.immortalpath;

import net.minecraft.world.level.block.Blocks;
import static com.immortalpath.BeastStarBlocks.*;
import static com.immortalpath.BeastStarDimension.*;
import static com.immortalpath.ImmortalShores.hash;

/** Project each candidate tree into this one column. No reads or writes to neighbouring chunks. */
final class BeastStarTrees {
    static void grow(BeastStarDimension c,int x,int z,int floor,int seed) {
        int gx=Math.floorDiv(x+24,48), gz=Math.floorDiv(z+24,48);
        for(int i=gx-1;i<=gx+1;i++) for(int j=gz-1;j<=gz+1;j++) {
            int key=hash(i,754,j);
            int cx=i*48+key%17-8, cz=j*48+(key>>7)%17-8;
            if(i==0 && j==0) { cx=0; cz=14; }
            int dx=x-cx,dz=z-cz;
            double d=Math.hypot(dx,dz);
            if(d>39 || ring(cx,cz)<60 || ridge(cx,cz)<66) continue;
            boolean swamp=river(cx,cz)<57;
            if(swamp && (key&1)==0) continue;
            int base=ground(cx,cz),height=80+key%81,top=base+height;
            if(i==0 && j==0) top=208;
            double radius=3+(key>>4)%5, theta=Math.atan2(dz,dx), phase=key%628*.01;
            double root=Math.pow(Math.max(0,Math.cos(theta*7+phase+d*.15)),4);
            if(d<radius+18 && root>.25 && d>radius-1) {
                double along=(d-radius)/18;
                int arch=(int)(11*Math.sin(along*Math.PI));
                int y=Math.max(floor,base)+arch;
                c.span(along<.15 || along>.84 ? Math.min(floor,base)-1 : y-2,
                        y+1+(int)(root*6*(1-along)),ROOT.get());
            }
            if(d<=radius+2) {
                for(int y=Math.min(floor,base)-2;y<=top;y++) {
                    double r=radius+.5*Math.cos(theta*8+phase+y*.04)+Math.max(0,1-(y-base)/20.)*2;
                    if (d>r) continue;
                    boolean door=Math.abs(dx)<=1 && dz<0 && y>base && y<=base+5;
                    c.put(y,door || d<r-2 && y>base && y<top-8 && (y-base)%23!=0 ? null :
                            d<r-1 ? HEART.get() : LOG.get());
                }
                if(d<radius-2 && dx==0 && dz==0) c.span(base+1,top-6,VINE.get());
            }
            if(d>radius-.3 && d<radius+3.8) {
                for(int k=0;base+5+k*4<top;k++) {
                    if(Math.cos(theta-k*.86-phase)>.78) c.put(base+5+k*4,CAP.get());
                }
            }
            if(d<22) crown(c,d,theta,top,19,phase,seed);
            for(int k=0;k<10;k++) {
                double angle=phase+k*2.4, co=Math.cos(angle),si=Math.sin(angle);
                double u=dx*co+dz*si,v=dz*co-dx*si;
                int length=19+(key>>(2*k))%12;
                if(u<0 || u>length+12 || Math.abs(v)>13) continue;
                int y=base+25+(top-base-30)*k/10;
                double t=Math.min(1,u/length);
                double cross=Math.abs(v-2*Math.sin(t*5));
                double tip=Math.hypot(length-u,v+2);
                int deck=y+(int)(t*5-2*Math.sin(t*3));
                if (d>radius-1 && u<=length && cross<4-t*2) {
                    c.span(deck-1-(int)((1-t)*3),deck,LOG.get());
                    if (seed%6==0) c.put(deck+1,MOSS.get());
                    if(k==5 && (int)u==12 && (int)v==2) c.span(deck+1,deck+3,TOTEM.get());
                    if (cross>2 && seed%13==0) c.span(Math.max(floor+1,deck-18-seed%26),deck-3,VINE.get());
                }
                if (k==7 && tip<5) {
                    c.span(y+3,y+5,LOG.get());
                    if (tip>3.4) c.put(y+6,Blocks.HAY_BLOCK);
                    else if(tip<1.1) c.put(y+6,Blocks.CALCITE);
                } else if(tip<12) crown(c,tip,theta,y+6,9,phase+k,seed);
            }
        }
    }

    private static void crown(BeastStarDimension c,double d,double angle,int y,int size,double phase,int seed) {
        double r=size+1.7*Math.sin(angle*6+phase)+Math.sin(angle*11-phase)+seed%3-1;
        if (d>r || seed%37==0) return;
        int lift=(int)((r-d)*.42);
        int bottom=y+lift/2-1;
        c.span(bottom,y+lift+1+(seed&1),LEAF.get());
        if (d>r-3 && seed%14==0) c.span(bottom-9-seed%19,bottom-1,VINE.get());
    }
}

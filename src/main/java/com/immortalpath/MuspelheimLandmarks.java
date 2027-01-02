package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import static com.immortalpath.MuspelheimDimension.*;
import static com.immortalpath.MuspelheimBlocks.*;
import static com.immortalpath.ImmortalShores.hash;

final class MuspelheimLandmarks {
    // Floor centres, ordered by birth. The first encounter is at the southern drawbridge.
    static final BlockPos[] COURT={null,at(0,254,0),at(-36,232,24),at(-56,213,56),
            at(-79,196,0),at(-56,179,-56),at(0,162,-79),at(56,145,-56),at(79,128,0),
            at(56,111,56),at(0,94,79)};
    static final BlockPos[] WINGS={at(104,128,0),at(-104,196,0),at(0,162,-104),at(78,145,-56),at(-78,179,-56)};
    private static BlockPos at(int x,int y,int z) { return new BlockPos(x,y,z+CALDERA); }
    static BlockPos guard(int rank) { return COURT[rank].offset(0,1,rank==1?0:-3); }
    static BlockPos seal(int rank) { return COURT[rank].offset(0,1,10); }
    static int hex(int x,int z) { return (int)Math.ceil(Math.max(Math.abs(x),Math.abs(z)*.866+Math.abs(x)*.5)); }

    static void flame(MuspelheimDimension c,int y) {
        c.put(y,BRAZIER.get());
        c.fill(y+1,y+3,FLAME.get());
    }
    static void approach(MuspelheimDimension c,int x,int z,int h) {
        int a=Math.abs(x),y=82+Math.max(0,-z)/7;
        if(a<=(z>=-8?10:6)) {
            c.fill(y-5,y-2,BASALT.get());
            c.fill(y-1,y,BRICK.get());
            c.put(y,a==0 && z%5==0?RUNE.get():a==4?BRONZE.get():a<4?Blocks.POLISHED_BASALT:BRICK.get());
            c.fill(y+1,y+8,null);
            if(z%21==0 || z>=-8) c.fill(Math.min(h,y-6),y-5,BASALT.get());
            if(a==6 && z%14==0) { c.fill(y+1,y+3,RUNE.get()); flame(c,y+4); }
            else if(a==6 && z<-8) c.put(y+1,BRONZE.get());
            if(x==-4 && z==3) flame(c,y+1);
        }
        if(a>=7 && z<=-8 && Math.floorMod(z,28)<=3) {
            int t=11-a;
            c.fill(40,y+15+t,BASALT.get());
            for(int j=0;j<4;j++) c.put(y+j*5,BRONZE.get());
            if(a==7) c.fill(y+3,y+13,RUNE.get());
            if(a==8 && z%28==0) flame(c,y+20);
        }
        if(a==8 && z<=-25) chain(c,z,28,y+14);
    }
    private static void chain(MuspelheimDimension c,int along,int length,int y) {
        double u=Math.floorMod(along,length)/(double)length;
        int mid=y-(int)(length*.19*4*u*(1-u));
        int phase=Math.floorMod(along,7);
        if(phase==0 || phase==6) c.fill(mid-2,mid+2,CHAIN.get());
        else { c.fill(mid+1,mid+2,CHAIN.get()); c.fill(mid-2,mid-1,CHAIN.get()); }
    }
    static void bridge(MuspelheimDimension c,int x,int z,int h) {
        int dz=wrap(z,94);
        double d=river(x,z);
        int y=79;
        if(Math.abs(dz)<=5) {
            int soffit=(int)(y-5-28*Math.pow(d/36,2));
            c.fill(soffit,y-2,Math.abs(dz)==5?BRONZE.get():BeastStarBlocks.BEAM.get());
            c.put(y-1,BASALT.get());
            c.put(y,Math.abs(dz)==3 || dz==0 && x%5==0?RUNE.get():BRICK.get());
            c.fill(y+1,y+6,null);
            if(Math.abs(dz)==5) {
                c.put(y+1,BRONZE.get());
                if(x%11==0) flame(c,y+2);
            }
        }
    }
    static void plain(MuspelheimDimension c,int x,int z,int h,int seed) {
        int u=wrap(x+19,72),v=wrap(z+34,91);
        if(Math.abs(u)<=10 && Math.abs(v)<=4) {
            int base=ground(x-u,z-v);
            if(Math.abs(u)<5) c.fill(h-2,base+8,BRICK.get());
            if(Math.abs(v)<=3) {
                c.fill(base+8+Math.abs(u)/3,base+13,BRONZE.get());
                c.put(base+14,RUNE.get());
            }
        } else if(Math.abs(v-14)<=1) chain(c,u+36,36,h+6);
        else if(Math.abs(u-17)<2 && Math.abs(v+15)<2) c.fill(h+1,h+7+seed%6,LOG.get());
    }
    static void oasis(MuspelheimDimension c,int x,int z,int seed) {
        double r=Math.hypot(x,z);
        c.fill(59,65,STEAM.get());
        c.fill(66,80,null);
        if(r<7) c.fill(63,65,Blocks.WATER);
        if(r>=7 && r<8 && seed%5==0) c.put(66,LOTUS.get());
        if(r>9 && r<11 && (Math.abs(x)%5==0 || Math.abs(z)%5==0)) {
            c.fill(66,75,BRONZE.get()); c.put(73,RUNE.get());
        }
        if(r<=12 && (r>5 || z<=0)) {
            c.put(76,BRICK.get()); c.put(77,BRONZE.get());
            if(r<6) c.put(76,GLASS.get());
        }
    }
    static int spireHeight(int x,int z) { return 253+hash(x,55,z)%101; }
    static void spire(MuspelheimDimension c,int x,int z,int h,int seed) {
        int u=wrap(x-154,300),v=wrap(z,90);
        int top=spireHeight(x-u,z-v),r=hex(u,v);
        if(r<=19) {
            tower(c,u,v,top,18,seed,false);
            if(r==18 && Math.floorMod(u+v,7)<2) for(int y=115+seed%8;y<top-12;y+=21) {
                c.fill(y,y+2,ORE.get()); c.put(y+3,QUARTZ.get());
            }
            if(r==19 && (seed%4==0)) c.fill(h+1,h+seed%78,ORE.get());
            if(u==0 && v==4) c.put(top+1,PillFurnace.IMMORTAL.get());
            if(u==-6 && v==0) flame(c,top+1);
            if(u==0 && v==0) c.put(top,CORE.get());
            // The lower lift is reached on foot. An unbroken climbing shaft follows the outer wall.
            if(u==-18 && v==0) c.fill(h,top,BeastStarBlocks.VINE.get());
        }
        if(Math.abs(u)<=5 && Math.abs(v)>18) {
            int sign=Integer.signum(v);
            int next=spireHeight(x-u,z-v+90*sign);
            double t=(Math.abs(v)-18)/54.;
            int y=top+(int)Math.round(t*(next-top));
            c.fill(y-6,y-2,BASALT.get());
            c.fill(y-1,y,Math.abs(u)==4?RUNE.get():BRICK.get());
            if(Math.abs(u)==5) { c.put(y+1,BRONZE.get()); chain(c,v,45,y+16); }
        }
        int d=hex(Math.abs(u)-35,wrap(v+15,41));
        if(d<=9) {
            int end=h+38+hash(x-Math.abs(u),99,z-v)%72;
            c.fill(h-4,end-d*4,d==8?RUNE.get():BASALT.get());
            if(d<3) c.fill(end-6,end+4-d*2,QUARTZ.get());
        }
    }
    static void tower(MuspelheimDimension c,int x,int z,int top,int size,int seed,boolean court) {
        int r=hex(x,z);
        if(r>size+2) return;
        boolean rib=Math.abs(x)<2 || Math.abs(z)<2 || Math.abs(Math.abs(x)-Math.abs(z)*1.72)<1.5;
        if(r<=size-3 || rib && r<=size-1) {
            c.fill(25,top-6,rib?OBSIDIAN.get():BASALT.get());
            for(int y=55;y<top-24;y+=30) {
                c.fill(y,y+2,BRONZE.get());
                if(!rib && r>=size-5 && Math.floorMod(x+z,6)<3) c.fill(y+5,y+19,GLASS.get());
                if(rib) c.fill(y+4,y+24,RUNE.get());
            }
        }
        if(r>size) return;
        c.fill(top-10+Math.max(0,r-size+6),top-2,BASALT.get());
        c.put(top-2,BRONZE.get()); c.put(top-1,BRICK.get());
        c.put(top,r==size-2 || r==6?BRONZE.get():r==size-3 || (rib && r>6)?RUNE.get():Blocks.POLISHED_BLACKSTONE_BRICKS);
        int port=Math.min(Math.abs(x),Math.abs(z));
        if(r>=size-1 && port>=6) {
            int peak=(Math.abs(x)+Math.abs(z))%5==0?4:2;
            c.fill(top+1,top+peak,BRICK.get()); c.put(top+peak,BRONZE.get());
        }
        if(Math.abs(x)>=size-3 && Math.abs(z)<4) {
            c.fill(top+1,top+14,BRONZE.get());
            if(Math.abs(z)<2) c.fill(top+3,top+12,RUNE.get());
            c.fill(top+15,top+21-(Math.abs(x)-size+3)*2,BASALT.get());
            if(Math.abs(x)==size-2 && z==0) flame(c,top+20);
        }
        if(court && Math.abs(x)<10 && z>=-13 && z<=-9) {
            boolean arch=Math.abs(x)%6==3;
            if(arch) c.fill(top+1,top+15,BRONZE.get());
            else if(z==-13) c.fill(top+2,top+12,GLASS.get());
            else if(z==-12) c.fill(top+2,top+12,PANE.get());
            c.fill(top+14,top+16,BRICK.get());
        }
    }

    static void castle(MuspelheimDimension c,int x,int z) {
        int local=z-CALDERA;
        double d=radius(x,z);
        // A spiral of incandescent currents in the caldera, below the suspended courts.
        if(d<108 && Math.cos(d*.34+Math.atan2(local,x)*6)>.86) c.put(SEA+1,SLAG.get());
        if(d>88 && d<96) {
            c.fill(59,66,BRICK.get()); c.put(67,BRONZE.get());
            if(d>94 && Math.floorMod(x+z,4)<2) c.fill(68,71,RUNE.get());
        }
        if(Math.abs(x)<3 || Math.abs(local)<3) {
            c.fill(52,67,BASALT.get());
            if(Math.abs(x)==2 || Math.abs(local)==2) chain(c,(Math.abs(x)+Math.abs(local)),40,116);
        }
        for(int i=10;i>1;i--) {
            BlockPos a=COURT[i], b=COURT[i-1];
            int dx=x-a.getX(),dz=z-a.getZ(),vx=b.getX()-a.getX(),vz=b.getZ()-a.getZ();
            double len=Math.hypot(vx,vz),t=(dx*vx+dz*vz)/(len*len);
            if(t<0 || t>1) continue;
            double side=Math.abs(dx*vz-dz*vx)/len;
            if(side>7) continue;
            int y=(int)Math.round(a.getY()+(b.getY()-a.getY())*t);
            if(side<5) {
                c.fill(y-4,y-1,BASALT.get());
                c.put(y,side>3?BRONZE.get():side<1?RUNE.get():BRICK.get());
            } else if(side>5.5) chain(c,(int)(t*len),(int)len,y+24);
        }
        for(int i=0;i<WINGS.length;i++) {
            var at=WINGS[i];
            int dx=x-at.getX(),dz=z-at.getZ();
            if(hex(dx,dz)<=13) {
                c.fill(at.getY()-5,at.getY(),BRICK.get());
                if(hex(dx,dz)==12) c.put(at.getY(),BRONZE.get());
                if(dx==4 && dz==4) flame(c,at.getY()+1);
            }
        }
        for(int rank=10;rank>=1;rank--) {
            var pos=COURT[rank];
            int u=x-pos.getX(),v=z-pos.getZ(),y=pos.getY(),size=rank==1?23:16;
            if(hex(u,v)>size+2) continue;
            tower(c,u,v,y,size,hash(x,rank,z),rank!=1);
            // Keep the central floor clear of viaduct treads and suspended chains.
            if(hex(u,v)<10) c.fill(y+1,y+9,null);
            if(rank==6 && Math.abs(u)<11 && Math.abs(v)<9) {
                c.put(y-3,BASALT.get()); c.put(y-2,GRATE.get()); c.fill(y-1,y,null);
                if(Math.abs(u)>=4 && Math.abs(u)%6<2 && Math.abs(v)%5<2) c.fill(y-1,y+1,BRONZE.get());
                if(v>=7) c.fill(y-1,y,BRICK.get());
            }
            if(rank==2 && u==5 && v==-5) c.put(y+1,PillFurnace.IMMORTAL.get());
            if(rank==1) throne(c,u,v,y);
            if(v==10) {
                if(Math.abs(u)==4) c.fill(y+1,y+9,RUNE.get());
                if(Math.abs(u)<=5) c.fill(y+9,y+10,BRONZE.get());
                if(u==0) c.put(y+1,SEAL.get());
                if(Math.abs(u)==4) flame(c,y+11);
            }
            if(Math.abs(u)==11 && v==6) flame(c,y+1);
        }
        // Flanking needles are visible from the road even at short render distances.
        int dx=Math.abs(x)-28,dz=local-81,r=hex(dx,dz);
        if(r<=9) {
            int y=175-r*3;
            c.fill(32,y,r%3==0?RUNE.get():BASALT.get());
            for(int j=63;j<y-2;j+=22) c.fill(j,j+2,BRONZE.get());
            if(r<=2) c.fill(y+1,184-r*3,CORE.get());
        }
    }
    private static void throne(MuspelheimDimension c,int x,int z,int y) {
        int a=Math.abs(x);
        if(a<=12 && z<=-4 && z>=-19) {
            int tier=Math.min(6,(-z-3)/2);
            c.fill(y+1,y+tier,BRICK.get());
            c.put(y+tier,BRONZE.get());
            if(a<=7 && z<=-10 && z>=-17) {
                c.fill(y+5,y+10,OBSIDIAN.get());
                c.put(y+11,BRONZE.get());
                if(z<=-15 || a>=6) {
                    int top=z<=-15?y+38-2*a+(a%2)*4:y+17;
                    c.fill(y+11,top,a%2==0?RUNE.get():BRONZE.get());
                    c.put(top+1,CORE.get());
                }
            }
            if(a==10 && z==-10) { c.fill(y+3,y+16,RUNE.get()); flame(c,y+17); }
        }
    }
}

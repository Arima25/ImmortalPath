package com.immortalpath;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import java.util.Arrays;
import static com.immortalpath.GhostBloodBlocks.*;

/** A procession north from the fork, across the first wound to the gutted hall. */
final class GhostBloodDimension extends ImmortalShores.Column {
    static final ResourceKey<Level> LEVEL = RealmFork.Shore.GHOST_BLOOD.level;
    private final BlockState[] states;

    GhostBloodDimension(int x, int z) {
        states = column(x,z);
        from = 0;
        to = states.length-1;
        while (to > 0 && states[to].isAir()) to--;
    }

    @Override BlockState at(int y) { return y<0 || y>to ? null : states[y]; }

    private static final SimplexNoise CRAG = new SimplexNoise(new LegacyRandomSource(812));
    private static final SimplexNoise VEIN = new SimplexNoise(new LegacyRandomSource(463));

    private static int local(int n) { return Math.floorMod(n + 56, 112) - 56; }
    private static double wound(int x, int z) {
        // Leave an unbroken lip for the paired abutments. The rest of the gorge winds freely.
        double swing = Mth.clamp((Math.abs(local(x))-5)/14.,0,1);
        return local(z + 23 + (int)(swing*(10*Math.sin(x*.049)+5*Math.sin(x*.12))));
    }

    static int height(int x, int z) {
        int dx = Math.abs(local(x));
        double ridge = CRAG.getValue(x*.024, z*.024), rock = VEIN.getValue(x*.084, z*.084);
        double relief = 10*ridge + 3*rock + 43*Math.pow(Math.max(0, ridge), 3);
        // Keep a view down the processional way, without a height seam at the next valley.
        double road = Mth.clamp((dx-10)/14.,0,1);
        // Thin organ-like spires, with broad sweeps of low ash at their feet.
        relief += 18*Math.pow(Math.max(0, 1-Math.abs(VEIN.getValue(x*.034,z*.034))*2.8),3);
        double chasm = Mth.clamp((13 + 2*rock - Math.abs(wound(x,z))) / 4.0, 0, 1);
        return (int)Math.round(Mth.lerp(chasm, 80 + road*relief, 32 + 5*rock + 5*ridge));
    }

    /** Local columns are also used for height queries, including the bridge deck and roofs. */
    static BlockState[] column(int x, int z) {
        int top = height(x,z);
        BlockState[] a = new BlockState[ImmortalShores.HEIGHT];
        Arrays.fill(a, Blocks.AIR.defaultBlockState());
        a[0] = Blocks.BEDROCK.defaultBlockState();
        Arrays.fill(a, 1, top, STONE.get().defaultBlockState());
        int dx = local(x), dz = local(z), u = Math.abs(dx), v = dz + 45;
        int hash = ImmortalShores.hash(x,0,z);
        double rot = VEIN.getValue(x*.18,z*.18);
        double ash=CRAG.getValue(x*.052,z*.052);
        Block crust = rot > .75 ? TEETH.get() : rot < -.71 ? SLUDGE.get()
                : ash<-.45 ? TURF.get() : ash>.6 ? SHALE.get() : ASH.get();
        Arrays.fill(a,Math.max(2,top-19),top,(ash>-.63 ? SHALE : STONE).get().defaultBlockState());
        a[top] = crust.defaultBlockState();
        if (top < 49) {
            Arrays.fill(a, top+1, Math.max(top+1, 36), SLUDGE.get().defaultBlockState());
            if (top <= 35) a[36] = BLOOD.get().defaultBlockState();
            if ((hash & 15) == 2) a[Math.max(37,top+1)] = CRYSTAL.get().defaultBlockState();
        } else if (top != 80 || u > 9) {
            if (rot < -.78) a[top] = BLOOD.get().defaultBlockState();
            else if ((hash & 127) == 1) a[top] = SNARE.get().defaultBlockState();
            else if ((hash & 127) == 2) a[top] = MAW.get().defaultBlockState();
            else if ((hash & 31)==6 && ash>-.45) {
                a[top+1]=(hash%3==0 ? WICK : hash%3==1 ? TABLET : MOURNER).get().defaultBlockState();
            }
            if (top > 95 && rot > .49) {
                for (int y=top-9; y<=top; y++) a[y] = (y==top-3 ? EYE : BARK).get().defaultBlockState();
            }
        }

        // Each gnarled tree owns a 16-block patch. Branches never depend on chunk generation order.
        int tx = (x & ~15) + 8, tz = (z & ~15) + 8;
        int seed = (int)Mth.getSeed(tx, 1, tz);
        tx += (seed & 3)-2;
        tz += ((seed >> 2) & 3)-2;
        if (Math.abs(local(tx)) > 12 && (seed & 48) != 0) {
            int h = height(tx,tz);
            if (h > 55) tree(a, x-tx, z-tz, h, seed);
        }
        // Two massive hanging trees at the threshold frame the procession.
        if (u>=5 && u<=19 && Math.abs(dz+12)<=7) gallows(a,u-12,dz+12,dx<0);
        if (u<=5 && dz<=-7 && dz>=-39) bridge(a, dx, dz);
        if (Math.max(u,Math.abs(v)) <= 9) hall(a,dx,v, (x-dx)/112 + (z-dz)/112);
        if (u <= 5 && Math.abs(dz) <= 5) {
            int d = Math.max(u, Math.abs(dz));
            a[80] = (d == 5 ? TILE : SHALE).get().defaultBlockState();
            if (u==4 && Math.abs(dz)==4) Arrays.fill(a,81,86,SPINE.get().defaultBlockState());
            if (d<=4) a[86] = TILE.get().defaultBlockState();
            if (u==3 && Math.abs(dz)==3) a[85] = LANTERN.get().defaultBlockState();
        }
        return a;
    }

    private static void bridge(BlockState[] a, int dx, int z) {
        int u = Math.abs(dx), arc = Math.abs(z+23);
        int deck = 80 - (arc < 6 ? 2 : arc < 12 ? 1 : 0);
        // Clear protruding cliff lips so both bridge ends are walkable.
        if (u<=2) Arrays.fill(a,deck+1,deck+6,Blocks.AIR.defaultBlockState());
        if (u<=1) {
            a[deck] = (u==0 ? SPINE : RIB).get().defaultBlockState();
            if (z == -28 && dx == 1) a[deck] = COLLAPSE.get().defaultBlockState();
            if (z == -19 && dx == -1) a[deck] = TEETH.get().defaultBlockState();
        } else if (u==2 && (z==-10 || z==-36)) {
            a[deck]=SHALE.get().defaultBlockState();
            a[deck+1]=MOURNER.get().defaultBlockState();
        } else if (u==2 && z%4==0) {
            Arrays.fill(a,deck-1,deck+1,RIB.get().defaultBlockState());
            a[deck+1]=(z%8==0 ? WICK : TIP).get().defaultBlockState();
        } else if (u==2 && Math.sin(z*.56+dx)>.05) {
            a[deck-1] = TENDRIL.get().defaultBlockState();
            if (z%5==0) a[deck] = EYE.get().defaultBlockState();
        }
        // Ribs hook back in towards the bridge. The two halves never quite meet.
        if (z==-16 || z==-24 || z==-32) {
            int rise=z==-24 ? 9 : 7;
            if (u==2) a[deck-2]=SPINE.get().defaultBlockState();
            if (u==3) {
                Arrays.fill(a,deck-2,deck+1,RIB.get().defaultBlockState());
                a[deck+rise-1]=RIB.get().defaultBlockState();
                a[deck+rise]=TIP.get().defaultBlockState();
                if (dx<0) Arrays.fill(a,deck+rise-4,deck+rise-1,CLOTH.get().defaultBlockState());
            }
            if (u==4) {
                Arrays.fill(a,deck,deck+rise-1,RIB.get().defaultBlockState());
                a[deck+rise-1]=TIP.get().defaultBlockState();
                if ((z==-24)==(dx>0)) a[deck+3]=EYE.get().defaultBlockState();
                else a[deck+2]=BARK.get().defaultBlockState();
            }
            if (u==5) Arrays.fill(a,deck+2,deck+rise-2,TENDRIL.get().defaultBlockState());
        }
        if (z==-23 && u==3 && dx>0) a[deck]=BARK.get().defaultBlockState();
    }

    private static void gallows(BlockState[] a,int x,int z,boolean west) {
        int base=80, top=west ? 18 : 15;
        for (int y=-37;y<=top;y++) {
            int offset=y<=2 ? 0 : y<8 ? -1 : y<13 ? 0 : 1;
            int dist=Math.abs(x-offset)+Math.abs(z);
            if (dist<=(y<1 ? 2 : y<9 ? 1 : 0)) a[base+y]=LOG.get().defaultBlockState();
            if (y>0 && y<14 && Math.abs(x-offset-1.4*Math.sin(y*.66))<.77 && Math.abs(z-1.5*Math.cos(y*.66))<.8)
                a[base+y]=(y==9 ? EYE : TENDRIL).get().defaultBlockState();
        }
        // Long bare boughs hung with burial texts, lamps and shrouds.
        for (int k=1;k<=7;k++) {
            int arm=base+top-9+(k+1)/2;
            if (x==-k && z==0) {
                Arrays.fill(a,arm-1,arm+1,LOG.get().defaultBlockState());
                if (k==5) Arrays.fill(a,arm-7,arm-1,CLOTH.get().defaultBlockState());
                if (k==3 || k==7) {
                    Arrays.fill(a,arm-4,arm-1,Blocks.CHAIN.defaultBlockState());
                    a[arm-5]=(k==7 ? LANTERN.get() : GhostValley.CORPSE.get()).defaultBlockState();
                }
            }
            if (x==k-1 && z==0 || x==1 && Math.abs(z)==k) {
                int y=arm+3+(z<0?1:0);
                Arrays.fill(a,y-1,y+1,LOG.get().defaultBlockState());
                if (k%3==0) Arrays.fill(a,y+1,y+4,BARK.get().defaultBlockState());
                if (k==4) Arrays.fill(a,y-6,y-1,VINE.get().defaultBlockState());
            }
        }
    }

    private static void tree(BlockState[] a, int x, int z, int h, int seed) {
        int sign = (seed & 64)==0 ? -1 : 1;
        int n = 8 + (seed >> 7 & 3);
        for (int y=-5; y<=n+3; y++) {
            int lean = y < 3 ? 0 : y < 7 ? sign : 2*sign;
            int r = Math.abs(x-lean)+Math.abs(z);
            if (r <= (y<4 ? 1 : 0) && y<=n)
                a[h+y] = (y==2 && x==0 && z==1 ? EYE : y%3==1 ? BARK : LOG).get().defaultBlockState();
            else if (r==1 && y>=4 && y<=n && (int)Math.round(Math.cos(y*1.4))==z)
                a[h+y] = TENDRIL.get().defaultBlockState();
        }
        for (int i=-4;i<=4;i++) {
            int b = h+5+Math.abs(i)/2+(i>0 ? 1 : 0);
            if (x==i+sign && z==0 || x==2*sign && z==i) {
                a[b] = LOG.get().defaultBlockState();
                if (Math.abs(i)%2==0) a[b+1] = BARK.get().defaultBlockState();
                if (Math.abs(i)==4) Arrays.fill(a,b-3,b,(i<0 ? MOSS : VINE).get().defaultBlockState());
            }
        }
    }

    private static void hall(BlockState[] a, int x, int z, int ruin) {
        int d = Math.max(Math.abs(x),Math.abs(z));
        if (d<=7) {
            a[80] = SHALE.get().defaultBlockState();
            if (d==7 && Math.abs(x)>2) a[81] = Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState();
        }
        if (x==-3 && z==6 || x==3 && z==5) {
            Arrays.fill(a,77,80,Blocks.AIR.defaultBlockState());
            a[76]=SLUDGE.get().defaultBlockState();
            a[80]=COLLAPSE.get().defaultBlockState();
        }
        if (x==2 && z==6) a[80]=SNARE.get().defaultBlockState();
        if (x==-2 && z==4) a[80]=MAW.get().defaultBlockState();
        if (Math.abs(x)<=1 && z==5) a[81]=WIRE.get().defaultBlockState();
        if (x==0 && z==-1) a[81]=PLATE.get().defaultBlockState();
        if (x==0 && z==-3) {
            a[81]=SPINE.get().defaultBlockState();
            a[82]=EYE.get().defaultBlockState();
        }
        if (Math.abs(x)==1 && z==-2) a[81]=WICK.get().defaultBlockState();
        if (Math.abs(x)==3 && z==-3) a[81]=MOURNER.get().defaultBlockState();
        for (int tier=0; tier<3; tier++) {
            int w=5-tier, y=81+tier*6, eave=w+2;
            if (tier>0 && x+z+Math.floorMod(ruin,4)>8-3*tier) continue;
            if (d==w && (Math.min(Math.abs(x),Math.abs(z))==w || Math.abs(x)==2))
                Arrays.fill(a,y,y+5,POST.get().defaultBlockState());
            if (d==w && z==-w && x%2==0) Arrays.fill(a,y+1,y+4,TABLET.get().defaultBlockState());
            if (d==w && Math.abs(x)==w-1 && z==w) a[y+3]=LANTERN.get().defaultBlockState();
            if (d<=eave) {
                int curve = d==eave && Math.min(Math.abs(x),Math.abs(z))>=w+1 ? 1 : 0;
                int roof = y+4+curve+Math.min(3,(eave-d)/2);
                a[roof]=TILE.get().defaultBlockState();
                if (d==eave) a[roof+1]=Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState();
                if (d<w) a[y+5]=POST.get().defaultBlockState();
                if (curve>0) {
                    a[roof+1]=TIP.get().defaultBlockState();
                    Arrays.fill(a,roof-3,roof,CLOTH.get().defaultBlockState());
                    a[roof-4]=LANTERN.get().defaultBlockState();
                } else if (z==eave && Math.abs(x)==w-1) {
                    Arrays.fill(a,roof-2,roof,CLOTH.get().defaultBlockState());
                    a[roof-3]=FLAG.get().defaultBlockState();
                }
            }
        }
        if (d==0) {
            Arrays.fill(a,100,104,SPINE.get().defaultBlockState());
            a[104]=TIP.get().defaultBlockState();
        }
        // A spiral rooted through the west colonnade, breaking the roof in three places.
        for (int y=0;y<21;y++) {
            int cx = -5+y/6, cz=3-y/7;
            if (Math.abs(x-cx)+Math.abs(z-cz)<= (y<10?1:0)) a[81+y]=BARK.get().defaultBlockState();
            int r = y<12 ? 2 : 1;
            if (Math.abs(x-cx-r*Math.sin(y*.52))<.88 && Math.abs(z-cz-r*Math.cos(y*.52))<.88)
                a[81+y]=(y%6==0 ? EYE : TENDRIL).get().defaultBlockState();
        }
    }

}

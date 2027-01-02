package com.immortalpath;

import java.util.Arrays;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Pure global-coordinate sections. Never request a neighbouring chunk during generation. */
abstract class ShoreColumn extends ImmortalShores.Column {
    private final BlockState[] states=new BlockState[256];
    @Override BlockState at(int y) { return y<0 || y>=256?null:states[y]; }
    void fill(int lo,int hi,Block b) {
        if(hi<lo) return;
        from=Math.min(from,lo);
        to=Math.max(to,hi);
        Arrays.fill(states,lo,hi+1,b==null?null:b.defaultBlockState());
    }
    void cherry(int lo,int hi){
        for(int y=lo;y<=hi;y++){
            put(y,net.minecraft.world.level.block.Blocks.CHERRY_LEAVES);
            states[y]=states[y].setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true);
        }
    }
    void put(int y,Block b) { fill(y,y,b); }
    static int wrap(int x,int span) { return Math.floorMod(x+span/2,span)-span/2; }
}

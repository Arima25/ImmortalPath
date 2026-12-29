package com.immortalpath;

import net.minecraft.core.BlockPos;

/** A sect master who waits in his court's arena until he is challenged. */
public interface CourtMaster {
    /** Takes his place in the court whose heart is here. */
    void enthrone(BlockPos heart);
}

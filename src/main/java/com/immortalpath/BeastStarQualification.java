package com.immortalpath;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import static com.immortalpath.RealmFork.Shore.BEAST_STAR;

final class BeastStarQualification {
    enum Band { YOUNG, HUNTER, ELDER }

    // The outer marsh occupies ~10% of a basin. Deep ridges and rings occupy ~21%.
    // Conditional weights keep the smallest and largest tiers out of the starting forest.
    static Band band(int x,int z,int roll) {
        var zone=BeastStarDimension.zone(x,z);
        if (zone==BeastStarDimension.Zone.SWAMP && BeastStarDimension.river(x,z)>30 && roll<9) return Band.YOUNG;
        if (zone==BeastStarDimension.Zone.APEX_GROUNDS ||
                zone==BeastStarDimension.Zone.RIDGES && BeastStarDimension.ridge(x,z)<35 && roll<4) return Band.ELDER;
        return Band.HUNTER;
    }

    static boolean here(Player p) { return p.level().dimension()==BEAST_STAR.level; }
    static void arrive(Player p) {
        var c=Cultivation.of(p);
        if (c.realm()==RealmTier.QI_CONDENSATION)
            p.displayClientMessage(Component.translatable("star.immortalpath.warning").withColor(0xff6842),false);
        if (RealmFork.resonates(p,BEAST_STAR) && c.body.blessedUntil==0) {
            c.body.blessedUntil=p.level().getGameTime()+24000;
            p.displayClientMessage(Component.translatable("star.immortalpath.blessed").withColor(0xffd771),false);
            Network.sync(p);
        }
    }
    static boolean blessed(Player p) {
        return here(p) && Cultivation.of(p).body.blessedUntil>p.level().getGameTime();
    }
}

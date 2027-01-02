package com.immortalpath;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Knowledge of the furnace: it grows by refining pills and poisons, on the same steep curve as weapon mastery. */
public class Alchemy {
    public static int level(Cultivation c) {
        return Mastery.levelFor(c.alchemyXp);
    }

    /** What one refining teaches; 0 for anything that is not alchemy. */
    public static int worth(ItemStack made) {
        if (made.is(MuspelheimBlocks.PILL.get())) return 15;
        if (made.getItem() instanceof BodyRefinement.Dose d && d.refined) return 8;
        if (made.is(Wild.QI_PILL.get())) return 5;
        if (made.is(Wild.MENDING_PILL.get())) return 4;
        if (made.is(Wild.VENOM_PASTE.get())) return 4;
        if (made.is(Wild.ANTIDOTE_PILL.get())) return 7;
        if (made.is(Wild.MARROW_PILL.get())) return 12;
        if (made.is(HeartDemon.CLEAR_HEART_PILL.get())) return 8;
        if (made.is(MortalWares.BONE_PILL.get())) return 10;
        if (made.is(MortalWares.SWIFT_PILL.get()) || made.is(MortalWares.EMBER_PILL.get())) return 9;
        if (made.is(MortalWares.LOTUS_DEW.get())) return 4;
        if (made.is(Shipwright.PLATE.get())) return 3;
        if (made.is(FoundationTrial.PILL.get())) return 25;
        return 0;
    }

    public static void addXp(Player player, int amount) {
        Cultivation c = Cultivation.of(player);
        int before = level(c);
        c.alchemyXp = Math.min(Mastery.xpFor(Mastery.MAX_MASTERY), c.alchemyXp + amount);
        if (level(c) > before) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.alchemy", level(c)), false);
            Progression.grew(player, Progression.BREWED, 0);
        }
        if (player instanceof ServerPlayer) Network.sync(player);
    }

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity().level().isClientSide) return;
        int worth = worth(event.getCrafting());
        if (worth <= 0) return;
        int bonus = 0;
        for (int i = 0; i < event.getInventory().getContainerSize(); i++) {
            if (SpiritHerb.isPure(event.getInventory().getItem(i))) {
                bonus = 3;
                if (event.getCrafting().getItem() instanceof Wild.PillItem) PillFurnace.purify(event.getCrafting());
                break;
            }
        }
        addXp(event.getEntity(), bonus + worth * Math.max(1, event.getCrafting().getCount()));
    }
}

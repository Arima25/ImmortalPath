package com.immortalpath;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Progress shown in the game's own advancement screen. The pages are written by gen_assets.py with a criterion
 * that never fires by itself; they are granted here from what the player's saved progress says, so an older save
 * is given everything it has already earned.
 */
public class Achievements {
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) update(player);
    }

    static void update(ServerPlayer player) {
        Cultivation c = Cultivation.of(player);
        give(player, "root", true);
        give(player, "bottleneck", Progression.bottlenecked(c) || c.rank() > 0);
        give(player, "three_flowers", c.rank() >= RealmTier.THREE_FLOWERS.ordinal());
        give(player, "five_energies", c.rank() >= RealmTier.FIVE_ENERGIES.ordinal());
        give(player, "pinnacle", c.rank() >= RealmTier.PINNACLE.ordinal());
        give(player, "qi_condensation", c.awakened);

        int mastery = 0;
        for (Mastery.Weapon weapon : Mastery.Weapon.values()) mastery = Math.max(mastery, Mastery.level(c, weapon));
        give(player, "mastery_3", mastery >= Mastery.SWIFT);
        give(player, "weapon_trial", c.trials != 0);
        give(player, "mastery_7", mastery >= Mastery.FINISHER);
        give(player, "mastery_10", mastery >= Mastery.GLOW);
        give(player, "alchemy_1", Alchemy.level(c) >= 1);
        give(player, "alchemy_5", Alchemy.level(c) >= Progression.PINNACLE_ALCHEMY);

        int talents = 0;
        for (int row = 0; row < Talents.ROWS; row++) if (Talents.taken(c, row) != null) talents++;
        give(player, "talent", talents > 0);
        give(player, "all_talents", talents == Talents.ROWS);
        give(player, "art", c.learned != 0);
        give(player, "sect_victory", c.sectWins > 0);
        give(player, "great_master", c.masters != 0);
        give(player, "regression", c.regressions > 0);
    }

    static boolean has(ServerPlayer player, String name) {
        AdvancementHolder page = page(player, name);
        return page != null && player.getAdvancements().getOrStartProgress(page).isDone();
    }

    private static AdvancementHolder page(ServerPlayer player, String name) {
        return player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name));
    }

    private static void give(ServerPlayer player, String name, boolean earned) {
        if (earned && !has(player, name) && page(player, name) != null) player.getAdvancements().award(page(player, name), "done");
    }
}

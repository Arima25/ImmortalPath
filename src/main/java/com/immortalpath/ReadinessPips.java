package com.immortalpath;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What is active or armed on a player right now. Everything read here is already synced to the player's own client,
 * so {@link CultivationHudOverlay} draws from it directly.
 */
public class ReadinessPips {
    public enum Kind { SUBSTITUTE, CONCEALMENT, BLADE, BONE_PILL, CLEAR_HEART, SWIFT_BREATH }

    /**
     * @param ticks time left, or 0 where time does not measure it
     * @param count hits left, or -1
     * @param spent share already used up where it is known, or -1 to be worked out from {@code ticks}
     * @param dim   recharging rather than ready
     */
    public record Pip(Kind kind, long ticks, int count, float spent, boolean dim) {}

    public static List<Pip> of(Player player, Cultivation c, long now) {
        List<Pip> pips = new ArrayList<>();
        ItemStack paper = Talismans.paperMan(player);
        if (!paper.isEmpty()) {
            float cooling = player.getCooldowns().getCooldownPercent(paper.getItem(), 0);
            pips.add(new Pip(Kind.SUBSTITUTE, 0, -1, cooling, cooling > 0));
        }
        effect(pips, player, MortalWares.CONCEALED, Kind.CONCEALMENT);
        ItemStack weapon = player.getMainHandItem();
        int hits = MortalWares.honedHits(weapon);
        long left = MortalWares.honedUntil(weapon) - now;
        if (hits > 0 && left > 0) {
            pips.add(new Pip(Kind.BLADE, left, hits, 1 - Math.min(1f, hits / (float) MortalWares.HONED_HITS), false));
        }
        effect(pips, player, MortalWares.BONE_REFINED, Kind.BONE_PILL);
        if (c.social.clearUntil > now) pips.add(new Pip(Kind.CLEAR_HEART, c.social.clearUntil - now, -1, -1, false));
        effect(pips, player, MortalWares.SWIFT_BREATH, Kind.SWIFT_BREATH);
        return pips;
    }

    private static void effect(List<Pip> pips, Player player, Holder<MobEffect> effect, Kind kind) {
        MobEffectInstance active = player.getEffect(effect);
        if (active != null) pips.add(new Pip(kind, active.getDuration(), -1, -1, false));
    }
}

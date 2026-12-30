package com.immortalpath;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Weapon arts grow with use, each level costing more: every one adds damage with that weapon. */
public class Mastery {
    public enum Weapon { SWORD, SPEAR, BOW, FAN, UMBRELLA, NONE }

    public static final int MAX_MASTERY = 10;
    /** The level that must be earned in a {@link WeaponTrial}. */
    public static final int TRIAL_LEVEL = 5;
    /** Total experience each level asks for; every step costs about 1.6 times the one before. */
    private static final int[] XP = {0, 25, 65, 130, 235, 405, 675, 1105, 1795, 2895, 4655};
    public static final float BONUS_PER_LEVEL = 0.05f;

    public static Weapon weapon(ItemStack stack) {
        if (stack.getItem() instanceof Arsenal.Armament armament) return armament.kind();
        if (stack.getItem() instanceof Wild.SpearItem) return Weapon.SPEAR;
        if (stack.getItem() instanceof BowItem) return Weapon.BOW;
        if (stack.is(ItemTags.SWORDS)) return Weapon.SWORD;
        return Weapon.NONE;
    }

    public static int xp(Cultivation c, Weapon weapon) {
        return switch (weapon) {
            case SWORD -> c.swordXp;
            case SPEAR -> c.spearXp;
            case BOW -> c.bowXp;
            case FAN, UMBRELLA -> c.exoticXp; // the unusual weapons share one mastery
            case NONE -> 0;
        };
    }

    public static int xpFor(int level) {
        return XP[level];
    }

    /** The level that much experience is worth, before any trial. */
    public static int levelFor(int xp) {
        int level = 0;
        while (level < MAX_MASTERY && xp >= XP[level + 1]) level++;
        return level;
    }

    public static boolean passedTrial(Cultivation c, Weapon weapon) {
        return (c.trials & (1 << weapon.ordinal())) != 0 || weapon == Weapon.UMBRELLA && passedTrial(c, Weapon.FAN);
    }

    /** The art has learned all it can without being proven. */
    public static boolean awaitsTrial(Cultivation c, Weapon weapon) {
        return weapon != Weapon.NONE && !passedTrial(c, weapon) && xp(c, weapon) >= XP[TRIAL_LEVEL];
    }

    public static int level(Cultivation c, Weapon weapon) {
        int level = levelFor(xp(c, weapon));
        return passedTrial(c, weapon) ? level : Math.min(level, TRIAL_LEVEL - 1);
    }

    static void passTrial(Player player, Weapon weapon) {
        // fans and umbrellas are one art
        Weapon art = weapon == Weapon.UMBRELLA ? Weapon.FAN : weapon;
        Cultivation c = Cultivation.of(player);
        c.trials |= 1 << art.ordinal();
        player.displayClientMessage(Component.translatable("msg.immortalpath.trial_passed",
                name(art), level(c, art)), false);
        if (player instanceof ServerPlayer) Network.sync(player);
    }

    private static Component name(Weapon weapon) {
        return Component.translatable("weapon.immortalpath." + weapon.name().toLowerCase(java.util.Locale.ROOT));
    }

    public static void addXp(Player player, Weapon weapon, int amount) {
        if (weapon == Weapon.NONE) return;
        Cultivation c = Cultivation.of(player);
        int before = level(c, weapon);
        boolean waiting = awaitsTrial(c, weapon);
        int cap = XP[passedTrial(c, weapon) ? MAX_MASTERY : TRIAL_LEVEL];
        switch (weapon) {
            case SWORD -> c.swordXp = Math.min(cap, c.swordXp + amount);
            case SPEAR -> c.spearXp = Math.min(cap, c.spearXp + amount);
            case BOW -> c.bowXp = Math.min(cap, c.bowXp + amount);
            case FAN, UMBRELLA -> c.exoticXp = Math.min(cap, c.exoticXp + amount);
            case NONE -> { }
        }
        int after = level(c, weapon);
        if (after > before) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.mastery", name(weapon), after), false);
        }
        if (!waiting && awaitsTrial(c, weapon)) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.trial_ready", name(weapon)), false);
        }
        if (player instanceof ServerPlayer) Network.sync(player);
    }

    /** The weapon behind a hit: an arrow counts as the bow, a direct blow as whatever is in hand. */
    static Weapon used(Player player, net.minecraft.world.damagesource.DamageSource source) {
        if (source.getDirectEntity() instanceof AbstractArrow) return Weapon.BOW;
        if (source.getDirectEntity() != player) return Weapon.NONE;
        Weapon held = weapon(player.getMainHandItem());
        return held == Weapon.BOW ? Weapon.NONE : held;
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        Weapon weapon = used(player, event.getSource());
        if (weapon == Weapon.NONE) return;
        Cultivation c = Cultivation.of(player);
        event.setAmount(event.getAmount() * (1 + BONUS_PER_LEVEL * level(c, weapon)));
        if (c.venom > 0) {
            c.venom--;
            event.getEntity().addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), player);
        }
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        LivingEntity dead = event.getEntity();
        if (dead != player) addXp(player, used(player, event.getSource()), Math.max(1, (int) dead.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH) / 5));
    }

    /** Hunting Star: the arrow loosed while the art is primed flies with heaven's weight. */
    @SubscribeEvent
    public static void onArrow(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof Player player)) return;
        Cultivation c = Cultivation.of(player);
        if (event.getLevel().getGameTime() >= c.starUntil) return;
        c.starUntil = 0;
        arrow.setBaseDamage(arrow.getBaseDamage() * 2.5);
        arrow.setCritArrow(true);
        arrow.setGlowingTag(true);
    }
}

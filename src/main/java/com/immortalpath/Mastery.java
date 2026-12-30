package com.immortalpath;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

/** Weapon arts grow with use, each level costing more: every one adds damage with that weapon. */
public class Mastery {
    public enum Weapon { SWORD, SPEAR, BOW, FAN, UMBRELLA, NONE }

    public static final int MAX_MASTERY = 10;
    /** The level that must be earned in a {@link WeaponTrial}. */
    public static final int TRIAL_LEVEL = 5;
    /** Total experience each level asks for; every step costs about 1.6 times the one before. */
    private static final int[] XP = {0, 25, 65, 130, 235, 405, 675, 1105, 1795, 2895, 4655};
    public static final float BONUS_PER_LEVEL = 0.05f;
    /** Milestones: quicker swings, then a heavier third blow, then a weapon that glows. */
    public static final int SWIFT = 3, FINISHER = 7, GLOW = 10;
    private static final ResourceLocation QUICK = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "mastery_speed");
    private static final int[] COLOURS = {0xE8F0FF, 0xF06040, 0xFFC850, 0x60D870, 0x60D870};

    /** Blows landed in a row, for the finisher. Not saved. */
    private static final class Run {
        int blows;
        long last;
    }

    private static final java.util.Map<java.util.UUID, Run> RUNS = new java.util.HashMap<>();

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
        Progression.grew(player, Progression.MASTERED, art.ordinal());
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
        for (int mark : new int[]{SWIFT, FINISHER, GLOW}) {
            if (before < mark && after >= mark) {
                player.displayClientMessage(Component.translatable("msg.immortalpath.milestone_" + mark, name(weapon)), false);
            }
        }
        if (after > before) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.mastery", name(weapon), after,
                    Math.round(BONUS_PER_LEVEL * after * 100)), false);
            Progression.grew(player, Progression.MASTERED, weapon.ordinal());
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
        if (level(c, weapon) >= FINISHER && third(player)) {
            event.setAmount(event.getAmount() * 1.5f);
            if (player.level() instanceof ServerLevel server) {
                LivingEntity hit = event.getEntity();
                server.sendParticles(colour(weapon, 1.6f), hit.getX(), hit.getY(0.6), hit.getZ(), 24, 0.4, 0.4, 0.4, 0);
                server.playSound(null, hit.getX(), hit.getY(), hit.getZ(), SoundEvents.PLAYER_ATTACK_CRIT,
                        SoundSource.PLAYERS, 1f, 0.7f);
            }
        }
        if (c.venom > 0) {
            c.venom--;
            event.getEntity().addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), player);
        }
    }

    /** Counts blows landed within three seconds of each other, one a tick; true on every third. */
    private static boolean third(Player player) {
        long now = player.level().getGameTime();
        Run run = RUNS.computeIfAbsent(player.getUUID(), id -> new Run());
        if (run.blows > 0 && now == run.last) return false;
        run.blows = now - run.last <= 60 ? run.blows + 1 : 1;
        run.last = now;
        if (run.blows < 3) return false;
        run.blows = 0;
        return true;
    }

    private static DustParticleOptions colour(Weapon weapon, float size) {
        int rgb = COLOURS[weapon.ordinal()];
        return new DustParticleOptions(new Vector3f((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f), size);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0) return;
        Weapon weapon = weapon(player.getMainHandItem());
        int level = weapon == Weapon.NONE ? 0 : level(Cultivation.of(player), weapon);
        AttributeInstance speed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (speed != null) {
            if (level >= SWIFT && !speed.hasModifier(QUICK)) {
                speed.addTransientModifier(new AttributeModifier(QUICK, 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            } else if (level < SWIFT) {
                speed.removeModifier(QUICK);
            }
        }
        if (level >= GLOW && !player.isInvisible()) {
            // a mote or two about the blade, low and to the side, clear of the eyes
            Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot()), right = new Vec3(-ahead.z, 0, ahead.x);
            Vec3 at = player.position().add(ahead.scale(0.6)).add(right.scale(0.55)).add(0, 0.9, 0);
            player.serverLevel().sendParticles(colour(weapon, 0.7f), at.x, at.y, at.z, 2, 0.12, 0.2, 0.12, 0);
        }
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        LivingEntity dead = event.getEntity();
        if (dead != player) addXp(player, used(player, event.getSource()), Math.max(1, (int) dead.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH) / 5));
    }

    /** A practised archer's arrows leave the string harder. */
    @SubscribeEvent
    public static void onArrow(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof Player player)) return;
        if (arrow.tickCount == 0 && level(Cultivation.of(player), Weapon.BOW) >= SWIFT) {
            arrow.setDeltaMovement(arrow.getDeltaMovement().scale(1.1));
        }
        Cultivation c = Cultivation.of(player);
        if (event.getLevel().getGameTime() >= c.starUntil) return;
        c.starUntil = 0;
        arrow.setBaseDamage(arrow.getBaseDamage() * 2.5);
        arrow.setCritArrow(true);
        arrow.setGlowingTag(true);
    }
}

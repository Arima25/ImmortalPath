package com.immortalpath;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * The door to weapon mastery {@link Mastery#TRIAL_LEVEL}: bring down an elite with that weapon and nothing else.
 * The trial opens with the first blow on an unhurt elite and breaks if another item is taken up, another art is
 * cast or anything else wounds the foe.
 */
public class WeaponTrial {
    /** Elites from outside the mod; the mod's own mini bosses and elders count by their threat rank. */
    public static final TagKey<EntityType<?>> ELITES = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "trial_elite"));
    private static final double LEASH = 48;

    private record Trial(LivingEntity elite, Mastery.Weapon weapon, int slot, Item item, Item other, int count) {}

    private static final Map<UUID, Trial> TRIALS = new HashMap<>();

    public static boolean elite(LivingEntity entity) {
        if (entity.getType().is(ELITES)) return true;
        Threat.Entry entry = Threat.of(entity);
        return entry != null && entry.rank() != Threat.Rank.COMMON;
    }

    public static boolean active(Player player) {
        return TRIALS.containsKey(player.getUUID());
    }

    private static boolean holding(Player player, Trial trial) {
        ItemStack other = player.getOffhandItem();
        // nothing drawn, raised or swallowed from the other hand either
        return player.getInventory().selected == trial.slot() && player.getMainHandItem().is(trial.item())
                && other.is(trial.other()) && other.getCount() == trial.count()
                && !(player.isUsingItem() && player.getUsedItemHand() == InteractionHand.OFF_HAND);
    }

    private static void say(Player player, String why) {
        player.displayClientMessage(Component.translatable("msg.immortalpath.trial_broken",
                Component.translatable("msg.immortalpath.trial_" + why)), false);
    }

    private static void broke(Player player, String why) {
        if (TRIALS.remove(player.getUUID()) != null) say(player, why);
    }

    /** Any art but the weapon's own, and the lightness step, is something other than the weapon. */
    static void cast(Player player, Skills.Skill skill) {
        Trial trial = TRIALS.get(player.getUUID());
        if (trial != null && skill != Skills.Skill.VOID_STEP && skill != Skills.artOf(trial.weapon())) broke(player, "art");
    }

    /** Whether this wound came from the trial weapon: a blow, its shot, its art, or what its edge leaves behind. */
    private static boolean fromWeapon(UUID challenger, LivingEntity elite, DamageSource source) {
        if (source.getEntity() != null) {
            return source.getEntity() == elite || source.getEntity().getUUID().equals(challenger);
        }
        if (source.is(DamageTypes.ON_FIRE)) return true;
        return source.is(DamageTypes.MAGIC) && (elite.hasEffect(Arsenal.BLEEDING) || elite.hasEffect(MobEffects.POISON));
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;
        // someone else's hand on a foe under trial ends it
        for (Iterator<Map.Entry<UUID, Trial>> i = TRIALS.entrySet().iterator(); i.hasNext(); ) {
            var entry = i.next();
            if (entry.getValue().elite() != target || fromWeapon(entry.getKey(), target, event.getSource())) continue;
            i.remove();
            Player challenger = target.level().getPlayerByUUID(entry.getKey());
            if (challenger != null) say(challenger, "outside");
        }
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        Trial trial = TRIALS.get(player.getUUID());
        if (trial != null && !holding(player, trial)) {
            broke(player, "switched");
            return;
        }
        begin(player, target, event.getSource());
    }

    private static void begin(Player player, LivingEntity target, DamageSource source) {
        if (target == player || !elite(target) || target.getHealth() < target.getMaxHealth()) return;
        Trial running = TRIALS.get(player.getUUID());
        if (running != null && running.elite() == target) return;
        Mastery.Weapon weapon = Mastery.used(player, source);
        if (weapon == Mastery.Weapon.NONE || weapon != Mastery.weapon(player.getMainHandItem())
                || !Mastery.awaitsTrial(Cultivation.of(player), weapon)) return;
        TRIALS.put(player.getUUID(), new Trial(target, weapon, player.getInventory().selected,
                player.getMainHandItem().getItem(), player.getOffhandItem().getItem(), player.getOffhandItem().getCount()));
        player.displayClientMessage(Component.translatable("msg.immortalpath.trial_begun", target.getDisplayName()), false);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        Trial trial = TRIALS.get(player.getUUID());
        if (trial == null) return;
        if (!holding(player, trial)) broke(player, "switched");
        else if (trial.elite().isRemoved() || trial.elite().level() != player.level()
                || trial.elite().distanceToSqr(player) > LEASH * LEASH) broke(player, "fled");
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide) return;
        if (dead instanceof Player player) broke(player, "fled");
        for (Iterator<Map.Entry<UUID, Trial>> i = TRIALS.entrySet().iterator(); i.hasNext(); ) {
            var entry = i.next();
            Trial trial = entry.getValue();
            if (trial.elite() != dead) continue;
            i.remove();
            Player player = event.getSource().getEntity() instanceof Player killer && killer.getUUID().equals(entry.getKey())
                    ? killer : dead.level().getPlayerByUUID(entry.getKey());
            if (player == null || !holding(player, trial) || !fromWeapon(entry.getKey(), dead, event.getSource())) continue;
            Mastery.passTrial(player, trial.weapon());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) TRIALS.remove(player.getUUID());
    }
}

package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The two answers to a blow that would otherwise kill. A roll passes through anything for an instant; a parry,
 * a tap of the parry key with a weapon just before the blow lands, turns it aside and unbalances the attacker.
 * Some attacks cannot be parried and can only be avoided. The key is the mod's own (right mouse by default), so
 * it does not depend on what right-click does, or on Epic Fight's guard.
 */
public class Guard {
    public static final int IFRAMES = 8, ROLL_EVERY = 14, PARRY = 10, PARRY_EVERY = 16, ROLL_COST = 10;

    private static final class State {
        long rolled = Long.MIN_VALUE / 2, parried = Long.MIN_VALUE / 2, parryFrom;
        boolean learned;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static boolean unparryable;

    private static State state(Player player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new State());
    }

    /** Deals damage that no parry answers. */
    static void unblockable(Runnable strike) {
        boolean before = unparryable;
        unparryable = true;
        try {
            strike.run();
        } finally {
            unparryable = before;
        }
    }

    static boolean rolledWithin(Player player, int ticks) {
        State state = STATES.get(player.getUUID());
        return state != null && player.level().getGameTime() - state.rolled < ticks;
    }

    /** Inside the roll's instant of safety. */
    static boolean evading(Player player) {
        return rolledWithin(player, IFRAMES);
    }

    static boolean parriedWithin(Player player, int ticks) {
        State state = STATES.get(player.getUUID());
        return state != null && player.level().getGameTime() - state.parried < ticks;
    }

    public static boolean roll(Player player) {
        State state = state(player);
        long now = player.level().getGameTime();
        Cultivation c = Cultivation.of(player);
        if (!player.isAlive() || player.isPassenger() || now - state.rolled < ROLL_EVERY || c.energy < ROLL_COST) return false;
        c.energy -= ROLL_COST;
        state.rolled = now;
        state.learned = false;
        if (player.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 8, 0.3, 0.05, 0.3, 0.02);
            server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 0.5f, 1.6f);
        }
        Network.sync(player);
        return true;
    }

    static void stagger(Player player, int ticks) {
        State s = state(player);
        s.parried = Long.MIN_VALUE / 2;
        s.parryFrom = Math.max(s.parryFrom, player.level().getGameTime() + ticks);
    }

    public static boolean canParry(ItemStack weapon) {
        if (weapon.getItem() instanceof SwordItem || weapon.getItem() instanceof AxeItem
                || weapon.getItem() instanceof TridentItem) return true;
        Mastery.Weapon kind = Mastery.weapon(weapon);
        return kind != Mastery.Weapon.NONE && kind != Mastery.Weapon.BOW;
    }

    /** Opens the parry window. Tapping again too soon does nothing, so it cannot simply be spammed. */
    public static boolean parry(Player player) {
        State state = state(player);
        long now = player.level().getGameTime();
        if (!canParry(player.getMainHandItem()) || now < state.parryFrom) return false;
        state.parried = now;
        state.parryFrom = now + PARRY_EVERY - (TeaDao.has(player, TeaDao.Tea.STILLWATER) ? 4 : 0);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(),
                SoundSource.PLAYERS, 0.6f, 1.6f);
        // Epic Fight draws the body its own way, so the press has to show somewhere else
        if (player.level() instanceof ServerLevel server) {
            Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
            Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
            for (int i = -3; i <= 3; i++) {
                Vec3 at = player.position().add(ahead.scale(1.3 - Math.abs(i) * 0.08)).add(side.scale(i * 0.18));
                server.sendParticles(ParticleTypes.CRIT, at.x, player.getEyeY() - 0.35, at.z, 1, 0, 0, 0, 0);
            }
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        State state = STATES.get(player.getUUID());
        if (state == null) return;
        long now = player.level().getGameTime();
        var direct = event.getSource().getDirectEntity();
        if (direct == null) return; // hunger, poison and fire are not blows
        if (now - state.rolled < IFRAMES) {
            event.setCanceled(true);
            if (!state.learned && !SparringPost.isPost(direct)) Progression.insight(player, 3);
            state.learned = true;
            return;
        }
        int window = (player.hasEffect(MortalWares.STEADY_HAND) ? PARRY + 3 : PARRY)
                + DaoPath.parryBonus(Cultivation.of(player)) + (TeaDao.has(player, TeaDao.Tea.STILLWATER) ? 2 : 0);
        if (unparryable || now - state.parried >= window ||!(direct instanceof LivingEntity || direct instanceof Projectile)) return;
        // the blade has to be between the blow and the body
        Vec3 to = direct.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        if (to.dot(Vec3.directionFromRotation(0, player.getYRot())) < 0.2) return;
        event.setCanceled(true);
        state.parryFrom = now;
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            Moves.parried(attacker);
            if (attacker instanceof MuspelheimEntities.Fireborn kin) kin.deflect();
            Cultivation.of(player).body.counter = 30;
            if (attacker instanceof BeastStarEntities.Beast beast) beast.parried();
            // turned aside, a thing of the void catches fire from within
            if (attacker instanceof VoidCreatures.Lifeform form) form.ignite(player);
        }
        if (!SparringPost.isPost(direct)) Progression.insight(player, 4);
        Talents.parried(player);
        ImmortalSounds.PARRY.play(player);
        if (player.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX() + to.x, player.getEyeY() - 0.4,
                    player.getZ() + to.z, 16, 0.15, 0.15, 0.15, 0.4);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        STATES.clear();
    }

    /** Client to server: I am rolling. */
    public record Roll() implements CustomPacketPayload {
        public static final Type<Roll> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "roll"));
        public static final StreamCodec<ByteBuf, Roll> CODEC = StreamCodec.unit(new Roll());

        @Override
        public boolean equals(Object other) {
            return other instanceof Roll;
        }

        @Override
        public int hashCode() {
            return 1;
        }

        @Override
        public Type<Roll> type() {
            return TYPE;
        }
    }

    /** Client to server: I pressed parry. */
    public record Parry() implements CustomPacketPayload {
        public static final Type<Parry> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "parry"));
        public static final StreamCodec<ByteBuf, Parry> CODEC = StreamCodec.unit(new Parry());

        @Override
        public boolean equals(Object other) {
            return other instanceof Parry;
        }

        @Override
        public int hashCode() {
            return 2;
        }

        @Override
        public Type<Parry> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToServer(Parry.TYPE, Parry.CODEC, (payload, context) -> parry(context.player()));
        registrar.playToServer(Roll.TYPE, Roll.CODEC, (payload, context) -> roll(context.player()));
    }
}

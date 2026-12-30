package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Hunting Star, the bow art: it is drawn first, and the next arrow loosed carries it. */
public class HuntingStar {
    /** How long the art waits on the string. */
    public static final int PRIME_TICKS = 600;
    private static final double POWER = 3, SEEN = 96;
    private static final String STAR = "ip_star", BURST = "ip_star_burst";

    /** A star leaves the string: which arrow to follow, where it was loosed and which way. */
    public record Loosed(int arrow, double x, double y, double z, float dx, float dy, float dz)
            implements CustomPacketPayload {
        public static final Type<Loosed> TYPE = Tribulation.type("star_loosed");
        public static final StreamCodec<ByteBuf, Loosed> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeInt(s.arrow);
            buf.writeDouble(s.x);
            buf.writeDouble(s.y);
            buf.writeDouble(s.z);
            buf.writeFloat(s.dx);
            buf.writeFloat(s.dy);
            buf.writeFloat(s.dz);
        }, buf -> new Loosed(buf.readInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                buf.readFloat(), buf.readFloat()));

        @Override
        public Type<Loosed> type() {
            return TYPE;
        }
    }

    /** The star strikes. */
    public record Struck(double x, double y, double z) implements CustomPacketPayload {
        public static final Type<Struck> TYPE = Tribulation.type("star_struck");
        public static final StreamCodec<ByteBuf, Struck> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeDouble(s.x);
            buf.writeDouble(s.y);
            buf.writeDouble(s.z);
        }, buf -> new Struck(buf.readDouble(), buf.readDouble(), buf.readDouble()));

        @Override
        public Type<Struck> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Loosed.TYPE, Loosed.CODEC, (payload, context) -> HuntingStarClient.loosed(payload));
        registrar.playToClient(Struck.TYPE, Struck.CODEC, (payload, context) -> HuntingStarClient.struck(payload));
    }

    static void prime(Player player) {
        Cultivation.of(player).starUntil = player.level().getGameTime() + PRIME_TICKS;
        Progression.tell(player, "star_primed");
        player.level().playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_LOADING_END.value(),
                SoundSource.PLAYERS, 1f, 0.7f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS,
                0.8f, 1.8f);
    }

    static boolean primed(Player player) {
        return player.level().getGameTime() < Cultivation.of(player).starUntil;
    }

    static boolean carries(AbstractArrow arrow) {
        return arrow.getPersistentData().getBoolean(STAR);
    }

    @SubscribeEvent
    public static void onLoose(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk()
                || !(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof Player player) || !primed(player)) return;
        // only a shot from a bow: thrown blades and tridents are arrows too, to the game
        ItemStack from = arrow.getWeaponItem();
        if (from == null || Mastery.weapon(from) != Mastery.Weapon.BOW) return;
        Cultivation.of(player).starUntil = 0;
        arrow.getPersistentData().putBoolean(STAR, true);
        arrow.setBaseDamage(arrow.getBaseDamage() * POWER);
        arrow.setCritArrow(true);
        arrow.setGlowingTag(true);
        Vec3 way = arrow.getDeltaMovement().normalize(), at = arrow.position();
        send((ServerLevel) event.getLevel(), at, new Loosed(arrow.getId(), at.x, at.y, at.z, (float) way.x,
                (float) way.y, (float) way.z));
        event.getLevel().playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
                SoundSource.PLAYERS, 1.6f, 1.3f);
        event.getLevel().playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS,
                1.4f, 0.6f);
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow) || !(arrow.level() instanceof ServerLevel level)
                || !carries(arrow) || arrow.getPersistentData().getBoolean(BURST)) return;
        arrow.getPersistentData().putBoolean(BURST, true);
        arrow.setGlowingTag(false);
        Vec3 at = event.getRayTraceResult().getLocation();
        send(level, at, new Struck(at.x, at.y, at.z));
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 24, 0.1, 0.1, 0.1, 0.35);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.9f, 1.6f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 1.2f, 1f);
    }

    /** The star hits like an art, long after the key was pressed: it throws its mark back and a Heart path feels it. */
    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow) || arrow.level().isClientSide
                || !carries(arrow)) return;
        Vec3 way = arrow.getDeltaMovement();
        event.getEntity().knockback(1.0, -way.x, -way.z);
        if (arrow.getOwner() instanceof Player player && DaoPath.of(Cultivation.of(player)) == DaoPath.Path.HEART) {
            event.setAmount(event.getAmount() * 1.15f);
        }
    }

    /** A light at the bow hand says the star is still waiting. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0 || player.isInvisible()
                || !primed(player)) return;
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot()), right = new Vec3(-ahead.z, 0, ahead.x);
        Vec3 hand = player.position().add(ahead.scale(0.7)).add(right.scale(0.5)).add(0, 1.0, 0);
        player.serverLevel().sendParticles(ParticleTypes.END_ROD, hand.x, hand.y, hand.z, 1, 0.08, 0.15, 0.08, 0.01);
    }

    private static void send(ServerLevel level, Vec3 at, CustomPacketPayload payload) {
        for (ServerPlayer watcher : level.players()) {
            if (watcher.position().distanceToSqr(at) < SEEN * SEEN && watcher.connection.hasChannel(payload.type())) {
                PacketDistributor.sendToPlayer(watcher, payload);
            }
        }
    }
}

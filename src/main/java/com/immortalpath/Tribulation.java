package com.immortalpath;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The Heavenly Tribulation between Ultimate Pinnacle and Qi Condensation: four waves inside a Bagua ring. */
public class Tribulation {
    public static final double RING = 28;
    private static final int PARRY_WINDOW = 12;

    /** What the client needs to paint the sky: where the ring is, which wave, and how it ended (1 won, 2 lost). */
    public record Sky(double x, double y, double z, int wave, int end) implements CustomPacketPayload {
        public static final Type<Sky> TYPE = Tribulation.type("tribulation_sky");
        public static final StreamCodec<ByteBuf, Sky> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeDouble(s.x);
            buf.writeDouble(s.y);
            buf.writeDouble(s.z);
            buf.writeByte(s.wave);
            buf.writeByte(s.end);
        }, buf -> new Sky(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readByte(), buf.readByte()));

        @Override
        public Type<Sky> type() {
            return TYPE;
        }
    }

    /** A bolt to come: a warning circle for {@code windup} ticks, then the pillar. */
    public record Mark(double x, double y, double z, int windup, float radius, boolean last, boolean ring)
            implements CustomPacketPayload {
        public static final Type<Mark> TYPE = Tribulation.type("tribulation_bolt");
        public static final StreamCodec<ByteBuf, Mark> CODEC = StreamCodec.of((buf, m) -> {
            buf.writeDouble(m.x);
            buf.writeDouble(m.y);
            buf.writeDouble(m.z);
            buf.writeShort(m.windup);
            buf.writeFloat(m.radius);
            buf.writeBoolean(m.last);
            buf.writeBoolean(m.ring);
        }, buf -> new Mark(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readShort(), buf.readFloat(),
                buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<Mark> type() {
            return TYPE;
        }
    }

    static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name));
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Sky.TYPE, Sky.CODEC, (payload, context) -> TribulationClient.sky(payload));
        registrar.playToClient(Mark.TYPE, Mark.CODEC, (payload, context) -> TribulationClient.mark(payload));
    }

    private static final class Bolt {
        final Vec3 at;
        int left;
        final float share, radius;
        final boolean last, ring;

        Bolt(Vec3 at, int left, float share, float radius, boolean last, boolean ring) {
            this.at = at;
            this.left = left;
            this.share = share;
            this.radius = radius;
            this.last = last;
            this.ring = ring;
        }
    }

    private static final class Wave {
        final Vec3 at;
        int age;
        boolean caught;

        Wave(Vec3 at) {
            this.at = at;
        }
    }

    private static final class Trial {
        final ResourceKey<Level> dimension;
        final Vec3 center;
        final boolean stele;
        int wave = 1, ticks, outside;
        UUID mirror;
        boolean mirrorSlain, perfect;
        final List<Bolt> bolts = new ArrayList<>();
        final List<Wave> rings = new ArrayList<>();

        Trial(ResourceKey<Level> dimension, Vec3 center, boolean stele) {
            this.dimension = dimension;
            this.center = center;
            this.stele = stele;
        }
    }

    private static final Map<UUID, Trial> TRIALS = new HashMap<>();

    public static boolean undergoing(Player player) {
        return TRIALS.containsKey(player.getUUID());
    }

    /** The wave now running, 0 when there is no trial. */
    static int wave(Player player) {
        Trial trial = TRIALS.get(player.getUUID());
        return trial == null ? 0 : trial.wave;
    }

    /** Calls the tribulation down where the player stands. {@code stele} is spent only if it is survived. */
    public static boolean start(Player player, boolean stele) {
        if (!(player.level() instanceof ServerLevel level) || undergoing(player)) return false;
        if (!level.canSeeSky(player.blockPosition().above(2))) {
            Progression.tell(player, "seek_sky");
            return false;
        }
        Trial trial = new Trial(level.dimension(), player.position(), stele);
        TRIALS.put(player.getUUID(), trial);
        send(player, new Sky(trial.center.x, trial.center.y, trial.center.z, 1, 0));
        say(player, 1);
        level.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 4f, 0.5f);
        return true;
    }

    private static void say(Player player, int wave) {
        player.displayClientMessage(Component.translatable("msg.immortalpath.tribulation_" + wave), false);
    }

    private static void send(Player player, CustomPacketPayload payload) {
        if (player instanceof ServerPlayer server && server.connection != null
                && server.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayer(server, payload);
        }
    }

    private static void bolt(Player player, Trial trial, Vec3 at, int windup, float share, float radius, boolean last,
            boolean ring) {
        trial.bolts.add(new Bolt(at, windup, share, radius, last, ring));
        send(player, new Mark(at.x, at.y, at.z, windup, radius, last, ring));
        ImmortalSounds.charge(player.level(), player, at, windup);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    static void tick(Player player) {
        Trial trial = TRIALS.get(player.getUUID());
        if (trial == null || !player.isAlive()) return;
        if (player.level().dimension() != trial.dimension) {
            fail(player);
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        land(player, trial);
        if (!TRIALS.containsKey(player.getUUID())) return; // the bolt may have killed
        if (player.position().subtract(trial.center).multiply(1, 0, 1).length() > RING) {
            // heaven does not wait for one who flees, and does not count the time
            if (trial.outside++ % 20 == 0) {
                Progression.tell(player, "tribulation_flee");
                bolt(player, trial, player.position(), 12, 0.2f, 2, false, false);
            }
            return;
        }
        trial.outside = 0;
        int t = ++trial.ticks;
        switch (trial.wave) {
            case 1 -> {
                if (t == 30 || t == 70 || t == 110) bolt(player, trial, player.position(), 20, 0.2f, 2, false, false);
                if (t >= 160) next(player, trial);
            }
            case 2 -> {
                if (t == 30 || t == 100) {
                    Vec3 side = Vec3.directionFromRotation(0, player.getYRot() + 90).scale(2.5);
                    bolt(player, trial, player.position().add(side), 24, 0.2f, 2.5f, false, true);
                    bolt(player, trial, player.position().subtract(side), 24, 0.2f, 2.5f, false, true);
                }
                if (t >= 180) next(player, trial);
            }
            case 3 -> shadow(player, trial, level, t);
            default -> {
                if (t == 20) bolt(player, trial, player.position(), 36, 0.7f, 4, true, false);
                if (t >= 100) win(player, trial);
            }
        }
    }

    /** The third wave: the cultivator's own shadow, under slow bolts. It ends when the shadow falls. */
    private static void shadow(Player player, Trial trial, ServerLevel level, int t) {
        boolean peaceful = level.getDifficulty() == Difficulty.PEACEFUL;
        if (trial.mirrorSlain || peaceful && t > 40) {
            next(player, trial);
            return;
        }
        if (t % 70 == 0) bolt(player, trial, player.position(), 32, 0.12f, 2, false, false);
        boolean standing = trial.mirror != null && level.getEntity(trial.mirror) instanceof HeartDemonEntity m && m.isAlive();
        if (t % 40 != 1 || standing || peaceful) return;
        // a clean heart faces only an echo of itself
        boolean dark = Karma.demonic(Cultivation.of(player)) || HeartDemon.troubled(player);
        HeartDemonEntity mirror = HeartDemonEntity.raise(level, player,
                player.blockPosition().relative(player.getDirection(), 5), !dark);
        if (mirror != null) trial.mirror = mirror.getUUID();
    }

    static void mirrorSlain(Player player) {
        Trial trial = TRIALS.get(player.getUUID());
        if (trial != null) trial.mirrorSlain = true;
    }

    private static void next(Player player, Trial trial) {
        trial.wave++;
        trial.ticks = 0;
        send(player, new Sky(trial.center.x, trial.center.y, trial.center.z, trial.wave, 0));
        say(player, trial.wave);
    }

    /** Brings down the bolts whose warning has run out and moves the shockwaves on. */
    private static void land(Player player, Trial trial) {
        List<Bolt> due = new ArrayList<>();
        for (Iterator<Bolt> it = trial.bolts.iterator(); it.hasNext(); ) {
            Bolt bolt = it.next();
            if (--bolt.left > 0) continue;
            it.remove();
            due.add(bolt);
        }
        // struck after the list is walked: a death in here ends the trial
        for (Bolt bolt : due) {
            if (bolt.last) {
                player.level().playSound(null, bolt.at.x, bolt.at.y, bolt.at.z, ImmortalSounds.TRIBULATION_FINAL.get(),
                        SoundSource.WEATHER, 1, 1);
            } else {
                player.level().playSound(null, bolt.at.x, bolt.at.y, bolt.at.z, SoundEvents.LIGHTNING_BOLT_THUNDER,
                        SoundSource.WEATHER, 2.5f, 1f);
                player.level().playSound(null, bolt.at.x, bolt.at.y, bolt.at.z, SoundEvents.LIGHTNING_BOLT_IMPACT,
                        SoundSource.WEATHER, 2f, 0.7f);
            }
            if (bolt.ring) trial.rings.add(new Wave(bolt.at));
            if (player.position().subtract(bolt.at).multiply(1, 0, 1).length() <= bolt.radius) {
                boolean met = strike(player, bolt.share);
                if (bolt.last && met) trial.perfect = true;
            }
        }
        for (Iterator<Wave> it = trial.rings.iterator(); it.hasNext(); ) {
            Wave ring = it.next();
            double reach = 1 + ++ring.age * 0.45;
            double distance = player.position().subtract(ring.at).multiply(1, 0, 1).length();
            if (!ring.caught && player.onGround() && Math.abs(distance - reach) < 0.6 && !Guard.evading(player)
                    && !VoidStep.dashing(player)) {
                ring.caught = true;
                hurt(player, 0.1f);
            }
            if (ring.age > 20) it.remove();
        }
    }

    /** A bolt reaches the player. True if it was met exactly: rolled, stepped through or parried. */
    private static boolean strike(Player player, float share) {
        if (Guard.evading(player) || VoidStep.dashing(player)) return true;
        if (Guard.parriedWithin(player, PARRY_WINDOW)) {
            Cultivation c = Cultivation.of(player);
            c.energy = Math.min(c.maxEnergy(), c.energy + 20);
            ImmortalSounds.PARRY.play(player);
            hurt(player, share * 0.35f);
            return true;
        }
        hurt(player, share);
        return false;
    }

    private static void hurt(Player player, float share) {
        if (player.hasEffect(MortalWares.LIGHTNING_WARD)) share *= 0.75f;
        player.invulnerableTime = 0;
        // heaven's fire is not turned by armour
        player.hurt(player.damageSources().magic(), player.getMaxHealth() * share);
    }

    private static void win(Player player, Trial trial) {
        end(player, trial, 1);
        Cultivation c = Cultivation.of(player);
        // recorded first: the foundation weighs them as the realm is given
        c.social.way.passed = 1;
        if (trial.perfect) c.social.temper = 1;
        if (!Cultivation.awaken(player)) return;
        if (trial.stele) {
            player.getInventory().clearOrCountMatchingItems(s -> s.is(Suruhtra.STELE.get()), 1,
                    player.inventoryMenu.getCraftSlots());
        }
        if (trial.perfect) player.displayClientMessage(Component.translatable("msg.immortalpath.dao_heart"), false);
        player.displayClientMessage(Component.translatable("msg.immortalpath.foundation",
                Foundation.locked(c).title()), false);
        Progression.tell(player, "ship_needed");
        Karma.shift(player, 25);
        Progression.celebrate(player, RealmTier.QI_CONDENSATION);
        c.energy = c.maxEnergy();
        Network.sync(player);
    }

    static void fail(Player player) {
        Trial trial = TRIALS.get(player.getUUID());
        if (trial == null) return;
        end(player, trial, 2);
        Cultivation.of(player).social.way.failed++;
        player.displayClientMessage(Component.translatable("msg.immortalpath.tribulation_failed"), false);
    }

    private static void end(Player player, Trial trial, int how) {
        TRIALS.remove(player.getUUID());
        if (trial.mirror != null && player.level() instanceof ServerLevel level
                && level.getEntity(trial.mirror) instanceof HeartDemonEntity mirror && mirror.isAlive()) {
            mirror.discard();
        }
        send(player, new Sky(trial.center.x, trial.center.y, trial.center.z, 0, how));
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) fail(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        fail(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        TRIALS.clear();
    }
}

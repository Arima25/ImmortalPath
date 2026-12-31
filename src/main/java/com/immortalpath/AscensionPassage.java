package com.immortalpath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The crossing of the Interdimensional Void, between the Ascension Gate and the {@link RealmFork}. Every ascension goes
 * through it, and there is no way round. A voyage carries a party through its stages; it works from the ship's place
 * alone, so that it runs the same in a test level.
 */
public class AscensionPassage {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, id("interdimensional_void"));
    public static final ResourceKey<DamageType> CRUSH = ResourceKey.create(Registries.DAMAGE_TYPE, id("void_crush"));

    /** Each party has its own stretch of the void, this far from the next; its dark sea lies this far to the south. */
    public static final int SLOT = 1024, DECK = 100, SEA = 512;
    static final int SWALLOWED_FOR = 360, WAVE_MOST = 1200, CRUSH_DELAY = 10, STORM_EVERY = 260, STORM_WARNING = 34;
    private static final int PARRY_WINDOW = 12;

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name);
    }

    public enum Stage {
        DEPARTURE, SWARM, LEECHES, ABYSS, WATCHERS, SWALLOWED, RIP, CHASE, BARRIER;

        /** Where a broken voyage takes up again: the last stretch is one piece. */
        Stage resume() {
            return ordinal() > RIP.ordinal() ? RIP : this;
        }
    }

    // ---- what is saved ----

    /** Kept in {@link Cultivation#passage}; a new life starts it over. */
    public static class State {
        /** One more than the {@link Stage} under way, 0 when not crossing. */
        public int stage;
        public int integrity = 100;
        /** Storm surges taken at the prow. */
        public int tempered;
        /** One more than the chosen {@link RealmFork.Shore}, 0 before the choice. */
        public int entry;
        /** 1 once Surtr's hand was outrun with the ship still more than half whole. */
        public int outran;
        /** 1 while waiting at the fork to choose. */
        public int arrived;
        /** Game time at which the vault last gave its heart, 0 for never. */
        public long core;

        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("stage", 0).forGetter(s -> s.stage),
                Codec.INT.optionalFieldOf("integrity", 100).forGetter(s -> s.integrity),
                Codec.INT.optionalFieldOf("tempered", 0).forGetter(s -> s.tempered),
                Codec.INT.optionalFieldOf("entry", 0).forGetter(s -> s.entry),
                Codec.INT.optionalFieldOf("outran", 0).forGetter(s -> s.outran),
                Codec.INT.optionalFieldOf("arrived", 0).forGetter(s -> s.arrived),
                Codec.LONG.optionalFieldOf("core", 0L).forGetter(s -> s.core)
        ).apply(i, (stage, integrity, tempered, entry, outran, arrived, core) -> {
            State s = new State();
            s.stage = stage;
            s.integrity = integrity;
            s.tempered = tempered;
            s.entry = entry;
            s.outran = outran;
            s.arrived = arrived;
            s.core = core;
            return s;
        }));
    }

    // ---- what clients are told ----

    /** The voyage as it stands. Stage is -1 when it is over; bare is a crossing without a ship. */
    public record Scene(double x, double y, double z, double sea, int stage, int ticks, int integrity, boolean bare)
            implements CustomPacketPayload {
        public static final Type<Scene> TYPE = new Type<>(id("void_scene"));
        public static final StreamCodec<ByteBuf, Scene> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeDouble(s.x);
            buf.writeDouble(s.y);
            buf.writeDouble(s.z);
            buf.writeDouble(s.sea);
            buf.writeByte(s.stage);
            buf.writeInt(s.ticks);
            buf.writeByte(s.integrity);
            buf.writeBoolean(s.bare);
        }, buf -> new Scene(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readByte(),
                buf.readInt(), buf.readByte(), buf.readBoolean()));

        @Override
        public Type<Scene> type() {
            return TYPE;
        }
    }

    public enum Sign {
        STORM, BOLT, BEAM, SCAR, SHARD, SLAM, SWEEP, RING, BURST, SWALLOW, SPIT, RIP, ROAR, WALL, KNOCK, SHATTER,
        DREAD, REVULSION, LONGING, CRUSH, WARD_CRACK, WARD_BREAK,
        /** The hand closes on the whole ship; with size 0 it lets go. */
        GRASP
    }

    /** One thing to be seen: where, how large, and after how many ticks it lands. */
    public record Fx(int kind, double x, double y, double z, float size, float turn, int ticks)
            implements CustomPacketPayload {
        public static final Type<Fx> TYPE = new Type<>(id("void_fx"));
        public static final StreamCodec<ByteBuf, Fx> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeByte(f.kind);
            buf.writeDouble(f.x);
            buf.writeDouble(f.y);
            buf.writeDouble(f.z);
            buf.writeFloat(f.size);
            buf.writeFloat(f.turn);
            buf.writeShort(f.ticks);
        }, buf -> new Fx(buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                buf.readFloat(), buf.readShort()));

        Sign sign() {
            return Sign.values()[Math.clamp(kind, 0, Sign.values().length - 1)];
        }

        @Override
        public Type<Fx> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Scene.TYPE, Scene.CODEC, (payload, context) -> AscensionVoidClient.scene(payload));
        registrar.playToClient(Fx.TYPE, Fx.CODEC, (payload, context) -> AscensionVoidClient.fx(payload));
    }

    static void send(Player player, CustomPacketPayload payload) {
        if (player instanceof ServerPlayer server && server.connection != null
                && server.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayer(server, payload);
        }
    }

    static void show(ServerLevel level, Sign sign, Vec3 at, double size, double turn, int ticks) {
        Fx fx = new Fx(sign.ordinal(), at.x, at.y, at.z, (float) size, (float) turn, ticks);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(at) < 160 * 160) send(player, fx);
        }
    }

    static void sound(ServerLevel level, Vec3 at, ImmortalSounds sound) {
        level.playSound(null, at.x, at.y, at.z, sound.get(), SoundSource.HOSTILE, 1, sound.pitch(level));
    }

    // ---- the voyage ----

    /** A blow on its way to the deck. */
    static final class Strike {
        final Sign kind;
        final Vec3 at;
        final double radius, turn;
        final float share, hull;
        final boolean parry;
        int left;

        Strike(Sign kind, Vec3 at, double radius, double turn, float share, float hull, boolean parry, int left) {
            this.kind = kind;
            this.at = at;
            this.radius = radius;
            this.turn = turn;
            this.share = share;
            this.hull = hull;
            this.parry = parry;
            this.left = left;
        }

        boolean covers(Vec3 point) {
            Vec3 to = point.subtract(at);
            if (kind != Sign.SWEEP) return to.x * to.x + to.z * to.z <= radius * radius && Math.abs(to.y) < 6;
            // a band across the deck, as long as the ship is wide
            double across = to.x * Math.cos(turn) + to.z * Math.sin(turn);
            return Math.abs(across) <= radius && Math.abs(to.y) < 6;
        }
    }

    private static final class Ring {
        final Vec3 at;
        final Set<UUID> caught = new HashSet<>();
        int age;

        Ring(Vec3 at) {
            this.at = at;
        }
    }

    public static final class Voyage {
        final int slot;
        final ServerLevel level;
        /** The middle of the deck, where feet stand; and the middle of the dark isle. */
        final Vec3 at, sea;
        final Set<UUID> crew = new LinkedHashSet<>();
        final boolean bare;
        final List<Strike> strikes = new ArrayList<>();
        private final List<Ring> rings = new ArrayList<>();
        final Set<UUID> looked = new HashSet<>();
        final RandomSource random = RandomSource.create();
        Stage stage = Stage.DEPARTURE;
        int ticks, storm = 160, surge = -1, sent, spawned, crack;
        float integrity;
        boolean broken;
        final Set<UUID> swept = new HashSet<>();
        CrossingShip.Ship ship;
        final SurtrChase chase = new SurtrChase(this);

        Voyage(int slot, ServerLevel level, Vec3 at, Vec3 sea, boolean bare, float integrity) {
            this.slot = slot;
            this.level = level;
            this.at = at;
            this.sea = sea;
            this.bare = bare;
            this.integrity = integrity;
            broken = bare || integrity <= 0;
        }

        List<ServerPlayer> sailors() {
            List<ServerPlayer> all = new ArrayList<>();
            for (UUID id : crew) {
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
                if (player != null && player.isAlive() && player.level() == level) all.add(player);
            }
            return all;
        }

        void tell(String key) {
            for (ServerPlayer player : sailors()) say(player, key);
        }

        void strike(Sign kind, Vec3 where, double radius, double turn, float share, float hull, boolean parry, int windup) {
            strikes.add(new Strike(kind, where, radius, turn, share, hull, parry, windup));
            show(level, kind, where, radius, turn, windup);
        }

        /** The ship takes a blow. */
        void damage(float amount) {
            if (broken || amount <= 0) return;
            float before = integrity;
            integrity = Math.max(0, integrity - amount);
            for (int mark : new int[]{60, 30}) {
                if (before >= mark && integrity < mark && integrity > 0) {
                    sound(level, at, ImmortalSounds.WARD_CRACK);
                    show(level, Sign.WARD_CRACK, at, 1, 0, 0);
                    tell("ward_cracks");
                }
            }
            if (integrity <= 0) {
                broken = true;
                sound(level, at, ImmortalSounds.WARD_SHATTER);
                show(level, Sign.WARD_BREAK, at, 1, 0, 0);
                tell("ward_shatters");
            }
            if (ship != null) ship.integrity(Math.round(integrity));
            scene();
        }

        void scene() {
            Scene scene = new Scene(at.x, at.y, at.z, sea.z - at.z, stage.ordinal(), ticks, Math.round(integrity), bare);
            for (ServerPlayer player : sailors()) send(player, scene);
        }

        void enter(Stage next) {
            stage = next;
            ticks = 0;
            spawned = 0;
            strikes.clear();
            rings.clear();
            if (next == Stage.SWALLOWED || next == Stage.RIP) {
                for (VoidCreatures.Lifeform each : lifeforms()) each.discard();
            }
            for (ServerPlayer player : sailors()) {
                State s = Cultivation.of(player).passage;
                s.stage = next.resume().ordinal() + 1;
                s.integrity = Math.round(integrity);
            }
            scene();
        }

        List<VoidCreatures.Lifeform> lifeforms() {
            return level.getEntitiesOfClass(VoidCreatures.Lifeform.class,
                    new net.minecraft.world.phys.AABB(at, at).inflate(64), l -> l.isAlive() && l.voyage() == this);
        }

        /** Under the ward, where the storm is only wind. */
        boolean sheltered(Player player) {
            if (broken) return false;
            Vec3 to = player.position().subtract(at);
            return to.x * to.x / 36 + to.z * to.z / 81 < 1;
        }

        boolean prow(Player player) {
            return player.position().z - at.z < -9.5 && player.position().distanceToSqr(at) < 24 * 24;
        }
    }

    private static final Map<Integer, Voyage> VOYAGES = new HashMap<>();
    /** Those the void is closing on, and the ticks they have left. */
    private static final Map<UUID, Integer> CRUSHING = new HashMap<>();

    public static Voyage of(Player player) {
        for (Voyage voyage : VOYAGES.values()) if (voyage.crew.contains(player.getUUID())) return voyage;
        return null;
    }

    static Voyage near(Level level, Vec3 at) {
        for (Voyage voyage : VOYAGES.values()) {
            if (voyage.level == level && (voyage.at.distanceToSqr(at) < 96 * 96 || voyage.sea.distanceToSqr(at) < 48 * 48)) {
                return voyage;
            }
        }
        return null;
    }

    static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("void.immortalpath." + key)
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC), false);
    }

    /** Whether this body needs no ship. */
    public static boolean endures(Player player) {
        return Cultivation.of(player).rank() >= RealmTier.NIRVANA_SHATTERER.ordinal();
    }

    // ---- entering ----

    /** An immortal steps through the gate. Those aboard a deployed ship go together; anyone else goes as they are. */
    public static boolean enter(Player player) {
        if (!(player.level() instanceof ServerLevel from) || !Cultivation.of(player).awakened
                || of(player) != null || CRUSHING.containsKey(player.getUUID())) return false;
        ServerLevel level = from.getServer().getLevel(LEVEL);
        if (level == null) {
            Progression.tell(player, "gate_silent");
            return false;
        }
        CrossingShip.Ship ship = CrossingShip.near(player);
        if (ship == null) {
            if (endures(player) || player.isCreative()) {
                say(player, "barehanded");
                return begin(level, freeSlot(), List.of(player), null, true, 0, Stage.DEPARTURE) != null;
            }
            // the void is entered, and the void answers
            int slot = freeSlot();
            Vec3 at = berth(slot);
            if (player instanceof ServerPlayer server) {
                server.teleportTo(level, at.x, at.y + 40, at.z, server.getYRot(), server.getXRot());
            }
            crush(player);
            return true;
        }
        Collection<Player> party = ship.party(player);
        ship.discard();
        return begin(level, freeSlot(), party, null, false, 100, Stage.DEPARTURE) != null;
    }

    private static int freeSlot() {
        int slot = 0;
        while (VOYAGES.containsKey(slot)) slot++;
        return slot;
    }

    static Vec3 berth(int slot) {
        return new Vec3(slot * SLOT + 0.5, DECK, 0.5);
    }

    /** Casts off. {@code place} is the middle of the deck, or null for the slot's own. */
    static Voyage begin(ServerLevel level, int slot, Collection<? extends Player> party, Vec3 place, boolean bare,
                        float integrity, Stage stage) {
        Vec3 at = place == null ? berth(slot) : place;
        Vec3 sea = place == null ? at.add(0, 0, SEA) : at;
        Voyage voyage = new Voyage(slot, level, at, sea, bare, integrity);
        VOYAGES.put(slot, voyage);
        for (Player player : party) {
            voyage.crew.add(player.getUUID());
            State s = Cultivation.of(player).passage;
            if (stage == Stage.DEPARTURE) s.tempered = 0;
            s.arrived = 0;
            // the heart is spent with the ship; the vault will give another
            s.core = 0;
            aboard(voyage, player);
            player.stopRiding();
        }
        if (!bare) {
            voyage.ship = CrossingShip.launch(level, at, Math.round(integrity));
        }
        voyage.enter(stage);
        voyage.tell(bare ? "drift_bare" : stage == Stage.DEPARTURE ? "cast_off" : "resume");
        return voyage;
    }

    private static void aboard(Voyage voyage, Player player) {
        if (player instanceof ServerPlayer server) {
            double x = voyage.at.x + voyage.random.nextInt(5) - 2;
            server.teleportTo(voyage.level, x, voyage.at.y + 0.1, voyage.at.z + 3, 180, 0);
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
    }

    /** Half a second of white, and then nothing. */
    static void crush(Player player) {
        if (!(player.level() instanceof ServerLevel level) || CRUSHING.containsKey(player.getUUID())) return;
        CRUSHING.put(player.getUUID(), CRUSH_DELAY);
        player.displayClientMessage(Component.translatable("void.immortalpath.crushed").withStyle(ChatFormatting.DARK_RED), false);
        sound(level, player.position(), ImmortalSounds.VOID_CRUSH);
        send(player, new Fx(Sign.CRUSH.ordinal(), player.getX(), player.getY(), player.getZ(), 1, 0, CRUSH_DELAY));
    }

    static boolean crushing(Player player) {
        return CRUSHING.containsKey(player.getUUID());
    }

    /** Past armour, guard, paper men and totems. */
    private static void collapse(Player player) {
        player.invulnerableTime = 0;
        DamageSource source = new DamageSource(player.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CRUSH));
        player.hurt(source, Float.MAX_VALUE);
        if (player.isAlive() && !player.isCreative()) {
            // something still stood in the way; the void does not negotiate
            player.setHealth(0);
            player.die(source);
        }
    }

    // ---- ticking ----

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    static void tick(Player player) {
        Integer left = CRUSHING.get(player.getUUID());
        if (left != null) {
            player.setDeltaMovement(Vec3.ZERO);
            if (!player.isAlive()) CRUSHING.remove(player.getUUID());
            else if (left > 1) CRUSHING.put(player.getUUID(), left - 1);
            else {
                CRUSHING.remove(player.getUUID());
                collapse(player);
            }
            return;
        }
        if (!player.isAlive() || player.level().dimension() != LEVEL || player.isSpectator()) return;
        Voyage voyage = of(player);
        State s = Cultivation.of(player).passage;
        if (voyage == null) {
            // logged out mid-crossing, or arrived here by some other road
            if (s.stage > 0) resume((ServerLevel) player.level(), player);
            else if (s.arrived > 0) RealmFork.arrive(player);
            else if (player.isCreative()) return;
            else if (endures(player)) begin((ServerLevel) player.level(), freeSlot(), List.of(player), null, true, 0, Stage.DEPARTURE);
            else crush(player);
            return;
        }
        // whoever goes over the rail is caught by the ship's wake
        Vec3 home = voyage.stage == Stage.SWALLOWED && voyage.ticks >= 60 ? voyage.sea : voyage.at;
        Vec3 off = player.position().subtract(home);
        if (off.y < -9 || off.horizontalDistanceSqr() > 42 * 42 || off.y > 40) {
            aboard(voyage, player);
            if (home == voyage.sea) player.teleportTo(home.x, home.y + 1, home.z);
            say(player, "wake");
            hurt(player, 0.08f);
        }
    }

    private static void resume(ServerLevel level, Player player) {
        State s = Cultivation.of(player).passage;
        Stage stage = Stage.values()[Math.min(s.stage - 1, Stage.values().length - 1)];
        begin(level, freeSlot(), List.of(player), null, endures(player) && s.integrity <= 0, s.integrity, stage);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (Voyage voyage : new ArrayList<>(VOYAGES.values())) tick(voyage);
    }

    static void tick(Voyage v) {
        // an empty deck sails nowhere
        if (v.sailors().isEmpty()) {
            if (++v.sent > 40) end(v);
            return;
        }
        v.sent = 0;
        int t = ++v.ticks;
        land(v);
        if (!VOYAGES.containsValue(v)) return;
        if (t % 40 == 0) v.scene();
        if (t % 140 == 20 && !v.bare) sound(v.level, v.at, ImmortalSounds.SHIP_GROAN);
        if (v.broken && !v.bare && t % 20 == 0 && v.stage != Stage.SWALLOWED) pressure(v);
        if (v.stage.ordinal() >= Stage.SWARM.ordinal() && v.stage.ordinal() <= Stage.WATCHERS.ordinal()) storm(v);
        switch (v.stage) {
            case DEPARTURE -> {
                if (t == 80) v.tell("depart");
                if (t >= 160) next(v, Stage.SWARM, "food");
            }
            case SWARM -> {
                wave(v, VoidCreatures.Kind.SCOUT, 5, 60);
                if (done(v, 5)) next(v, Stage.LEECHES, "lanterns");
            }
            case LEECHES -> {
                wave(v, VoidCreatures.Kind.LEECH, 3, 50);
                if (t == 400) VoidCreatures.call(v, VoidCreatures.Kind.SCOUT);
                if (done(v, 3)) next(v, Stage.ABYSS, null);
            }
            case ABYSS -> {
                abyss(v, t);
                if (t > 120) wave(v, VoidCreatures.Kind.MANTA, 3, 90);
                if (t > 420 && done(v, 3)) next(v, Stage.WATCHERS, "eyes");
            }
            case WATCHERS -> {
                wave(v, VoidCreatures.Kind.WATCHER, 2, 120);
                if (t == 300 || t == 500) VoidCreatures.call(v, VoidCreatures.Kind.SCOUT);
                if (done(v, 2)) next(v, Stage.SWALLOWED, "shadow");
            }
            case SWALLOWED -> swallowed(v, t);
            case RIP -> v.chase.rip(t);
            case CHASE -> v.chase.chase(t);
            case BARRIER -> v.chase.barrier(t);
        }
    }

    static void next(Voyage v, Stage stage, String line) {
        // the array knits a little between waves
        if (!v.broken && stage.ordinal() <= Stage.RIP.ordinal()) v.integrity = Math.min(100, v.integrity + 5);
        if (v.ship != null) v.ship.integrity(Math.round(v.integrity));
        v.enter(stage);
        if (line != null) v.tell(line);
    }

    private static void wave(Voyage v, VoidCreatures.Kind kind, int base, int every) {
        if (v.level.getDifficulty() == Difficulty.PEACEFUL) return;
        int most = base + (v.sailors().size() - 1) * Math.max(1, base / 2);
        if (v.spawned < most && v.ticks % every == every / 2) {
            VoidCreatures.call(v, kind);
            v.spawned++;
        }
    }

    /** A wave is over when all of it has come and gone, or when the ship has simply outrun what is left. */
    private static boolean done(Voyage v, int base) {
        boolean peaceful = v.level.getDifficulty() == Difficulty.PEACEFUL;
        int most = base + (v.sailors().size() - 1) * Math.max(1, base / 2);
        if (peaceful) return v.ticks > 400;
        if (v.ticks >= WAVE_MOST) {
            v.lifeforms().forEach(VoidCreatures.Lifeform::discard);
            return true;
        }
        return v.spawned >= most && v.ticks > 200 && v.lifeforms().isEmpty();
    }

    // ---- the storm ----

    private static void storm(Voyage v) {
        if (v.surge >= 0) {
            // the sheet runs from prow to stern
            double front = -17 + v.surge * 1.8;
            for (ServerPlayer player : v.sailors()) {
                if (v.swept.contains(player.getUUID()) || player.position().z - v.at.z > front) continue;
                v.swept.add(player.getUUID());
                surge(v, player);
            }
            if (++v.surge > 20) v.surge = -1;
        } else if (--v.storm == STORM_WARNING) {
            show(v.level, Sign.STORM, v.at, 1, 0, STORM_WARNING);
            sound(v.level, v.at, ImmortalSounds.VOID_STORM);
        } else if (v.storm <= 0) {
            v.storm = STORM_EVERY;
            v.surge = 0;
            v.swept.clear();
            v.damage(4);
        }
    }

    static void surge(Voyage v, Player player) {
        if (Guard.evading(player) || VoidStep.dashing(player) || v.bare && endures(player)) return;
        if (v.sheltered(player)) {
            hurt(player, 0.03f);
            return;
        }
        if (v.prow(player)) {
            State s = Cultivation.of(player).passage;
            s.tempered = Math.min(12, s.tempered + 1);
            say(player, "tempered");
        }
        hurt(player, 0.15f);
    }

    /** The ward is gone: the void itself leans on the body. */
    private static void pressure(Voyage v) {
        for (ServerPlayer player : v.sailors()) {
            if (endures(player) || Guard.rolledWithin(player, 20) || VoidStep.dashing(player)) continue;
            hurt(player, 0.045f);
        }
    }

    /** Spatial force: armour does not turn it, but a path that carries weight or sky does. */
    static void hurt(Player player, float share) {
        DaoPath.Path path = DaoPath.of(Cultivation.of(player));
        if (path == DaoPath.Path.EARTH || path == DaoPath.Path.HEAVEN) share *= 0.6f;
        if (player.hasEffect(MortalWares.LIGHTNING_WARD)) share *= 0.75f;
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().magic(), player.getMaxHealth() * share);
    }

    // ---- blows on the deck ----

    private static void land(Voyage v) {
        List<Strike> due = new ArrayList<>();
        for (Iterator<Strike> it = v.strikes.iterator(); it.hasNext(); ) {
            Strike strike = it.next();
            if (--strike.left > 0) continue;
            it.remove();
            due.add(strike);
        }
        for (Strike strike : due) {
            boolean answered = false;
            for (ServerPlayer player : v.sailors()) {
                if (strike.covers(player.position())) answered |= meet(player, strike.share, strike.parry);
            }
            switch (strike.kind) {
                case BOLT, SHARD -> sound(v.level, strike.at, ImmortalSounds.VOID_BURST);
                case SLAM, SWEEP -> sound(v.level, strike.at, ImmortalSounds.SURTR_SLAM);
                default -> { }
            }
            // an ember turned aside, or a burst met, never reaches the planks
            if (!answered || !strike.parry) v.damage(strike.hull);
            if (strike.kind == Sign.SLAM) {
                v.rings.add(new Ring(strike.at));
                show(v.level, Sign.RING, strike.at, 14, 0, 28);
            }
        }
        for (Iterator<Ring> it = v.rings.iterator(); it.hasNext(); ) {
            Ring ring = it.next();
            double reach = 2 + ++ring.age * 0.45;
            for (ServerPlayer player : v.sailors()) {
                double away = player.position().subtract(ring.at).horizontalDistance();
                if (Math.abs(away - reach) < 0.6 && player.onGround() && !Guard.evading(player)
                        && !VoidStep.dashing(player) && ring.caught.add(player.getUUID())) hurt(player, 0.1f);
            }
            if (ring.age > 28) it.remove();
        }
    }

    /** True if the blow was rolled, stepped through or, where that is possible, parried. */
    static boolean meet(Player player, float share, boolean parry) {
        if (Guard.evading(player) || VoidStep.dashing(player)) return true;
        if (parry && Guard.parriedWithin(player, PARRY_WINDOW)) {
            ImmortalSounds.PARRY.play(player);
            Progression.insight(player, 2);
            return true;
        }
        hurt(player, share);
        return false;
    }

    // ---- do not look down ----

    private static void abyss(Voyage v, int t) {
        if (t == 40) {
            v.tell("look_down");
            sound(v.level, v.at, ImmortalSounds.VOID_ABYSS);
        }
        if (t < 60 || t > 460) return;
        for (ServerPlayer player : v.sailors()) {
            if (player.getXRot() > 68 && v.looked.add(player.getUUID())) glimpse(player);
        }
    }

    /** Which of the two faces the deep shows: true for the one that is missed. */
    static boolean longing(Player player) {
        Cultivation c = Cultivation.of(player);
        if (Karma.demonic(c)) return true;
        if (Karma.righteous(c) || c.banner.demon >= SoulBanner.DEMON_LIMIT / 2) return false;
        return c.social.karma < 0;
    }

    static Sign glimpse(Player player) {
        Sign sight = longing(player) ? Sign.LONGING : Sign.REVULSION;
        send(player, new Fx(Sign.DREAD.ordinal(), player.getX(), player.getY(), player.getZ(), sight == Sign.LONGING ? 1 : 0, 0, 24));
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 44, 0, false, false));
        if (sight == Sign.REVULSION) player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 110, 0, false, false));
        say(player, sight == Sign.LONGING ? "longing" : "revulsion");
        return sight;
    }

    // ---- the swallower ----

    private static void swallowed(Voyage v, int t) {
        if (t == 5) {
            show(v.level, Sign.SWALLOW, v.at, 1, 0, 60);
            sound(v.level, v.at, ImmortalSounds.VOID_ABYSS);
        }
        if (t == 60) {
            for (ServerPlayer player : v.sailors()) {
                player.teleportTo(v.level, v.sea.x + v.random.nextInt(5) - 2, v.sea.y + 0.1, v.sea.z + v.random.nextInt(5) - 2,
                        player.getYRot(), player.getXRot());
                player.fallDistance = 0;
            }
            v.tell("dark_sea");
            v.scene();
        }
        int inside = t - 60;
        if (inside > 30 && inside < SWALLOWED_FOR - 20 && inside % 18 == 0) {
            List<ServerPlayer> crew = v.sailors();
            ServerPlayer target = crew.get(v.random.nextInt(crew.size()));
            v.strike(Sign.BOLT, target.position(), 2.2, 0, 0.12f, 0, true, 22);
            v.strike(Sign.BOLT, v.sea.add(v.random.nextInt(13) - 6, 0, v.random.nextInt(13) - 6), 2.2, 0, 0.12f, 0, true, 26);
        }
        if (inside == SWALLOWED_FOR) {
            v.strikes.clear();
            show(v.level, Sign.SPIT, v.sea, 1, 0, 20);
            sound(v.level, v.sea, ImmortalSounds.BARRIER_SHATTER);
        }
        if (inside >= SWALLOWED_FOR + 20) {
            for (ServerPlayer player : v.sailors()) aboard(v, player);
            next(v, Stage.RIP, "spat_out");
        }
    }

    // ---- ending ----

    /** Everyone still aboard comes out into the light. */
    static void arrive(Voyage v) {
        for (ServerPlayer player : v.sailors()) {
            Cultivation c = Cultivation.of(player);
            State s = c.passage;
            s.stage = 0;
            s.arrived = 1;
            s.integrity = Math.round(v.integrity);
            if (v.bare || v.integrity > 50) s.outran = 1;
            if (s.tempered > 0) {
                Cultivation.addTraining(player, s.tempered * 20);
                player.displayClientMessage(Component.translatable("void.immortalpath.tempered_reward", s.tempered)
                        .withStyle(ChatFormatting.AQUA), false);
            }
            RealmFork.arrive(player);
        }
        end(v);
    }

    static void end(Voyage v) {
        VOYAGES.remove(v.slot);
        for (VoidCreatures.Lifeform each : v.lifeforms()) each.discard();
        if (v.ship != null) v.ship.discard();
        Scene over = new Scene(v.at.x, v.at.y, v.at.z, 0, -1, 0, 0, false);
        for (UUID id : v.crew) {
            ServerPlayer player = v.level.getServer().getPlayerList().getPlayer(id);
            if (player != null) send(player, over);
        }
        v.crew.clear();
    }

    private static void leave(Player player) {
        Voyage voyage = of(player);
        if (voyage == null) return;
        voyage.crew.remove(player.getUUID());
        send(player, new Scene(0, 0, 0, 0, -1, 0, 0, false));
        if (voyage.sailors().isEmpty()) end(voyage);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        CRUSHING.remove(player.getUUID());
        Cultivation.of(player).passage.stage = 0;
        leave(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        CRUSHING.remove(event.getEntity().getUUID());
        leave(event.getEntity());
    }

    /** By command or by another mod: the crossing is abandoned, not won. */
    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom() != LEVEL || event.getTo() == LEVEL) return;
        State s = Cultivation.of(event.getEntity()).passage;
        s.stage = 0;
        leave(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        VOYAGES.clear();
        CRUSHING.clear();
    }

    // ---- nothing here can be broken, built on or fled ----

    static boolean sacred(Level level) {
        return level.dimension() == LEVEL || level.dimension() == RealmFork.LEVEL;
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level level && sacred(level)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && sacred(level)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUseOn(PlayerInteractEvent.RightClickBlock event) {
        if (sacred(event.getLevel())) event.setUseItem(TriState.FALSE);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (sacred(event.getLevel())) event.getAffectedBlocks().clear();
    }

    /** No blood on the platform. */
    @SubscribeEvent
    public static void onDuel(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player hurt && event.getSource().getEntity() instanceof Player other && hurt != other
                && sacred(hurt.level())) event.setCanceled(true);
    }

    /** The world a grave and its stele go to: never the void or the fork, which nobody could go back to. */
    static ServerLevel resting(ServerLevel died) {
        return sacred(died) ? died.getServer().overworld() : died;
    }

    static BlockPos restingPlace(Player player) {
        return sacred(player.level()) ? mortalGround(player) : player.blockPosition();
    }

    /** Where a grave may stand for one who died beyond the world: the last ground they left, or the world's spawn. */
    static BlockPos mortalGround(Player player) {
        var data = player.getPersistentData();
        return data.contains("immortalpath_ascent") ? BlockPos.of(data.getLong("immortalpath_ascent"))
                : player.getServer().overworld().getSharedSpawnPos();
    }
}

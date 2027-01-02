package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Void-Step Qinggong: a short weightless dash. The player's own client moves them, so there is no delay;
 * the server checks the cost, keeps the charges, and grants the protection.
 */
public class VoidStep {
    public static final int DASH = 10, IFRAMES = 5, MAX_CHARGES = 3, RECHARGE = 40, CLIENT_GAP = 5, COMBO = 30;
    private static final ResourceLocation STEP = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "void_step");

    /** Blocks travelled on each tick of the dash: a burst that eases out. */
    public static double speed(int tick) {
        return tick < 0 || tick >= DASH ? 0 : 0.08 + 1.3 * Math.pow(1 - tick / (double) DASH, 1.5);
    }

    /**
     * The way the dash goes: along the movement keys, or forward with none held. Going forward while looking
     * up lifts it, but no steeper than 35 degrees.
     */
    public static Vec3 direction(float yaw, float pitch, float forward, float left) {
        if (Math.abs(forward) < 0.01f && Math.abs(left) < 0.01f) forward = 1;
        Vec3 ahead = Vec3.directionFromRotation(0, yaw);
        double along = Math.abs(forward) < 0.01f ? 0 : Math.signum(forward);
        double aside = Math.abs(left) < 0.01f ? 0 : Math.signum(left);
        Vec3 flat = ahead.scale(along).add(new Vec3(ahead.z, 0, -ahead.x).scale(aside)).normalize();
        if (along <= 0 || pitch >= -10) return flat;
        double climb = Math.toRadians(Math.min(35, -pitch));
        return new Vec3(flat.x * Math.cos(climb), Math.sin(climb), flat.z * Math.cos(climb));
    }

    /** Stored steps. One returns every {@link #RECHARGE} ticks. */
    public static class Charges {
        private int held = MAX_CHARGES, max = MAX_CHARGES;
        private long nextAt;
        /** Ticks a spent step takes to come back. */
        private int period = RECHARGE;

        /** How many this realm can store. */
        void limit(int max) {
            this.max = max;
            held = Math.min(held, max);
        }

        public int held(long now) {
            while (held < max && now >= nextAt) {
                held++;
                nextAt += period;
            }
            return held;
        }

        boolean take(long now) {
            if (held(now) <= 0) return false;
            if (held == max) nextAt = now + period;
            held--;
            return true;
        }

        int ticksToNext(long now) {
            return held(now) >= max ? 0 : (int) (nextAt - now);
        }

        void set(int held, int ticksToNext, long now) {
            this.held = held;
            this.nextAt = now + ticksToNext;
        }
    }

    private static final class State {
        final Charges charges = new Charges();
        long started = -1000;
        /** Still protected from the landing. */
        boolean feather;
        int grounded;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    /** Server side: pays for one step in this direction and starts its protection. */
    public static boolean dash(Player player, Vec3 direction) {
        if (player.level().isClientSide || !player.isAlive() || player.isSpectator() || player.isPassenger()
                || player.isFallFlying() || VoidEclipse.casting(player) || CelestialSpells.held(player)) return false;
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        long now = player.level().getGameTime();
        state.charges.limit(QiCondensation.steps(Cultivation.of(player)));
        if (state.charges.held(now) <= 0 || !Skills.spend(player, Skills.Skill.VOID_STEP)) return false;
        state.charges.period = DaoPath.stepRecharge(Cultivation.of(player),
                player.hasEffect(MortalWares.SWIFT_BREATH) ? RECHARGE * 3 / 4 : RECHARGE);
        if (Cultivation.of(player).body.has(BodyRefinement.Trait.GALE_CLAW))
            state.charges.period = Math.max(1, state.charges.period * 4 / 5);
        BodyRefinement.step(player);
        if(player.level().dimension()==StarGraveDimension.LEVEL && player.getY()<72 && StarGraveQualification.ready(player)){
            player.setDeltaMovement(player.getDeltaMovement().add(0,2.7,0));
            player.hurtMarked=true;
        }
        state.charges.take(now);
        WuxiaDecor.windStep((ServerLevel) player.level(), player.blockPosition());
        state.started = now;
        state.feather = true;
        state.grounded = 0;
        player.fallDistance = 0;
        stepUp(player, true);
        // the dashing player's own client has already played this
        player.level().playSound(player, player.getX(), player.getY(), player.getZ(), ImmortalSounds.VOID_STEP.get(),
                SoundSource.PLAYERS, 1, ImmortalSounds.VOID_STEP.pitch(player.level()));
        if (player instanceof ServerPlayer server && server.connection != null && server.connection.hasChannel(Fx.TYPE)) {
            Vec3 way = direction.lengthSqr() > 1.0E-4 && direction.lengthSqr() < 4 ? direction.normalize() : Vec3.ZERO;
            PacketDistributor.sendToPlayersTrackingEntity(server, new Fx(server.getId(), (float) way.x, (float) way.z, Cultivation.of(player).getVfxTier()));
        }
        Network.sync(player);
        return true;
    }

    /** Lets the dash run up a full block without a jump. */
    static void stepUp(Player player, boolean on) {
        AttributeInstance height = player.getAttribute(Attributes.STEP_HEIGHT);
        if (height == null) return;
        height.removeModifier(STEP);
        if (on) height.addTransientModifier(new AttributeModifier(STEP, 0.45, AttributeModifier.Operation.ADD_VALUE));
    }

    /** An Eclipse cast straight out of a step flashes the combo rune on the blade. */
    static void eclipseFollows(Player player) {
        if (inComboWindow(player) && player instanceof ServerPlayer server && server.connection != null
                && server.connection.hasChannel(Rune.TYPE)) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(server, new Rune(server.getId()));
        }
    }

    static boolean inComboWindow(Player player) {
        State state = STATES.get(player.getUUID());
        return state != null && player.level().getGameTime() - state.started <= DASH + COMBO;
    }

    /** Inside a step's instant of safety. */
    static boolean dashing(Player player) {
        State state = STATES.get(player.getUUID());
        return state != null && player.level().getGameTime() - state.started < IFRAMES;
    }

    public static int charges(Player player) {
        State state = STATES.get(player.getUUID());
        return state == null ? MAX_CHARGES : state.charges.held(player.level().getGameTime());
    }

    // ---- protection and cleanup ----

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        State state = STATES.get(player.getUUID());
        if (state != null && player.level().getGameTime() - state.started < IFRAMES
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        State state = STATES.get(player.getUUID());
        if (state != null && state.feather) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        State state = STATES.get(player.getUUID());
        if (state == null) return;
        long since = player.level().getGameTime() - state.started;
        if (since == DASH + 2) stepUp(player, false);
        if (state.feather && since > DASH) {
            state.grounded = player.onGround() || player.isInWater() ? state.grounded + 1 : 0;
            // two ticks on the ground, or ten seconds of anything else, and the lightness is spent
            if (state.grounded >= 2 || since > 200) state.feather = false;
        }
    }

    private static void forget(Player player) {
        if (STATES.remove(player.getUUID()) != null) stepUp(player, false);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) forget(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        STATES.clear();
    }

    // ---- messages ----

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name));
    }

    /** Client to server: I have started a step this way. */
    public record Dash(float x, float y, float z) implements CustomPacketPayload {
        public static final Type<Dash> TYPE = VoidStep.type("void_step");
        public static final StreamCodec<ByteBuf, Dash> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Dash::x,
                ByteBufCodecs.FLOAT, Dash::y, ByteBufCodecs.FLOAT, Dash::z, Dash::new);

        @Override
        public Type<Dash> type() {
            return TYPE;
        }
    }

    /** Server to the stepping player: the charges as they stand, and whether the step was allowed. */
    public record Answer(int held, int ticksToNext, boolean allowed) implements CustomPacketPayload {
        public static final Type<Answer> TYPE = VoidStep.type("void_step_answer");
        public static final StreamCodec<ByteBuf, Answer> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Answer::held,
                ByteBufCodecs.VAR_INT, Answer::ticksToNext, ByteBufCodecs.BOOL, Answer::allowed, Answer::new);

        @Override
        public Type<Answer> type() {
            return TYPE;
        }
    }

    /** Server to onlookers: draw this player's step. */
    public record Fx(int player, float x, float z, int tier) implements CustomPacketPayload {
        public static final Type<Fx> TYPE = VoidStep.type("void_step_fx");
        public static final StreamCodec<ByteBuf, Fx> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Fx::player,
                ByteBufCodecs.FLOAT, Fx::x, ByteBufCodecs.FLOAT, Fx::z, ByteBufCodecs.VAR_INT, Fx::tier, Fx::new);

        @Override
        public Type<Fx> type() {
            return TYPE;
        }
    }

    /** Server to everyone watching: flash the combo rune. */
    public record Rune(int player) implements CustomPacketPayload {
        public static final Type<Rune> TYPE = VoidStep.type("void_step_rune");
        public static final StreamCodec<ByteBuf, Rune> CODEC = ByteBufCodecs.VAR_INT.map(Rune::new, Rune::player);

        @Override
        public Type<Rune> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToServer(Dash.TYPE, Dash.CODEC, (payload, context) -> {
            Player player = context.player();
            Vec3 way = new Vec3(payload.x(), Mth.clamp(payload.y(), 0, 1), payload.z());
            boolean allowed = dash(player, way);
            State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
            long now = player.level().getGameTime();
            context.reply(new Answer(state.charges.held(now), state.charges.ticksToNext(now), allowed));
        });
        registrar.playToClient(Answer.TYPE, Answer.CODEC, (payload, context) -> VoidStepClient.answer(payload));
        registrar.playToClient(Fx.TYPE, Fx.CODEC, (payload, context) -> VoidStepClient.onlooker(payload));
        registrar.playToClient(Rune.TYPE, Rune.CODEC, (payload, context) -> VoidStepClient.rune(payload.player()));
    }
}

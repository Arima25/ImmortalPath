package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Void-Severing Eclipse Art. The server keeps the timeline, does the harm and tears up the ground;
 * the client draws it ({@link VoidEclipseClient}).
 */
public class VoidEclipse {
    // the timeline, in ticks
    public static final int VORTEX = 30, SLASH = 80, DETONATE = 84, FADE = 110, END = 150;
    private static final double PULL_RADIUS = 14, BLAST_RADIUS = 12;
    private static final float BLAST_DAMAGE = 45;
    /** How many blocks the vortex lifts into orbit. */
    public static final int MAX_LIFTED = 100;
    private static final int LIFT_PER_TICK = 3, LIFT_RADIUS = 10;
    private static final double CRATER_RADIUS = 8, CRATER_DEPTH = 5;

    public static final GameRules.Key<GameRules.BooleanValue> GRIEFING = GameRules.register(
            "immortalpathEclipseGriefing", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));

    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ImmortalPath.MODID);
    /** The mark left on whatever survives: slowed, and a quarter more hurt by everything. */
    public static final DeferredHolder<MobEffect, MobEffect> VOID_SCAR = EFFECTS.register("void_scar",
            () -> new Scarred().addAttributeModifier(Attributes.MOVEMENT_SPEED,
                    ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "void_scar"), -0.3,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    private static class Scarred extends MobEffect {
        Scarred() {
            super(MobEffectCategory.HARMFUL, 0x5A2A8C);
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name));
    }

    public record Start(int caster, Vec3 origin, Vec3 center, float yaw) implements CustomPacketPayload {
        public static final Type<Start> TYPE = VoidEclipse.type("eclipse_start");
        public static final StreamCodec<ByteBuf, Start> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Start::caster,
                ByteBufCodecs.fromCodec(Vec3.CODEC), Start::origin,
                ByteBufCodecs.fromCodec(Vec3.CODEC), Start::center,
                ByteBufCodecs.FLOAT, Start::yaw, Start::new);

        @Override
        public Type<Start> type() {
            return TYPE;
        }
    }

    /** Blocks just torn from the ground, for the client to fling into orbit. */
    public record Lifted(int caster, List<Long> positions, List<Integer> states) implements CustomPacketPayload {
        public static final Type<Lifted> TYPE = VoidEclipse.type("eclipse_lifted");
        public static final StreamCodec<ByteBuf, Lifted> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Lifted::caster,
                ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list()), Lifted::positions,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Lifted::states, Lifted::new);

        @Override
        public Type<Lifted> type() {
            return TYPE;
        }
    }

    public record End(int caster) implements CustomPacketPayload {
        public static final Type<End> TYPE = VoidEclipse.type("eclipse_end");
        public static final StreamCodec<ByteBuf, End> CODEC = ByteBufCodecs.VAR_INT.map(End::new, End::caster);

        @Override
        public Type<End> type() {
            return TYPE;
        }
    }

    public record Marked(List<Integer> ids) implements CustomPacketPayload {
        public static final Type<Marked> TYPE = VoidEclipse.type("eclipse_scars");
        public static final StreamCodec<ByteBuf, Marked> CODEC =
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()).map(Marked::new, Marked::ids);

        @Override
        public Type<Marked> type() {
            return TYPE;
        }
    }

    private static final class Cast {
        final Player caster;
        final ServerLevel level;
        final Vec3 center, forward;
        /** Surface blocks the vortex will take, in the order it takes them. */
        final List<BlockPos> loose;
        int age, next, lifted;

        Cast(Player caster, ServerLevel level, Vec3 center, Vec3 forward, List<BlockPos> loose) {
            this.caster = caster;
            this.level = level;
            this.center = center;
            this.forward = forward;
            this.loose = loose;
        }
    }

    private static final Map<UUID, Cast> ACTIVE = new LinkedHashMap<>();

    static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }

    static void payloads(PayloadRegistrar registrar) {
        // the lambdas keep the client class from loading on a dedicated server
        registrar.playToClient(Start.TYPE, Start.CODEC, (payload, context) -> VoidEclipseClient.start(payload));
        registrar.playToClient(Lifted.TYPE, Lifted.CODEC, (payload, context) -> VoidEclipseClient.lift(payload));
        registrar.playToClient(End.TYPE, End.CODEC, (payload, context) -> VoidEclipseClient.end(payload.caster()));
        registrar.playToClient(Marked.TYPE, Marked.CODEC, (payload, context) -> VoidEclipseClient.mark(payload.ids()));
    }

    public static boolean casting(Player player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** Begins the art. Returns false if it could not be cast. */
    public static boolean cast(Player player) {
        if (!(player.level() instanceof ServerLevel level) || casting(player)) return false;
        if (Mastery.weapon(player.getMainHandItem()) != Mastery.Weapon.SWORD) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.need_sword"), true);
            return false;
        }
        if (!Skills.spend(player, Skills.Skill.VOID_ECLIPSE)) return false;

        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 eye = player.getEyePosition();
        Vec3 wanted = player.position().add(forward.scale(9)).add(0, 3.5, 0);
        Vec3 center = level.clip(new ClipContext(eye, wanted, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                .getLocation();
        if (center.distanceToSqr(wanted) > 0.01) center = center.subtract(forward);
        ACTIVE.put(player.getUUID(), new Cast(player, level, center, forward, surface(level, center)));

        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, VORTEX, 9, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, DETONATE, 2, false, false));
        broadcast(level, center, new Start(player.getId(), player.position(), center, player.getYRot()));
        sound(level, player.position(), SoundEvents.BEACON_ACTIVATE, 0.6f);
        VoidStep.eclipseFollows(player);
        Network.sync(player);
        return true;
    }

    /** The top block of each column around the vortex, shuffled. */
    private static List<BlockPos> surface(ServerLevel level, Vec3 center) {
        List<BlockPos> found = new ArrayList<>();
        BlockPos middle = BlockPos.containing(center);
        for (int x = -LIFT_RADIUS; x <= LIFT_RADIUS; x++) {
            for (int z = -LIFT_RADIUS; z <= LIFT_RADIUS; z++) {
                if (x * x + z * z > LIFT_RADIUS * LIFT_RADIUS) continue;
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(middle.getX() + x, 0, middle.getZ() + z);
                for (int y = middle.getY() + 3; y >= middle.getY() - 10; y--) {
                    at.setY(y);
                    BlockState state = level.getBlockState(at);
                    if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) continue;
                    found.add(at.immutable());
                    break;
                }
            }
        }
        Collections.shuffle(found, new java.util.Random(level.getRandom().nextLong()));
        return found;
    }

    /**
     * Whether the art may remove this block. Unbreakable blocks, anything holding contents (so no stored items
     * are lost), past-life graves, the caster's footing and protected areas are all spared.
     */
    private static boolean breakable(Cast cast, BlockPos pos, BlockState state) {
        ServerLevel level = cast.level;
        Player caster = cast.caster;
        if (state.isAir() || !level.getGameRules().getBoolean(GRIEFING)) return false;
        if (state.getDestroySpeed(level, pos) < 0 || state.hasBlockEntity() || state.is(BlockTags.WITHER_IMMUNE)) return false;
        if (!caster.mayBuild() || !level.mayInteract(caster, pos)) return false;
        if (pos.getY() < caster.getY() && Math.abs(pos.getX() + 0.5 - caster.getX()) < 2.5
                && Math.abs(pos.getZ() + 0.5 - caster.getZ()) < 2.5) return false;
        return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, caster)).isCanceled();
    }

    private static void cancel(Player player) {
        Cast cast = ACTIVE.remove(player.getUUID());
        if (cast != null) broadcast(cast.level, cast.center, new End(player.getId()));
    }

    private static void broadcast(ServerLevel level, Vec3 near, CustomPacketPayload payload) {
        for (ServerPlayer player : level.players()) {
            // test players and bots never agreed to receive the mod's messages
            if (player.position().distanceToSqr(near) < 96 * 96 && player.connection.hasChannel(payload.type())) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, 2f, pitch);
    }

    /** Who the art may harm: not the caster, their pets or shades, traders, or players they cannot fight. */
    private static List<LivingEntity> targets(Cast cast, double radius) {
        Player caster = cast.caster;
        return cast.level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(cast.center, radius * 2, radius * 2, radius * 2),
                e -> {
                    if (e == caster || !e.isAlive() || e.position().distanceTo(cast.center) > radius) return false;
                    if (e instanceof ArmorStand || e instanceof AbstractVillager) return false;
                    if (e instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID())) return false;
                    if (e instanceof SoulBanner.Shade shade && shade.getTarget() != caster) return false;
                    if (e instanceof Player other) {
                        return !other.isCreative() && !other.isSpectator() && caster.canHarmPlayer(other);
                    }
                    return true;
                });
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (Iterator<Cast> it = ACTIVE.values().iterator(); it.hasNext(); ) {
            Cast cast = it.next();
            Player caster = cast.caster;
            if (!caster.isAlive() || caster.isRemoved() || caster.level() != cast.level) {
                it.remove();
                broadcast(cast.level, cast.center, new End(caster.getId()));
                continue;
            }
            int age = ++cast.age;
            if (age == VORTEX) sound(cast.level, cast.center, SoundEvents.WARDEN_SONIC_CHARGE, 0.7f);
            if (age >= VORTEX && age < SLASH) {
                pull(cast);
                lift(cast);
            }
            if (age == SLASH) {
                caster.setDeltaMovement(cast.forward.x * 0.9, 0.15, cast.forward.z * 0.9);
                caster.hurtMarked = true;
                caster.fallDistance = 0;
                sound(cast.level, caster.position(), SoundEvents.TRIDENT_THUNDER.value(), 1.6f);
            }
            if (age == DETONATE) {
                detonate(cast);
                crater(cast);
            }
            if (age >= END) it.remove();
        }
    }

    /** Tears a few blocks loose each tick. */
    private static void lift(Cast cast) {
        List<Long> positions = new ArrayList<>();
        List<Integer> states = new ArrayList<>();
        while (positions.size() < LIFT_PER_TICK && cast.lifted < MAX_LIFTED && cast.next < cast.loose.size()) {
            BlockPos pos = cast.loose.get(cast.next++);
            BlockState state = cast.level.getBlockState(pos);
            if (!breakable(cast, pos, state)) continue;
            cast.level.removeBlock(pos, false);
            positions.add(pos.asLong());
            states.add(Block.getId(state));
            cast.lifted++;
        }
        if (!positions.isEmpty()) {
            broadcast(cast.level, cast.center, new Lifted(cast.caster.getId(), positions, states));
        }
    }

    /** A ragged bowl under the detonation. Nothing drops: the void takes it. */
    private static void crater(Cast cast) {
        BlockPos middle = BlockPos.containing(cast.center.x, cast.center.y - 3, cast.center.z);
        double wide = CRATER_RADIUS * might(cast);
        int r = (int) wide, d = (int) CRATER_DEPTH;
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-r, -d, -r), middle.offset(r, d, r))) {
            double x = (pos.getX() - middle.getX()) / wide;
            double y = (pos.getY() - middle.getY()) / CRATER_DEPTH;
            double z = (pos.getZ() - middle.getZ()) / wide;
            if (x * x + y * y + z * z > 0.85 + cast.level.getRandom().nextDouble() * 0.3) continue;
            BlockState state = cast.level.getBlockState(pos);
            if (breakable(cast, pos, state)) cast.level.removeBlock(pos, false);
        }
    }

    /** How much the caster's foundation widens and strengthens the Eclipse. */
    private static float might(Cast cast) {
        return Foundation.might(Cultivation.of(cast.caster));
    }

    /** Draws everything inward along a spiral, biting a little as it goes. */
    private static void pull(Cast cast) {
        for (LivingEntity target : targets(cast, PULL_RADIUS)) {
            Vec3 in = cast.center.subtract(target.position().add(0, target.getBbHeight() / 2, 0));
            Vec3 turn = new Vec3(-in.z, 0, in.x).normalize();
            double grip = 1 - 0.5 * target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            Vec3 velocity = in.normalize().scale(Math.min(0.3, in.length() * 0.08)).add(turn.scale(0.2)).scale(grip);
            target.setDeltaMovement(velocity);
            target.hurtMarked = true;
            target.fallDistance = 0;
            if (cast.age % 10 == 0) target.hurt(cast.caster.damageSources().playerAttack(cast.caster), 2);
        }
    }

    private static void detonate(Cast cast) {
        List<Integer> survivors = new ArrayList<>();
        float strength = might(cast) * DaoPath.shockwave(Cultivation.of(cast.caster));
        for (LivingEntity target : targets(cast, BLAST_RADIUS * strength)) {
            target.invulnerableTime = 0;
            boolean[] landed = {false};
            DaoPath.art(() -> landed[0] = target.hurt(
                    cast.caster.damageSources().playerAttack(cast.caster), BLAST_DAMAGE * strength));
            if (!landed[0]) continue;
            Vec3 away = target.position().subtract(cast.center);
            target.knockback(2.5, -away.x, -away.z);
            target.hurtMarked = true;
            if (target.isAlive()) {
                target.addEffect(new MobEffectInstance(VOID_SCAR, 160), cast.caster);
                survivors.add(target.getId());
            }
        }
        if (!survivors.isEmpty()) broadcast(cast.level, cast.center, new Marked(survivors));
        sound(cast.level, cast.center, SoundEvents.WARDEN_SONIC_BOOM, 0.6f);
        sound(cast.level, cast.center, SoundEvents.GENERIC_EXPLODE.value(), 0.6f);
    }

    /** Sneak and right click with a sword. Runs on both sides so the client does not also start a parry. */
    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || Mastery.weapon(event.getItemStack()) != Mastery.Weapon.SWORD) return;
        Cultivation c = !event.getLevel().isClientSide ? Cultivation.of(player)
                : Network.client == null ? null : Network.client.data();
        if (c == null || !c.knows(Skills.Skill.VOID_ECLIPSE)) return;
        if (!event.getLevel().isClientSide) cast(player);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().hasEffect(VOID_SCAR)) event.setAmount(event.getAmount() * 1.25f);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        cancel(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }
}

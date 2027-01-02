package com.immortalpath;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Every sound of the mod, and the one way to play them. How loud each is lives in {@code gen_sounds.py}, which writes
 * sounds.json, so play them at full volume. The recordings come from {@code gen_audio.py}.
 *
 * <p>Some hold a whole wind-up and the blow after it. Those are started as the attack begins, through
 * {@link #windup}, and {@link #hush} cuts them short if the attack never lands.
 */
public enum ImmortalSounds {
    // name, range, how far the pitch wanders, fewest ticks between two from one source, what plays if the file is gone
    SHEAR("firmament_shear",40,.1f,6,SoundEvents.GLASS_BREAK),
    RELIC("relic_resonance",256,0,0,SoundEvents.BEACON_ACTIVATE),
    RECALL("historical_recall",48,0,0,SoundEvents.AMETHYST_BLOCK_RESONATE),
    THUNDER_AMBIENT("boss.thunder.ambient", 48, 0, 0, null),
    SOLAR_GATE("solar.gate", 76, .03f, 14, SoundEvents.BELL_RESONATE),
    SOLAR_HAMMER("solar.hammer", 52, .09f, 6, SoundEvents.ANVIL_LAND),
    SOLAR_WIND("solar.wind", 40, .08f, 5, SoundEvents.FIRECHARGE_USE),
    SOLAR_LAW("solar.law", 90, 0, 40, SoundEvents.WARDEN_HEARTBEAT),
    STAR_HUNT("star.hunt", 40, .13f, 9, SoundEvents.RAVAGER_ROAR),
    STAR_DOMAIN("star.domain", 96, 0, 60, SoundEvents.WARDEN_HEARTBEAT),
    STAR_CRYSTAL("star.crystal", 22, .05f, 80, SoundEvents.AMETHYST_BLOCK_CHIME),
    THUNDER_TELEGRAPH("boss.thunder.telegraph", 48, 0.03f, 6, SoundEvents.BEACON_POWER_SELECT),
    THUNDER_PALM("boss.thunder.palm", 48, 0.08f, 4, SoundEvents.LIGHTNING_BOLT_IMPACT),
    THUNDER_PILLAR("boss.thunder.pillar", 48, 0.08f, 3, SoundEvents.LIGHTNING_BOLT_IMPACT),
    THUNDER_PHASE2("boss.thunder.phase2", 64, 0, 40, SoundEvents.BELL_BLOCK),
    THUNDER_GUARD("boss.thunder.guard_clang", 48, 0.05f, 6, SoundEvents.BELL_BLOCK),
    TIGER_AMBIENT("boss.tiger.ambient", 48, 0, 0, null),
    TIGER_COMBO("boss.tiger.combo_hit", 40, 0.08f, 3, SoundEvents.PLAYER_ATTACK_STRONG),
    TIGER_ROAR("boss.tiger.roar", 56, 0.05f, 10, SoundEvents.RAVAGER_ROAR),
    TIGER_STOMP("boss.tiger.stomp", 48, 0.08f, 5, SoundEvents.ANVIL_LAND),
    TIGER_PHASE2("boss.tiger.phase2", 64, 0, 40, SoundEvents.AMETHYST_BLOCK_CHIME),
    TIGER_ULTIMATE("boss.tiger.ultimate", 64, 0, 40, SoundEvents.BELL_RESONATE),
    GHOST_AMBIENT("boss.ghost.ambient", 48, 0, 0, null),
    GHOST_DRAIN("boss.ghost.pipa_drain", 48, 0.05f, 10, SoundEvents.BELL_RESONATE),
    GHOST_SUMMON("boss.ghost.summon", 48, 0, 20, SoundEvents.SKELETON_AMBIENT),
    GHOST_PHASE2("boss.ghost.phase2_snap", 64, 0, 40, SoundEvents.FIRECHARGE_USE),
    GHOST_DASH("boss.ghost.sword_dash", 48, 0.08f, 4, SoundEvents.BLAZE_SHOOT),
    GHOST_AMBUSH("boss.ghost.ambush_pierce", 64, 0, 40, SoundEvents.PLAYER_ATTACK_CRIT),
    GHOST_ULTIMATE("boss.ghost.ultimate", 64, 0, 40, SoundEvents.WARDEN_SONIC_BOOM),
    SURUHTRA_CLEAVE("boss.suruhtra.cleave", 56, 0.03f, 10, SoundEvents.BLAZE_SHOOT),
    SURUHTRA_SLAM("boss.suruhtra.slam", 64, 0.03f, 10, SoundEvents.ANVIL_LAND),
    SURUHTRA_WALL("boss.suruhtra.magma_wall", 48, 0.05f, 10, SoundEvents.LAVA_POP),
    SURUHTRA_PHASE2("boss.suruhtra.phase2", 72, 0, 40, SoundEvents.RAVAGER_ROAR),
    SURUHTRA_ULTIMATE("boss.suruhtra.ultimate", 80, 0, 40, SoundEvents.LIGHTNING_BOLT_THUNDER),
    PARRY("combat.parry_success", 24, 0.04f, 2, SoundEvents.ANVIL_LAND),
    POSTURE_BREAK("combat.posture_break", 40, 0.03f, 10, SoundEvents.SHIELD_BREAK),
    VOID_STEP("combat.void_step", 16, 0.08f, 2, SoundEvents.BREEZE_JUMP),
    INTENT("combat.intent_flash", 16, 0.02f, 8, SoundEvents.AMETHYST_BLOCK_CHIME),
    HEART_DEMON("boss.heart_demon.spawn", 32, 0, 20, SoundEvents.WARDEN_HEARTBEAT),
    TRIBULATION_CHARGE("tribulation.thunder_charge", 48, 0, 4, SoundEvents.BEACON_ACTIVATE),
    TRIBULATION_FINAL("tribulation.final_bolt", 96, 0, 20, SoundEvents.LIGHTNING_BOLT_THUNDER),
    BREAKTHROUGH("progression.breakthrough", 32, 0, 20, SoundEvents.PLAYER_LEVELUP),
    VOID_STORM("void.spatial_storm", 64, 0.04f, 20, SoundEvents.BREEZE_WIND_CHARGE_BURST.value()),
    VOID_SHRIEK("void.creature_shriek", 48, 0.12f, 8, SoundEvents.PHANTOM_SWOOP),
    VOID_BURST("void.tribulation_burst", 48, 0.08f, 2, SoundEvents.LIGHTNING_BOLT_IMPACT),
    VOID_ABYSS("void.abyss_warning", 96, 0, 20, SoundEvents.WARDEN_AMBIENT),
    SURTR_RIP("void.surtr_rip", 128, 0, 20, SoundEvents.LIGHTNING_BOLT_THUNDER),
    SURTR_ROAR("void.surtr_roar", 128, 0, 20, SoundEvents.RAVAGER_ROAR),
    SURTR_SLAM("void.surtr_slam", 96, 0.05f, 6, SoundEvents.ANVIL_LAND),
    BARRIER_SHATTER("void.barrier_shatter", 128, 0, 10, SoundEvents.GLASS_BREAK),
    VOID_CRUSH("void.instant_crush", 48, 0, 10, SoundEvents.WARDEN_SONIC_BOOM),
    SHIP_GROAN("ship.wood_groan", 40, 0.06f, 40, SoundEvents.WOOD_BREAK),
    WARD_CRACK("ship.ward_crack", 64, 0.04f, 10, SoundEvents.GLASS_BREAK),
    WARD_SHATTER("ship.ward_shatter", 96, 0, 20, SoundEvents.GLASS_BREAK),
    QING_SEALS("boss.nirvana.seals_break", 200, 0, 20, SoundEvents.GLASS_BREAK),
    QING_WIND("boss.nirvana.wind_howl", 200, 0.03f, 20, SoundEvents.BREEZE_WIND_CHARGE_BURST.value()),
    QING_RAIN("boss.nirvana.rain_swords", 200, 0.03f, 20, SoundEvents.TRIDENT_RIPTIDE_3.value()),
    QING_ARSENAL("boss.nirvana.arsenal_slaughter", 200, 0.02f, 20, SoundEvents.WARDEN_ROAR),
    QING_MOON("boss.nirvana.dark_moon_hum", 256, 0, 20, SoundEvents.WARDEN_AMBIENT),
    QING_CLEAR("boss.nirvana.clear_skies_snap", 256, 0, 20, SoundEvents.LIGHTNING_BOLT_IMPACT),
    QING_ICE("boss.nirvana.ice_seal_freeze", 256, 0.02f, 20, SoundEvents.GLASS_BREAK),
    QING_EXTINCTION("boss.nirvana.heaven_extinction", 320, 0, 20, SoundEvents.LIGHTNING_BOLT_THUNDER);

    /** Ticks of warning inside {@link #TRIBULATION_CHARGE} at its own speed. */
    private static final int CHARGE = 36;
    static final int AMBUSH_LEAD = 8, SURUHTRA_LEAD = 4;

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ImmortalPath.MODID);

    public final ResourceLocation id;
    public final float range;
    final float wander;
    final int gap;
    final SoundEvent spare;
    private DeferredHolder<SoundEvent, SoundEvent> event;

    static {
        for (ImmortalSounds sound : values()) {
            sound.event = SOUNDS.register(sound.id.getPath(), () -> SoundEvent.createFixedRangeEvent(sound.id, sound.range));
        }
    }

    ImmortalSounds(String name, float range, float wander, int gap, SoundEvent spare) {
        this.id = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name);
        this.range = range;
        this.wander = wander;
        this.gap = gap;
        this.spare = spare;
    }

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    public SoundEvent get() {
        return event.get();
    }

    /** A sound still leading up to its blow. */
    private record Pending(ImmortalSounds sound, long until) {}

    // server thread only; both let go of an entity with the entity
    private static final Map<Entity, EnumMap<ImmortalSounds, Long>> LAST = new WeakHashMap<>();
    private static final Map<Entity, Pending> PENDING = new WeakHashMap<>();

    /** A little higher or lower each time, so that a string of blows never sounds like a machine. */
    float pitch(Level level) {
        return 1 + (level.random.nextFloat() * 2 - 1) * wander;
    }

    /** At its source's own place. False if it held its tongue because it has only just sounded. */
    public boolean play(Entity from) {
        return play(from, from.position());
    }

    /** From this source but heard elsewhere: where its lightning falls. */
    public boolean play(Entity from, Vec3 at) {
        if (from.level().isClientSide || !ready(from)) return false;
        from.level().playSound(null, at.x, at.y, at.z, get(), from.getSoundSource(), 1, pitch(from.level()));
        return true;
    }

    /** For a sound that ends in a blow `ticks` from now. */
    public void windup(Entity from, int ticks) {
        if (play(from)) PENDING.put(from, new Pending(this, from.level().getGameTime() + ticks));
    }

    /** The blow will not come: whatever was leading up to it stops. What has already landed rings on. */
    public static void hush(Entity from) {
        Pending pending = PENDING.remove(from);
        if (pending == null || from.level().getGameTime() >= pending.until
                || !(from.level() instanceof ServerLevel level)) return;
        var stop = new ClientboundStopSoundPacket(pending.sound.id, from.getSoundSource());
        double reach = pending.sound.range + 16;
        for (ServerPlayer player : level.players()) {
            if (player.connection != null && player.distanceToSqr(from) < reach * reach) player.connection.send(stop);
        }
    }

    /** What is leading up to a blow just now, or null. */
    static ImmortalSounds pending(Entity from) {
        Pending pending = PENDING.get(from);
        return pending == null || from.level().getGameTime() >= pending.until ? null : pending.sound;
    }

    /** Heaven gathers for `ticks`, and the whine peaks as the bolt lands. */
    static void charge(Level level, Entity under, Vec3 at, int ticks) {
        if (!TRIBULATION_CHARGE.ready(under)) return;
        level.playSound(null, at.x, at.y, at.z, TRIBULATION_CHARGE.get(), SoundSource.WEATHER, 1,
                Math.clamp(CHARGE / (float) Math.max(1, ticks), 0.5f, 2));
    }

    private boolean ready(Entity from) {
        long now = from.level().getGameTime();
        var heard = LAST.computeIfAbsent(from, e -> new EnumMap<>(ImmortalSounds.class));
        Long last = heard.get(this);
        if (last != null && now >= last && now - last < gap) return false;
        heard.put(this, now);
        return true;
    }
}

package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The move sets of bosses and mini bosses. A move is a string of beats; every beat marks where it will land
 * before it does, in white if it can be parried and in red if it can only be avoided. Each champion has its
 * ordinary moves, one that is its own, and an ultimate it unleashes once badly hurt.
 */
public class Moves {
    public enum Shape {
        /** size = reach, extra = cosine of the half angle. */
        CONE,
        /** size = radius about itself. */
        CIRCLE,
        /** size = outer radius, extra = the safe radius inside. */
        RING,
        /** size = length, extra = half width. */
        LINE,
        /** size = radius about a marked spot; extra = how many further spots are scattered around the foe. */
        SPOT
    }

    public enum After { NONE, BURN, CHILL, POISON, BLEED, STUN, THROW, PUSH, BOLT, PULL }

    /** One blow. jumpable blows miss whoever is off the ground; blink appears behind the foe first. */
    public record Beat(int windup, Shape shape, double size, double extra, float power, boolean parry,
                       boolean jumpable, double lunge, boolean blink, After after) {
        Beat jumps() {
            return new Beat(windup, shape, size, extra, power, false, true, lunge, blink, after);
        }

        Beat lunge(double speed) {
            return new Beat(windup, shape, size, extra, power, parry, jumpable, speed, blink, after);
        }

        Beat blinks() {
            return new Beat(windup, shape, size, extra, power, parry, jumpable, lunge, true, after);
        }

        Beat then(After effect) {
            return new Beat(windup, shape, size, extra, power, parry, jumpable, lunge, blink, effect);
        }
    }

    public record Move(String name, int recover, double from, double to, List<Beat> beats) {}

    public record Set(List<Move> moves, Move unique, Move ultimate, int poise) {}

    // ---- building blocks: "cut" can be parried, "burst" cannot ----

    private static Beat cut(int windup, double reach, double cos, float power) {
        return new Beat(windup, Shape.CONE, reach, cos, power, true, false, 0, false, After.NONE);
    }

    private static Beat thrust(int windup, double length, float power) {
        return new Beat(windup, Shape.LINE, length, 1.2, power, true, false, length / 6, false, After.NONE);
    }

    private static Beat sweep(int windup, double radius, float power) {
        return new Beat(windup, Shape.CIRCLE, radius, 0, power, true, false, 0, false, After.NONE);
    }

    private static Beat burst(int windup, double radius, float power) {
        return new Beat(windup, Shape.CIRCLE, radius, 0, power, false, false, 0, false, After.NONE);
    }

    private static Beat ring(int windup, double safe, double radius, float power) {
        return new Beat(windup, Shape.RING, radius, safe, power, false, false, 0, false, After.NONE);
    }

    private static Beat spot(int windup, double radius, int scattered, float power) {
        return new Beat(windup, Shape.SPOT, radius, scattered, power, false, false, 0, false, After.NONE);
    }

    private static Beat line(int windup, double length, double half, float power) {
        return new Beat(windup, Shape.LINE, length, half, power, false, false, 0, false, After.NONE);
    }

    private static Move move(String name, int recover, double from, double to, Beat... beats) {
        return new Move(name, recover, from, to, List.of(beats));
    }

    /**
     * The heart mirror's moves for one cultivator: its own strings, then an echo of each art they know and of the
     * weapon they hold, with the Void-Severing Eclipse as its ultimate if they have it.
     */
    static Set mirrorSet(int learned, ItemStack held) {
        Set base = SETS.get("heart_mirror");
        List<Move> moves = new ArrayList<>(base.moves);
        if (knows(learned, Skills.Skill.REED_STEP)) moves.add(move("echo_reed", 22, 3, 9, thrust(14, 7, 0.9f)));
        if (knows(learned, Skills.Skill.QUARRY_PALM)) {
            moves.add(move("echo_quarry", 24, 0, 4, cut(14, 4, 0.5, 1.2f).then(After.PUSH)));
        }
        if (knows(learned, Skills.Skill.QI_EDGE) || knows(learned, Skills.Skill.SEVERING_ARC)) {
            moves.add(move("echo_arc", 26, 0, 8, cut(16, 9, 0.6, 1.1f)));
        }
        if (knows(learned, Skills.Skill.GALE_THRUST)) moves.add(move("echo_thrust", 26, 2, 10, thrust(14, 10, 1.2f)));
        if (knows(learned, Skills.Skill.GALE_FAN) || knows(learned, Skills.Skill.TURNING_CANOPY)) {
            moves.add(move("echo_fan", 26, 0, 5, sweep(16, 5, 1f).then(After.PUSH)));
        }
        if (knows(learned, Skills.Skill.HUNTING_STAR)) moves.add(move("echo_star", 30, 5, 14, line(18, 14, 1, 1.1f)));
        if (knows(learned, Skills.Skill.THUNDER_PALM)) {
            moves.add(move("echo_thunder", 30, 3, 12, line(20, 12, 1.5, 1.2f).then(After.BOLT)));
        }
        if (knows(learned, Skills.Skill.SEVEN_THUNDERS)) {
            moves.add(move("echo_seven", 36, 0, 16, spot(20, 2, 5, 0.9f).then(After.BOLT)));
        }
        if (held.is(Arsenal.MOLTEN_GREATSWORD.get()) || held.is(Arsenal.THUNDER_GREATSWORD.get())) {
            moves.add(move("echo_flame", 34, 0, 8, cut(18, 8, 0.5, 1.2f).then(After.BURN)));
        }
        if (held.is(Arsenal.SPIRIT_PIPA.get())) {
            moves.add(move("echo_pipa", 26, 0, 9, cut(16, 9, 0.75, 0.9f).then(After.CHILL)));
        }
        Move ultimate = knows(learned, Skills.Skill.VOID_ECLIPSE)
                ? move("echo_eclipse", 50, 0, 9, burst(50, 6, 1.8f)) : base.ultimate;
        return new Set(List.copyOf(moves), base.unique, ultimate, base.poise);
    }

    private static boolean knows(int learned, Skills.Skill skill) {
        return (learned & 1 << skill.ordinal()) != 0;
    }

    /** What a fighter has to do to draw out a master's hidden move. */
    public enum Trigger { BEHIND, FAR, CLOSE, PARRIED, ROLLED, LOW }

    public record Hidden(Trigger trigger, Move move) {}

    /** Never used in ordinary turns: each answers one habit of the challenger. */
    private static final Map<String, List<Hidden>> HIDDEN = Map.of(
            "sect_master", List.of(
                    // circling to his back
                    new Hidden(Trigger.BEHIND, move("staff_reverse", 30, 0, 5, burst(14, 3.8, 1.2f).then(After.PUSH))),
                    // waiting far off to recover
                    new Hidden(Trigger.FAR, move("dao_flying_ember", 34, 8, 22, line(24, 22, 1.2, 1.4f).then(After.BURN))),
                    // parrying well: a long held feint, then the staff
                    new Hidden(Trigger.PARRIED, move("twin_fang", 30, 0, 5, cut(30, 4.2, 0.3, 1.1f), sweep(9, 4.5, 1.2f)))),
            "frost_elder", List.of(new Hidden(Trigger.ROLLED,
                    move("mirror_step", 26, 0, 14, cut(16, 4, 0.2, 1.2f).blinks().then(After.CHILL)))),
            "iron_elder", List.of(new Hidden(Trigger.CLOSE,
                    move("mountain_palm", 28, 0, 4, burst(14, 3.5, 1.4f).then(After.THROW)))),
            "lantern_elder", List.of(new Hidden(Trigger.BEHIND,
                    move("snuffed_light", 30, 0, 6, ring(18, 2, 6, 1.3f).then(After.CHILL)))));

    public static List<Hidden> hidden(String name) {
        return HIDDEN.getOrDefault(name, List.of());
    }

    /** The Four-Axis Inspectors and the Beast Alliance's champion. */
    private static final Map<String, Set> TRIBES = Map.of(
            // the Inspector: measured seals; stand inside the axis ring or beyond it
            "four_axis_inspector", new Set(List.of(
                    move("seal_thrust", 24, 2, 8, thrust(16, 8, 1f)),
                    move("register_strike", 22, 0, 4.5, cut(14, 4, 0.4, 0.8f), cut(12, 4, 0.4, 1f))),
                    move("four_axis_seal", 34, 0, 10, ring(24, 3.5, 9, 1.2f), burst(14, 3.5, 1.2f)),
                    move("heaven_writ", 55, 0, 16, spot(28, 2.2, 3, 1.2f).then(After.BOLT), spot(12, 2.2, 3, 1.2f).then(After.BOLT),
                            ring(16, 4, 12, 1.4f)), 3),
            // the champion: the tail comes after the fist, so do not roll early
            "alliance_champion", new Set(List.of(
                    move("dragon_fist", 28, 0, 5, cut(16, 4, 0.4, 0.9f), cut(9, 4, 0.4, 0.9f), sweep(18, 5, 1.2f).then(After.PUSH)),
                    move("horn_charge", 32, 5, 14, thrust(22, 12, 1.4f).then(After.PUSH)),
                    move("tail_lash", 26, 0, 6, ring(18, 2, 6.5, 1f))),
                    move("bone_mountain", 36, 3, 14, spot(24, 3.5, 0, 1.5f).then(After.THROW), burst(14, 5, 1.2f).jumps()),
                    move("ancestor_roar", 60, 0, 18, burst(30, 5, 1.3f).then(After.PUSH), ring(14, 5, 11, 1.4f).jumps(),
                            thrust(16, 12, 1.8f)), 4));

    private static final Map<String, Set> SETS = Map.of(
            // the Cinder Gate Master: fire root, a dao in one stance and an iron staff in the other
            "sect_master", new Set(List.of(
                    move("dao_cleave", 24, 0, 4.5, cut(18, 4, 0.4, 0.9f), cut(10, 4, 0.4, 1f).then(After.BURN)),
                    move("staff_sweep", 28, 0, 4.5, sweep(20, 4.5, 1f).then(After.PUSH)),
                    move("staff_slam", 30, 0, 6, line(22, 6, 1.4, 1.3f).then(After.STUN)),
                    move("dao_rush", 26, 4, 11, thrust(20, 9, 1.2f)),
                    // spiritual arts of the fire root: no parry answers flame
                    move("art_fire_pillars", 30, 3, 20, spot(24, 2, 3, 1.1f).then(After.BURN)),
                    move("art_flame_serpent", 30, 3, 14, line(22, 14, 1.3, 1.2f).then(After.BURN))),
                    move("dao_cinder_trail", 30, 2, 12, thrust(16, 9, 0.8f).then(After.BURN), burst(14, 4, 1.2f).then(After.BURN)),
                    move("furnace_heaven", 50, 0, 20, burst(30, 4, 1.4f).then(After.BURN),
                            ring(16, 4, 8, 1.4f).then(After.BURN), ring(16, 8, 13, 1.4f).then(After.BURN),
                            burst(20, 5, 1.6f).then(After.THROW)), 3),
            // the heart demon's shadow: your own cuts, and a step that lands behind you
            "heart_mirror", new Set(List.of(
                    move("mirror_cross", 22, 0, 4.5, cut(16, 4, 0.3, 0.8f), cut(9, 4, 0.3, 0.9f)),
                    move("mirror_lunge", 28, 3, 10, thrust(18, 8, 1.1f)),
                    move("shadow_step", 26, 4, 16, cut(16, 3.5, 0.3, 1f).blinks())),
                    move("shadow_twin", 30, 0, 16, cut(16, 3.5, 0.3, 0.8f).blinks(), cut(10, 3.5, 0.3, 0.8f).blinks()),
                    move("self_against_self", 50, 0, 20, cut(20, 4, 0.3, 0.8f).blinks(), cut(10, 4, 0.3, 0.8f).blinks(),
                            burst(24, 4.5, 1.3f)), 2),
            // Matron Bai: distance, cold, and suddenly at your back
            "frost_elder", new Set(List.of(
                    move("fan_waves", 22, 0, 9, cut(16, 8, 0.75, 0.7f).then(After.CHILL), cut(10, 8, 0.75, 0.7f).then(After.CHILL),
                            cut(12, 9, 0.85, 1f).then(After.CHILL)),
                    move("frost_step", 24, 3, 16, cut(14, 3.5, 0.3, 1.2f).blinks()),
                    move("ice_ring", 28, 0, 4, burst(18, 4.5, 1f).then(After.CHILL))),
                    move("hundred_petals", 30, 0, 20, spot(20, 2, 2, 0.9f), spot(9, 2, 2, 0.9f), spot(9, 2, 2, 0.9f),
                            spot(9, 2, 2, 0.9f)),
                    move("winter_lotus", 50, 0, 20, ring(34, 5, 14, 1.5f).then(After.CHILL),
                            burst(14, 5, 1.6f).then(After.CHILL), ring(14, 5, 14, 1.5f).then(After.STUN)), 3),
            // Elder Shi: weight and patience; his quakes are jumped, not rolled
            "iron_elder", new Set(List.of(
                    move("staff_triple", 24, 0, 4.5, cut(16, 4.5, 0.2, 0.8f), cut(9, 4.5, 0.2, 0.8f),
                            cut(16, 5, 0.6, 1.4f).then(After.STUN)),
                    move("guard_charge", 30, 4, 14, thrust(22, 12, 1.4f).then(After.PUSH)),
                    move("mountain_drop", 34, 4, 12, spot(24, 3.5, 0, 1.5f).then(After.THROW))),
                    move("stone_pillars", 30, 3, 16, spot(18, 1.8, 4, 1.1f).then(After.THROW),
                            spot(12, 1.8, 4, 1.1f).then(After.THROW)),
                    move("mountain_collapse", 60, 0, 20, burst(30, 6, 1.4f).jumps(), ring(14, 5, 10, 1.4f).jumps(),
                            ring(11, 9, 15, 1.4f).jumps(), burst(24, 7, 1.8f).jumps().then(After.STUN)), 4),
            // the bandit chieftain: quick, dirty, never where you left them
            "bandit_chieftain", new Set(List.of(
                    move("three_cuts", 20, 0, 4, cut(14, 3.5, 0.3, 0.8f), cut(8, 3.5, 0.3, 0.8f), cut(12, 4, 0.5, 1.2f)),
                    move("throwing_knife", 18, 5, 16, new Beat(18, Shape.LINE, 14, 0.8, 0.9f, true, false, 0, false, After.BLEED)),
                    move("low_lunge", 24, 3, 8, thrust(16, 7, 1.2f))),
                    move("smoke_and_knife", 26, 0, 14, cut(16, 3, 0.2, 1.6f).blinks().then(After.BLEED)),
                    move("red_banner", 44, 0, 14, cut(20, 4, 0.3, 0.9f).blinks(), cut(9, 4, 0.3, 0.9f).blinks(),
                            cut(9, 4, 0.3, 0.9f).blinks(), thrust(14, 9, 1.2f), burst(20, 4.5, 1.6f)), 2),
            // the python: reach and venom; its coil is its own act
            "jade_python", new Set(List.of(
                    move("tail_sweep", 30, 0, 5, burst(20, 5.5, 1.1f).then(After.PUSH)),
                    move("fang_strike", 22, 0, 6, cut(16, 5, 0.7, 1.3f).then(After.POISON))),
                    move("venom_rain", 30, 4, 18, spot(20, 2.2, 3, 0.8f).then(After.POISON),
                            spot(12, 2.2, 3, 0.8f).then(After.POISON)),
                    move("devouring_spiral", 60, 0, 18, ring(32, 6, 12, 1.3f).then(After.PUSH),
                            burst(16, 6, 1.6f).then(After.POISON), thrust(18, 12, 1.8f).jumps()), 3),
            // the thunderbird: everything comes from above
            "thunderbird", new Set(List.of(
                    move("wing_gale", 24, 0, 16, new Beat(20, Shape.CONE, 16, 0.7, 0.8f, false, false, 0, false, After.PUSH)),
                    move("talon_rake", 26, 0, 14, thrust(22, 14, 1.3f))),
                    move("storm_step", 30, 0, 24, spot(18, 2.5, 0, 1.2f).then(After.BOLT),
                            spot(10, 2.5, 0, 1.2f).then(After.BOLT), spot(10, 2.5, 0, 1.2f).then(After.BOLT)),
                    move("heavens_net", 60, 0, 30, spot(30, 2.5, 6, 1.3f).then(After.BOLT),
                            spot(14, 2.5, 7, 1.3f).then(After.BOLT), spot(14, 2.5, 8, 1.3f).then(After.BOLT),
                            spot(22, 4, 0, 1.8f).then(After.BOLT)), 3),
            // the tyrant: slow, enormous, and unforgiving
            "stoneback_tyrant", new Set(List.of(
                    move("backhand", 26, 0, 5, cut(20, 5, 0.1, 1.2f).then(After.PUSH)),
                    move("boulder_hurl", 30, 7, 22, spot(26, 3, 1, 1.3f).then(After.STUN))),
                    move("bull_rush", 36, 5, 16, thrust(24, 14, 1.5f).jumps().then(After.THROW)),
                    move("cave_in", 70, 0, 20, burst(32, 6, 1.4f).jumps(), spot(16, 2.5, 8, 1.2f),
                            ring(16, 6, 14, 1.5f).jumps(), spot(14, 2.5, 8, 1.2f),
                            burst(26, 9, 2f).jumps().then(After.THROW)), 4),
            // Lantern Keeper Wen: yin root; her ghost fires hang where you meant to stand
            "lantern_elder", new Set(List.of(
                    move("hook_and_pole", 24, 0, 5, cut(16, 4.5, 0.2, 1f).then(After.BLEED), sweep(12, 4.5, 1f)),
                    move("ghost_fires", 28, 3, 20, spot(20, 2, 5, 0.9f).then(After.CHILL)),
                    move("soul_drag", 30, 4, 14, line(22, 14, 1.3, 0.8f).then(After.PULL))),
                    move("lantern_procession", 34, 0, 20, spot(18, 1.8, 5, 0.8f), spot(10, 1.8, 5, 0.8f), spot(10, 1.8, 5, 0.8f),
                            burst(18, 4.5, 1.2f)),
                    move("night_of_ten_thousand", 60, 0, 20, ring(32, 4, 12, 1.3f).then(After.CHILL),
                            spot(14, 2.2, 10, 1.3f), line(14, 14, 2, 1.2f).then(After.PULL), burst(24, 6, 1.7f)), 3));

    @Nullable
    public static Set set(String name) {
        return TRIBES.containsKey(name) ? TRIBES.get(name) : SETS.get(name);
    }

    // ---- a champion in the fight ----

    public static class Champion {
        private final Mob mob;
        public final Set set;
        private final ServerBossEvent bar;
        private final List<Vec3> spots = new ArrayList<>();
        private Move move;
        private Vec3 aim = new Vec3(0, 0, 1);
        private int beat, time, rest = 40, poise, staggered;
        private long nextUltimate, nextHidden;
        private boolean wasParried, walled, opened;
        private int behindFor, farFor, closeFor;
        private final List<Scorch> scorches = new ArrayList<>();

        private Champion(Mob mob, Set set, boolean boss) {
            this.mob = mob;
            this.set = set;
            bar = boss ? new ServerBossEvent(mob.getDisplayName(), BossEvent.BossBarColor.RED,
                    BossEvent.BossBarOverlay.NOTCHED_10) : null;
        }

        public Move move() {
            return move;
        }

        public boolean boss() {
            return bar != null;
        }

        /** Starts a move now, whatever the champion was doing. */
        public void begin(Move next, LivingEntity foe) {
            move = next;
            beat = 0;
            mob.getNavigation().stop();
            stance(next);
            if (next == set.ultimate) {
                nextUltimate = mob.level().getGameTime() + 500;
                sound(SoundEvents.ENDER_DRAGON_GROWL, 1.4f);
                particles(ParticleTypes.SOUL, mob.position().add(0, 1, 0), 60, 1.5);
            }
            prepare(foe);
        }

        private void prepare(LivingEntity foe) {
            Beat next = move.beats.get(beat);
            time = quicken(next.windup);
            if (next.blink) {
                Vec3 behind = foe.position().subtract(Vec3.directionFromRotation(0, foe.getYRot()).scale(2.2));
                particles(ParticleTypes.LARGE_SMOKE, mob.position().add(0, 1, 0), 20, 0.4);
                if (!mob.randomTeleport(behind.x, foe.getY(), behind.z, false)) mob.teleportTo(behind.x, foe.getY(), behind.z);
                particles(ParticleTypes.LARGE_SMOKE, mob.position().add(0, 1, 0), 20, 0.4);
            }
            turn(foe);
            spots.clear();
            if (next.shape == Shape.SPOT) {
                spots.add(foe.position());
                for (int i = 0; i < (int) next.extra; i++) {
                    spots.add(foe.position().add((mob.getRandom().nextDouble() - 0.5) * 12, 0,
                            (mob.getRandom().nextDouble() - 0.5) * 12));
                }
            }
            sound(next.parry ? SoundEvents.ARMOR_EQUIP_IRON.value() : SoundEvents.BEACON_ACTIVATE, next.parry ? 0.6f : 1.6f);
            cue(Choreo.GATHER, next, time);
            Intent.warn(mob, foe, next.parry, time);
        }

        /** The heart mirror keeps a faster tempo than anything else. */
        private int quicken(int ticks) {
            return mob instanceof HeartDemonEntity ? Math.round(ticks * HeartDemonEntity.TEMPO) : ticks;
        }

        private void cue(byte phase, Beat now, int ticks) {
            Choreo.send(mob, new Choreo.Cue(mob.getId(), phase, move.name, beat, ticks, (byte) now.shape.ordinal(),
                    (float) now.size, (float) now.extra, now.power, now.parry, floor(), aim, List.copyOf(spots)));
        }

        private Vec3 floor() {
            // a flyer's marks belong on the ground beneath its foe
            return mob.isNoGravity() && mob.getTarget() != null
                    ? new Vec3(mob.getX(), mob.getTarget().getY(), mob.getZ()) : mob.position();
        }

        /** The Cinder Gate Master changes weapon with the stance the move belongs to. */
        private void stance(Move next) {
            if (mob.getType() != SectContent.MASTER.get()) return;
            var weapon = next.name.startsWith("staff_") ? Arsenal.IRON_STAFF.get()
                    : next.name.startsWith("art_") || next == set.ultimate ? null : Arsenal.DAO.get();
            if (weapon == null || mob.getMainHandItem().is(weapon)) return;
            Foes.arm((net.minecraft.world.entity.monster.Monster) mob, weapon);
            sound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.8f);
        }

        private void turn(LivingEntity foe) {
            Vec3 way = foe.position().subtract(mob.position()).multiply(1, 0, 1);
            if (way.lengthSqr() < 0.01) return;
            aim = way.normalize();
            float yaw = (float) (Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90);
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
        }

        /** Whether a foe standing here would be struck by the beat that is being shown. */
        public boolean threatens(LivingEntity foe) {
            if (move == null) return false;
            Beat now = move.beats.get(beat);
            Vec3 to = foe.position().subtract(mob.position());
            Vec3 flat = to.multiply(1, 0, 1);
            if (now.shape != Shape.SPOT && Math.abs(to.y) > 12) return false;
            return switch (now.shape) {
                case CONE -> flat.length() <= now.size + 0.5
                        && (flat.lengthSqr() < 1 || flat.normalize().dot(aim) >= now.extra);
                case CIRCLE -> flat.length() <= now.size;
                case RING -> flat.length() > now.extra && flat.length() <= now.size;
                case LINE -> {
                    double along = flat.dot(aim);
                    yield along > -1 && along <= now.size && flat.subtract(aim.scale(along)).length() <= now.extra;
                }
                case SPOT -> spots.stream().anyMatch(s -> foe.position().subtract(s).multiply(1, 0, 1).length() <= now.size);
            };
        }

        /** Lands the beat now showing and moves on to the next. */
        public void strike() {
            if (move == null) return;
            Beat now = move.beats.get(beat);
            LivingEntity foe = mob.getTarget();
            List<LivingEntity> caught = new ArrayList<>(mob.level().getEntitiesOfClass(LivingEntity.class,
                    mob.getBoundingBox().inflate(32), e -> e != mob && e.isAlive()
                            && (e == foe || e instanceof Player p && !p.isCreative() && !p.isSpectator())));
            caught.removeIf(e -> !threatens(e) || now.jumpable && !e.onGround());
            float damage = (float) mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                    * now.power;
            show(now);
            cue(Choreo.STRIKE, now, beat + 1 >= move.beats.size() ? move.recover : 8);
            // fire stays where the master's trail and arts have passed
            if (mob.getType() == SectContent.MASTER.get() && now.after == After.BURN && now.shape == Shape.LINE) {
                scorch(mob.position(), aim, Shape.LINE, now.size, 0.9, 120);
            }
            if (mob instanceof HeartDemonEntity mirror) mirror.ruin(move.name, aim, now.size, spots);
            // a marked beat is over: the champion no longer counts as winding up, so its blow is let through
            time = -1;
            for (LivingEntity other : caught) {
                other.invulnerableTime = 0;
                boolean[] landed = new boolean[1];
                Runnable blow = () -> landed[0] = other.hurt(mob.damageSources().mobAttack(mob), damage);
                if (now.parry) blow.run();
                else Guard.unblockable(blow);
                if (landed[0]) afflict(other, now.after);
            }
            if (now.lunge > 0) {
                mob.setDeltaMovement(aim.x * now.lunge, 0.2, aim.z * now.lunge);
                mob.hurtMarked = true;
            }
            mob.swing(InteractionHand.MAIN_HAND);
            // a parry may have broken the champion's balance partway through
            if (move == null) return;
            if (++beat >= move.beats.size()) {
                // once wounded, the master's cleave runs straight on into the rush
                if (foe != null && move.name.equals("dao_cleave") && wounded()) {
                    move = set.moves.get(3);
                    beat = 0;
                    prepare(foe);
                    return;
                }
                // a wounded shadow does not stop at your cuts: it steps straight behind you
                if (foe != null && move.name.equals("mirror_cross") && wounded()) {
                    move = set.moves.get(2);
                    beat = 0;
                    prepare(foe);
                    return;
                }
                rest = quicken(move.recover);
                move = null;
            } else if (foe != null) {
                prepare(foe);
            } else {
                move = null;
            }
        }

        private void afflict(LivingEntity other, After after) {
            switch (after) {
                case BURN -> other.igniteForSeconds(4);
                case CHILL -> {
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2), mob);
                    other.setTicksFrozen(other.getTicksFrozen() + 80);
                }
                case POISON -> other.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1), mob);
                case BLEED -> other.addEffect(new MobEffectInstance(Arsenal.BLEEDING, 80), mob);
                case STUN -> other.addEffect(new MobEffectInstance(Arsenal.STUNNED, 30), mob);
                case THROW -> {
                    other.setDeltaMovement(other.getDeltaMovement().add(0, 0.75, 0));
                    other.hurtMarked = true;
                }
                case PUSH -> other.knockback(1.6, -aim.x, -aim.z);
                case PULL -> other.knockback(2.2, aim.x, aim.z);
                default -> {}
            }
        }

        /** The burst itself is drawn by the client; only real things happen here. */
        private void show(Beat now) {
            sound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f);
            if (now.after != After.BOLT || !(mob.level() instanceof ServerLevel server)) return;
            for (Vec3 at : spots) {
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(server);
                if (bolt != null) {
                    bolt.moveTo(at);
                    bolt.setVisualOnly(true);
                    server.addFreshEntity(bolt);
                }
            }
        }

        /** Draws the outline of where the beat will land. */
        private void mark(Beat now, ParticleOptions dust, double spacing) {
            Vec3 at = mob.position().add(0, 0.2, 0);
            // a flyer's marks belong on the ground beneath its foe
            if (mob.isNoGravity() && mob.getTarget() != null) at = new Vec3(at.x, mob.getTarget().getY() + 0.2, at.z);
            double facing = Math.atan2(aim.z, aim.x);
            switch (now.shape) {
                case CONE -> {
                    double half = Math.acos(Math.max(-1, Math.min(1, now.extra)));
                    arc(dust, at, now.size, facing - half, facing + half, spacing);
                    for (double d = spacing; d < now.size; d += spacing) {
                        for (double edge : new double[]{facing - half, facing + half}) {
                            particles(dust, at.add(Math.cos(edge) * d, 0, Math.sin(edge) * d), 1, 0);
                        }
                    }
                }
                case CIRCLE -> arc(dust, at, now.size, 0, Math.PI * 2, spacing);
                case RING -> {
                    arc(dust, at, now.extra, 0, Math.PI * 2, spacing);
                    arc(dust, at, now.size, 0, Math.PI * 2, spacing);
                    arc(dust, at, (now.extra + now.size) / 2, 0, Math.PI * 2, spacing * 2);
                }
                case LINE -> {
                    Vec3 side = new Vec3(-aim.z, 0, aim.x).scale(now.extra);
                    for (double d = 0; d <= now.size; d += spacing) {
                        particles(dust, at.add(aim.scale(d)).add(side), 1, 0);
                        particles(dust, at.add(aim.scale(d)).subtract(side), 1, 0);
                    }
                }
                case SPOT -> {
                    for (Vec3 spot : spots) arc(dust, spot.add(0, 0.2, 0), now.size, 0, Math.PI * 2, spacing);
                }
            }
        }

        private void arc(ParticleOptions dust, Vec3 at, double radius, double from, double to, double spacing) {
            int points = (int) Math.max(4, Math.min(64, radius * (to - from) / spacing));
            for (int i = 0; i <= points; i++) {
                double angle = from + (to - from) * i / points;
                particles(dust, at.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius), 1, 0);
            }
        }

        private void particles(ParticleOptions type, Vec3 at, int count, double spread) {
            if (mob.level() instanceof ServerLevel server) {
                server.sendParticles(type, at.x, at.y, at.z, count, spread, spread / 3, spread, 0);
            }
        }

        private void sound(SoundEvent sound, float pitch) {
            mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), sound, mob.getSoundSource(), 1.5f, pitch);
        }

        private void parried() {
            wasParried = true;
            if (++poise < set.poise) return;
            poise = 0;
            move = null;
            staggered = 60;
            Choreo.send(mob, Choreo.STAGGER, 60);
            ImmortalSounds.POSTURE_BREAK.play(mob);
            particles(ParticleTypes.CRIT, mob.position().add(0, mob.getBbHeight(), 0), 30, 0.6);
        }

        private boolean wounded() {
            return mob.getHealth() < mob.getMaxHealth() / 2;
        }

        private record Scorch(Vec3 at, Vec3 aim, Shape shape, double size, double extra, long until) {}

        private void scorch(Vec3 at, Vec3 way, Shape shape, double size, double extra, int ticks) {
            if (scorches.size() >= 8) scorches.remove(0);
            scorches.add(new Scorch(at, way, shape, size, extra, mob.level().getGameTime() + ticks));
            Choreo.send(mob, new Choreo.Cue(mob.getId(), Choreo.SCORCH, "", 0, ticks, (byte) shape.ordinal(),
                    (float) size, (float) extra, 0, false, at, way, List.of()));
        }

        /** Whether this foe is standing in fire the master has left behind. */
        public boolean burns(LivingEntity foe) {
            for (Scorch scorch : scorches) {
                Vec3 to = foe.position().subtract(scorch.at);
                if (Math.abs(to.y) > 1.5) continue;
                Vec3 flat = to.multiply(1, 0, 1);
                if (scorch.shape == Shape.RING) {
                    if (flat.length() > scorch.extra && flat.length() <= scorch.size) return true;
                } else {
                    double along = flat.dot(scorch.aim);
                    if (along > 0 && along <= scorch.size && flat.subtract(scorch.aim.scale(along)).length() <= scorch.extra) return true;
                }
            }
            return false;
        }

        /** At seven tenths of his life the Cinder Gate Master walls the arena in fire. */
        public void phases() {
            if (!walled && mob.getType() == SectContent.MASTER.get() && mob.getHealth() < mob.getMaxHealth() * 0.7f) {
                walled = true;
                scorch(mob.position(), aim, Shape.RING, 12, 10.5, 1200);
                particles(ParticleTypes.FLAME, mob.position().add(0, 1, 0), 80, 2);
                sound(SoundEvents.BLAZE_SHOOT, 0.5f);
            }
        }

        private void burnAround() {
            long now = mob.level().getGameTime();
            scorches.removeIf(s -> now >= s.until);
            if (scorches.isEmpty() || mob.tickCount % 10 != 0) return;
            for (Player player : mob.level().getEntitiesOfClass(Player.class, mob.getBoundingBox().inflate(32),
                    p -> !p.isCreative() && !p.isSpectator() && burns(p))) {
                player.hurt(mob.damageSources().inFire(), 2);
            }
        }

        /** The hidden move this foe's habits have earned, if any. */
        private Move provoked(LivingEntity foe, double distance) {
            Vec3 to = foe.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
            behindFor = distance < 4.5 && to.dot(Vec3.directionFromRotation(0, mob.yBodyRot)) < -0.3 ? behindFor + 1 : 0;
            farFor = distance > 9 ? farFor + 1 : 0;
            closeFor = distance < 3 ? closeFor + 1 : 0;
            if (mob.level().getGameTime() < nextHidden) return null;
            for (Hidden hidden : hidden(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath())) {
                boolean sprung = switch (hidden.trigger) {
                    case BEHIND -> behindFor > 12;
                    case FAR -> farFor > 50;
                    case CLOSE -> closeFor > 60;
                    case PARRIED -> wasParried;
                    case ROLLED -> foe instanceof Player player && Guard.rolledWithin(player, 12);
                    case LOW -> mob.getHealth() < mob.getMaxHealth() * 0.3f;
                };
                if (sprung && distance <= hidden.move.to && distance >= hidden.move.from) return hidden.move;
            }
            return null;
        }

        private void updateBar() {
            if (bar == null || mob.tickCount % 10 != 0 || !(mob.level() instanceof ServerLevel server)) return;
            bar.setProgress(Math.max(0, mob.getHealth() / mob.getMaxHealth()));
            boolean fighting = mob.getTarget() != null || mob.getHealth() < mob.getMaxHealth();
            for (ServerPlayer player : server.players()) {
                boolean near = fighting && mob.isAlive() && player.distanceToSqr(mob) < 40 * 40;
                if (near) bar.addPlayer(player);
                else bar.removePlayer(player);
            }
        }

        private void tick() {
            updateBar();
            if (!mob.isAlive() || mob.isNoAi()) return;
            phases();
            burnAround();
            if (staggered > 0) {
                staggered--;
                mob.getNavigation().stop();
                return;
            }
            LivingEntity foe = mob.getTarget();
            if (foe == null || !foe.isAlive()) {
                if (move != null) Choreo.send(mob, Choreo.END, 0);
                move = null;
                opened = false;
                return;
            }
            if (move != null) {
                mob.getNavigation().stop();
                if (mob.isNoGravity()) mob.setDeltaMovement(mob.getDeltaMovement().scale(0.5));
                Beat now = move.beats.get(beat);
                // it follows its foe while raising the blow, then commits
                if (time > 8 && now.shape != Shape.SPOT) turn(foe);
                if (time % 3 == 0) {
                    mark(now, new DustParticleOptions(now.parry ? new Vector3f(0.95f, 0.95f, 1f)
                            : new Vector3f(1f, 0.08f, 0.08f), 1.6f), 0.7);
                }
                if (--time <= 0) strike();
                return;
            }
            // its own signature act comes first
            if (mob instanceof IsleBeasts.GreatBeast beast && beast.stance() != IsleBeasts.GreatBeast.CALM) return;
            double distance = mob.distanceTo(foe);
            Move secret = provoked(foe, distance);
            // a hidden move does not wait for his breath to come back
            if (secret != null && rest < 20 && mob.hasLineOfSight(foe)) {
                nextHidden = mob.level().getGameTime() + 200;
                wasParried = false;
                behindFor = farFor = closeFor = 0;
                begin(secret, foe);
                return;
            }
            // no standing and staring: the fight opens on the signature
            if (!opened && boss() && mob.hasLineOfSight(foe) && distance >= set.unique.from && distance <= set.unique.to) {
                opened = true;
                begin(set.unique, foe);
                return;
            }
            if (rest > 0) {
                rest--;
                return;
            }
            if (!mob.hasLineOfSight(foe)) return;
            if (mob.getHealth() < mob.getMaxHealth() / 2 && mob.level().getGameTime() >= nextUltimate
                    && distance <= set.ultimate.to) {
                begin(set.ultimate, foe);
                return;
            }
            List<Move> usable = new ArrayList<>();
            for (Move option : set.moves) {
                if (distance >= option.from && distance <= option.to) usable.add(option);
            }
            if (distance >= set.unique.from && distance <= set.unique.to) usable.add(set.unique);
            if (!usable.isEmpty()) begin(usable.get(mob.getRandom().nextInt(usable.size())), foe);
        }
    }

    private static final Map<Mob, Champion> CHAMPIONS = new IdentityHashMap<>();

    static void adopt(Mob mob, Threat.Rank rank) {
        Set set = mob instanceof HeartDemonEntity mirror && mirror.moveSet() != null ? mirror.moveSet()
                : set(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath());
        if (set != null) CHAMPIONS.put(mob, new Champion(mob, set, rank == Threat.Rank.BOSS));
    }

    static void forget(Mob mob) {
        Champion champion = CHAMPIONS.remove(mob);
        if (champion != null && champion.bar != null) champion.bar.removeAllPlayers();
    }

    static void tick(Mob mob) {
        Champion champion = CHAMPIONS.get(mob);
        if (champion != null) champion.tick();
    }

    @Nullable
    public static Champion of(Mob mob) {
        return CHAMPIONS.get(mob);
    }

    /** Whether a marked beat is being raised right now. */
    public static boolean winding(Mob mob) {
        Champion champion = CHAMPIONS.get(mob);
        return champion != null && champion.move != null && champion.time > 0;
    }

    public static boolean busy(Mob mob) {
        Champion champion = CHAMPIONS.get(mob);
        return champion != null && (champion.move != null || champion.staggered > 0);
    }

    public static boolean staggered(Mob mob) {
        Champion champion = CHAMPIONS.get(mob);
        return champion != null && champion.staggered > 0;
    }

    /** A parried attacker loses its footing: at once if it is common, after several if it is a champion. */
    static void parried(LivingEntity attacker) {
        if (attacker instanceof ThunderLord lord) {
            lord.parried();
            return;
        }
        if (attacker instanceof AzureTiger tiger) {
            tiger.parried();
            return;
        }
        if (attacker instanceof GhostDevil devil) {
            devil.parried();
            return;
        }
        if (attacker instanceof Suruhtra giant) {
            giant.parried();
            return;
        }
        Champion champion = attacker instanceof Mob mob ? CHAMPIONS.get(mob) : null;
        if (champion != null) champion.parried();
        else attacker.addEffect(new MobEffectInstance(Arsenal.STUNNED, 30));
    }
}

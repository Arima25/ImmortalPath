package com.immortalpath;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The first spell of a cultivator's own element. One art, five shapes; the root decides which. */
final class RootArt {
    private RootArt() {}

    /** False, and said so, while the root sleeps. */
    static boolean ready(Player player) {
        if (Cultivation.of(player).root != 0) return true;
        Progression.tell(player, "root_art_asleep");
        return false;
    }

    static void cast(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        switch (QiCondensation.element(Cultivation.of(player))) {
            case METAL -> metal(level, player);
            case WOOD -> wood(level, player);
            case WATER -> water(level, player);
            case FIRE -> fire(level, player);
            case EARTH -> earth(level, player);
        }
    }

    private static float force(Player player, float base) {
        return base + Cultivation.of(player).rank() * 2;
    }

    private static Vec3 flat(Player player) {
        return Vec3.directionFromRotation(0, player.getYRot());
    }

    private static List<LivingEntity> near(Player player, double reach) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach),
                e -> e != player && e.isAlive() && !e.isAlliedTo(player));
    }

    /** Those within a cone of the way the player faces, seen by the player. */
    private static List<LivingEntity> cone(Player player, double reach, double width) {
        Vec3 look = player.getLookAngle();
        return near(player, reach).stream().filter(e -> {
            Vec3 to = e.getBoundingBox().getCenter().subtract(player.getEyePosition());
            return to.length() <= reach && to.normalize().dot(look) > width && player.hasLineOfSight(e);
        }).toList();
    }

    private static boolean strike(Player player, LivingEntity target, float damage) {
        return target.hurt(player.damageSources().playerAttack(player), damage);
    }

    /** Three long needles of white metal, thrown in a narrow fan: they go through everything on the way. */
    private static void metal(ServerLevel level, Player player) {
        Vec3 from = player.getEyePosition().subtract(0, 0.3, 0);
        java.util.Set<LivingEntity> struck = new java.util.HashSet<>();
        for (int needle = -1; needle <= 1; needle++) {
            Vec3 way = Vec3.directionFromRotation(player.getXRot(), player.getYRot() + needle * 9);
            Vec3 to = level.clip(new ClipContext(from, from.add(way.scale(16)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getLocation();
            for (LivingEntity target : near(player, 17)) {
                if (target.getBoundingBox().inflate(0.4).clip(from, to).isPresent() && struck.add(target)) {
                    strike(player, target, force(player, 12));
                }
            }
            double length = from.distanceTo(to);
            for (double d = 1; d < length; d += 0.4) {
                puff(level, d % 1.2 < 0.4 ? ParticleTypes.END_ROD : ParticleTypes.CRIT, from.add(way.scale(d)), 1, 0.01);
            }
        }
        sound(level, player, SoundEvents.TRIDENT_THROW.value(), 1.7f);
    }

    /** Roots break the ground about the caster, hold what they catch, and give some of its life back. */
    private static void wood(ServerLevel level, Player player) {
        int caught = 0;
        for (LivingEntity target : near(player, 6)) {
            if (!strike(player, target, force(player, 5))) continue;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 5), player);
            caught++;
            BlockState bark = Blocks.MANGROVE_ROOTS.defaultBlockState();
            for (double up = 0; up < target.getBbHeight(); up += 0.3) {
                puff(level, new BlockParticleOption(ParticleTypes.BLOCK, bark), target.position().add(0, up, 0), 4, 0.35);
            }
        }
        if (caught > 0) player.heal(Math.min(8, 2 + caught * 2));
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24, r = 1.5 + i % 4 * 1.4;
            Vec3 at = player.position().add(Math.cos(a) * r, 0.2, Math.sin(a) * r);
            puff(level, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()), at, 3, 0.15);
            if (i % 3 == 0) puff(level, ParticleTypes.HAPPY_VILLAGER, at.add(0, 0.6, 0), 1, 0.2);
        }
        sound(level, player, SoundEvents.ROOTED_DIRT_BREAK, 0.6f);
    }

    /** A breaking wave: it carries everything before it away, and what it soaked is slow to stand. */
    private static void water(ServerLevel level, Player player) {
        Vec3 way = flat(player), side = new Vec3(-way.z, 0, way.x);
        for (LivingEntity target : cone(player, 9, 0.45)) {
            if (!strike(player, target, force(player, 7))) continue;
            target.knockback(2.2, -way.x, -way.z);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1), player);
            target.clearFire();
        }
        player.clearFire();
        for (int row = 1; row <= 7; row++) {
            for (int i = -row; i <= row; i++) {
                Vec3 at = player.position().add(way.scale(row * 1.2)).add(side.scale(i * 0.6));
                puff(level, ParticleTypes.SPLASH, at.add(0, 0.4, 0), 4, 0.25);
                if (i % 2 == 0) puff(level, ParticleTypes.FALLING_WATER, at.add(0, 0.6 + row * 0.18, 0), 3, 0.2);
                if (row == 7) puff(level, ParticleTypes.CLOUD, at.add(0, 1.2, 0), 1, 0.1);
            }
        }
        sound(level, player, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.8f);
    }

    /** A breath of flame in front. What it touches burns on. */
    private static void fire(ServerLevel level, Player player) {
        for (LivingEntity target : cone(player, 8, 0.6)) {
            if (strike(player, target, force(player, 9))) target.igniteForSeconds(5);
        }
        Vec3 look = player.getLookAngle(), from = player.getEyePosition().subtract(0, 0.4, 0);
        for (double d = 1; d <= 8; d += 0.5) {
            Vec3 at = from.add(look.scale(d));
            if (!level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty()) break;
            puff(level, ParticleTypes.FLAME, at, 8, d * 0.13);
            puff(level, d > 6 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMALL_FLAME, at, 4, d * 0.16);
        }
        sound(level, player, SoundEvents.FIRECHARGE_USE, 0.7f);
    }

    /** A line of stone teeth out of the ground, and the ground's own weight on the caster's side. */
    private static void earth(ServerLevel level, Player player) {
        Vec3 way = flat(player), from = player.position().add(0, 0.5, 0);
        AABB line = new AABB(from, from.add(way.scale(10))).inflate(1.4, 1.6, 1.4);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, line,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            if (target.getBoundingBox().inflate(1.1).clip(from, from.add(way.scale(10))).isEmpty()) continue;
            if (!strike(player, target, force(player, 8))) continue;
            target.push(0, 0.55, 0);
            target.hurtMarked = true;
        }
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 0));
        for (double d = 1.5; d <= 10; d += 0.8) {
            BlockPos ground = BlockPos.containing(from.add(way.scale(d))).below();
            BlockState under = level.getBlockState(ground);
            var dust = new BlockParticleOption(ParticleTypes.BLOCK, under.isAir() ? Blocks.STONE.defaultBlockState() : under);
            for (double up = 0; up < 1.8; up += 0.3) puff(level, dust, from.add(way.scale(d)).add(0, up - 0.4, 0), 5, 0.3 - up * 0.14);
        }
        sound(level, player, SoundEvents.POINTED_DRIPSTONE_LAND, 0.5f);
        sound(level, player, SoundEvents.MACE_SMASH_GROUND, 0.8f);
    }

    private static void puff(ServerLevel level, ParticleOptions what, Vec3 at, int count, double spread) {
        level.sendParticles(what, at.x, at.y, at.z, count, spread, spread, spread, 0.01);
    }

    private static void sound(ServerLevel level, Player player, SoundEvent event, float pitch) {
        level.playSound(null, player.blockPosition(), event, SoundSource.PLAYERS, 1, pitch);
    }
}

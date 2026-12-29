package com.immortalpath;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.util.List;

/** The demonic path: a poisoner, a cultivator who feeds on wounds, and a corpse that will not stay down. */
public class Demons {
    public static final DeferredHolder<EntityType<?>, EntityType<Poisoner>> POISONER = register("venom_adept", Poisoner::new);
    public static final DeferredHolder<EntityType<?>, EntityType<BloodCultivator>> BLOOD =
            register("blood_cultivator", BloodCultivator::new);
    public static final DeferredHolder<EntityType<?>, EntityType<Puppet>> PUPPET = register("corpse_puppet", Puppet::new);

    private static <T extends Monster> DeferredHolder<EntityType<?>, EntityType<T>> register(
            String name, EntityType.EntityFactory<T> factory) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(0.6f, 1.95f).clientTrackingRange(8).build(name));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            attributes(event, POISONER.get(), 24, 3, 0.28, 0);
            attributes(event, BLOOD.get(), 44, 6, 0.31, 0);
            attributes(event, PUPPET.get(), 40, 7, 0.2, 4);
        });
        modBus.addListener((RegisterSpawnPlacementsEvent event) -> {
            for (var type : List.of(POISONER, BLOOD, PUPPET)) {
                event.register(type.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Monster::checkMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            }
        });
    }

    private static <T extends Monster> void attributes(EntityAttributeCreationEvent event, EntityType<T> type,
            double health, double damage, double speed, double armor) {
        event.put(type, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.ARMOR, armor)
                .add(Attributes.FOLLOW_RANGE, 24)
                .build());
    }

    /** Common senses of the demonic path. */
    abstract static class Demon extends Monster {
        Demon(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }

        @Override
        @Nullable
        public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                            MobSpawnType reason, @Nullable SpawnGroupData data) {
            data = super.finalizeSpawn(level, difficulty, reason, data);
            arm();
            return data;
        }

        void arm() {
        }
    }

    /** Keeps its distance and throws clouds of poison. Its own craft cannot harm it. */
    public static class Poisoner extends Demon {
        public Poisoner(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        void arm() {
            Foes.arm(this, Arsenal.SLEEVE_DARTS.get());
        }

        @Override
        public boolean canBeAffected(MobEffectInstance effect) {
            return !effect.is(MobEffects.POISON) && !effect.is(MobEffects.WEAKNESS) && super.canBeAffected(effect);
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            LivingEntity target = getTarget();
            if (target == null) return;
            getLookControl().setLookAt(target, 30, 30);
            double distance = distanceToSqr(target);
            if (distance < 36) {
                Vec3 away = position().subtract(target.position()).normalize().scale(6);
                getNavigation().moveTo(getX() + away.x, getY(), getZ() + away.z, 1.2);
            } else if (distance > 100) {
                getNavigation().moveTo(target, 1.0);
            }
            if (tickCount % 80 == 0 && distance < 144 && hasLineOfSight(target)) throwCloud(target);
        }

        /** The cloud takes a moment to bloom, so a quick foe can step out of it. */
        void throwCloud(LivingEntity target) {
            AreaEffectCloud cloud = new AreaEffectCloud(level(), target.getX(), target.getY(), target.getZ());
            cloud.setOwner(this);
            cloud.setRadius(2.5f);
            cloud.setDuration(100);
            cloud.setWaitTime(15);
            cloud.setRadiusPerTick(-2.5f / 200);
            cloud.addEffect(new MobEffectInstance(MobEffects.POISON, 80));
            cloud.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80));
            level().addFreshEntity(cloud);
            playSound(SoundEvents.SPLASH_POTION_THROW, 1f, 0.7f);
        }
    }

    /** Heals by what it takes from others, and grows frantic when hurt. */
    public static class BloodCultivator extends Demon {
        public BloodCultivator(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            super.registerGoals();
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, false));
        }

        @Override
        void arm() {
            Foes.arm(this, Arsenal.DAO.get());
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            if (getTarget() != null && getHealth() < getMaxHealth() / 2 && tickCount % 20 == 0) {
                addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40));
                addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 40));
                Foes.burst(this, ParticleTypes.CRIMSON_SPORE, 30, 0.5);
            }
        }

        @Override
        public boolean doHurtTarget(Entity target) {
            float before = target instanceof LivingEntity living ? living.getHealth() : 0;
            boolean hit = super.doHurtTarget(target);
            if (hit && target instanceof LivingEntity living) {
                float taken = before - Math.max(0, living.getHealth());
                if (taken > 0) {
                    heal(taken);
                    living.addEffect(new MobEffectInstance(Arsenal.BLEEDING, 40), this);
                    if (level() instanceof ServerLevel server) {
                        server.sendParticles(ParticleTypes.DAMAGE_INDICATOR, getX(), getY() + 1.4, getZ(),
                                6, 0.3, 0.3, 0.3, 0.05);
                    }
                }
            }
            return hit;
        }
    }

    /** Slow and heavy. Struck down, it rises once at half strength, unless fire took it. */
    public static class Puppet extends Demon {
        private static final int DOWN_TICKS = 40;
        private boolean risen;
        private int down;

        public Puppet(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            super.registerGoals();
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        }

        public boolean down() {
            return down > 0;
        }

        @Override
        public boolean canBeAffected(MobEffectInstance effect) {
            return !effect.is(MobEffects.POISON) && super.canBeAffected(effect);
        }

        @Override
        public void die(DamageSource source) {
            if (!level().isClientSide && !risen && !isOnFire() && !source.is(DamageTypeTags.IS_FIRE)
                    && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                risen = true;
                down = DOWN_TICKS;
                setHealth(getMaxHealth() / 2);
                setPose(Pose.SLEEPING);
                getNavigation().stop();
                playSound(SoundEvents.SKELETON_DEATH, 1f, 0.6f);
                return;
            }
            super.die(source);
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (down() && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                return false;
            }
            return super.hurt(source, amount);
        }

        @Override
        protected boolean isImmobile() {
            return super.isImmobile() || down();
        }

        @Override
        public void aiStep() {
            super.aiStep();
            if (!level().isClientSide && down > 0 && --down == 0) {
                setPose(Pose.STANDING);
                playSound(SoundEvents.ZOMBIE_VILLAGER_CURE, 0.6f, 1.6f);
            }
        }

        @Override
        public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putBoolean("risen", risen);
        }

        @Override
        public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            risen = tag.getBoolean("risen");
        }

        @Override
        protected SoundEvent getAmbientSound() {
            return SoundEvents.ZOMBIE_AMBIENT;
        }

        @Override
        protected SoundEvent getHurtSound(DamageSource source) {
            return SoundEvents.ZOMBIE_HURT;
        }

        @Override
        protected SoundEvent getDeathSound() {
            return SoundEvents.ZOMBIE_DEATH;
        }
    }
}

package com.immortalpath;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.List;

/** Spirit beasts: wolves that hunt as a pack, a tortoise that turns blows back, a hawk that strikes from above. */
public class Beasts {
    public static final DeferredHolder<EntityType<?>, EntityType<GaleWolf>> GALE_WOLF =
            register("gale_wolf", GaleWolf::new, 0.8f, 1.0f);
    public static final DeferredHolder<EntityType<?>, EntityType<StoneTortoise>> STONE_TORTOISE =
            register("stone_tortoise", StoneTortoise::new, 1.3f, 0.9f);
    public static final DeferredHolder<EntityType<?>, EntityType<ThunderHawk>> THUNDER_HAWK =
            register("thunder_hawk", ThunderHawk::new, 1.0f, 0.7f);

    private static <T extends Monster> DeferredHolder<EntityType<?>, EntityType<T>> register(
            String name, EntityType.EntityFactory<T> factory, float width, float height) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(width, height).clientTrackingRange(10).build(name));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(GALE_WOLF.get(), stats(22, 4, 0.36, 24).build());
            event.put(STONE_TORTOISE.get(), stats(60, 6, 0.16, 24).add(Attributes.ARMOR, 8)
                    .add(Attributes.KNOCKBACK_RESISTANCE, 0.8).build());
            event.put(THUNDER_HAWK.get(), stats(24, 5, 0.3, 32).build());
        });
        modBus.addListener((RegisterSpawnPlacementsEvent event) -> {
            for (var type : List.of(GALE_WOLF, STONE_TORTOISE, THUNDER_HAWK)) {
                event.register(type.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Monster::checkMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            }
        });
    }

    private static AttributeSupplier.Builder stats(double health, double damage, double speed, double follow) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.FOLLOW_RANGE, follow);
    }

    /** Howls up the pack, circles the prey, and bites harder for every packmate close by. */
    public static class GaleWolf extends Monster {
        private static final ResourceLocation PACK = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "pack");
        private boolean howled;

        public GaleWolf(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(3, new LeapAtTargetGoal(this, 0.4f));
            goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.2, true));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }

        List<GaleWolf> pack(double range) {
            return level().getEntitiesOfClass(GaleWolf.class, getBoundingBox().inflate(range), w -> w != this && w.isAlive());
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            LivingEntity target = getTarget();
            if (target == null) {
                howled = false;
                return;
            }
            if (!howled) {
                howled = true;
                playSound(SoundEvents.WOLF_HOWL, 1.5f, 1.2f);
                for (GaleWolf other : pack(24)) {
                    if (other.getTarget() == null) other.setTarget(target);
                }
            }
            // with company, work round the flank between lunges
            double distance = distanceToSqr(target);
            if (tickCount % 60 < 30 && distance > 6 && distance < 64 && !pack(8).isEmpty()) {
                Vec3 out = position().subtract(target.position()).normalize().scale(4);
                Vec3 spot = target.position().add(out.yRot(getId() % 2 == 0 ? 0.9f : -0.9f));
                getNavigation().moveTo(spot.x, spot.y, spot.z, 1.3);
            }
        }

        @Override
        public boolean doHurtTarget(Entity target) {
            AttributeInstance damage = getAttribute(Attributes.ATTACK_DAMAGE);
            int mates = Math.min(3, pack(8).size());
            if (mates > 0) {
                damage.addTransientModifier(new AttributeModifier(PACK, 1.5 * mates, AttributeModifier.Operation.ADD_VALUE));
            }
            boolean hit = super.doHurtTarget(target);
            damage.removeModifier(PACK);
            return hit;
        }

        @Override
        protected SoundEvent getAmbientSound() {
            return SoundEvents.WOLF_GROWL;
        }

        @Override
        protected SoundEvent getHurtSound(DamageSource source) {
            return SoundEvents.WOLF_HURT;
        }

        @Override
        protected SoundEvent getDeathSound() {
            return SoundEvents.WOLF_DEATH;
        }
    }

    /**
     * Only fights back. After every third blow it draws into its shell: arrows bounce off, little gets through,
     * and whoever strikes the shell is hurt by it.
     */
    public static class StoneTortoise extends Monster {
        private static final EntityDataAccessor<Boolean> HIDDEN =
                SynchedEntityData.defineId(StoneTortoise.class, EntityDataSerializers.BOOLEAN);
        private static final int HIDE_TICKS = 60;
        private int hideTicks;
        private int blows;

        public StoneTortoise(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(HIDDEN, false);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.0, false));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
        }

        public boolean hidden() {
            return entityData.get(HIDDEN);
        }

        void withdraw() {
            hideTicks = HIDE_TICKS;
            blows = 0;
            entityData.set(HIDDEN, true);
            getNavigation().stop();
            playSound(SoundEvents.SHULKER_CLOSE, 1f, 0.6f);
        }

        @Override
        protected boolean isImmobile() {
            return super.isImmobile() || hidden();
        }

        @Override
        public void aiStep() {
            super.aiStep();
            if (!level().isClientSide && hideTicks > 0 && --hideTicks == 0) {
                entityData.set(HIDDEN, false);
                playSound(SoundEvents.SHULKER_OPEN, 1f, 0.6f);
            }
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (level().isClientSide) return super.hurt(source, amount);
            if (hidden()) {
                if (source.getDirectEntity() instanceof Projectile) {
                    playSound(SoundEvents.SHIELD_BLOCK, 1f, 0.7f);
                    return false;
                }
                if (source.getDirectEntity() instanceof LivingEntity attacker && !source.is(DamageTypes.THORNS)) {
                    attacker.hurt(damageSources().thorns(this), amount * 0.5f);
                }
                return super.hurt(source, amount * 0.2f);
            }
            boolean hit = super.hurt(source, amount);
            if (hit && isAlive() && source.getEntity() != null && ++blows >= 3) withdraw();
            return hit;
        }

        @Override
        protected SoundEvent getHurtSound(DamageSource source) {
            return SoundEvents.TURTLE_HURT;
        }

        @Override
        protected SoundEvent getDeathSound() {
            return SoundEvents.TURTLE_DEATH;
        }
    }

    /** Circles high, then folds its wings and dives. The strike carries lightning that stuns. */
    public static class ThunderHawk extends Monster {
        private static final EntityDataAccessor<Boolean> DIVING =
                SynchedEntityData.defineId(ThunderHawk.class, EntityDataSerializers.BOOLEAN);
        private int phaseTicks;

        public ThunderHawk(EntityType<? extends Monster> type, Level level) {
            super(type, level);
            setNoGravity(true);
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(DIVING, false);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }

        public boolean diving() {
            return entityData.get(DIVING);
        }

        private void dive(boolean diving) {
            entityData.set(DIVING, diving);
            phaseTicks = 0;
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            LivingEntity target = getTarget();
            phaseTicks++;
            Vec3 goal;
            double speed;
            if (target == null) {
                if (diving()) dive(false);
                // drift in a slow circle a few blocks over the ground
                int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ());
                double angle = (tickCount + getId() * 37) * 0.03;
                goal = new Vec3(getX() + Math.cos(angle) * 3, ground + 6, getZ() + Math.sin(angle) * 3);
                speed = 0.15;
            } else if (diving()) {
                goal = target.position().add(0, target.getBbHeight() * 0.6, 0);
                speed = 0.9;
                if (getBoundingBox().inflate(0.6).intersects(target.getBoundingBox())) {
                    strike(target);
                    dive(false);
                } else if (phaseTicks > 40 || horizontalCollision) {
                    dive(false);
                }
            } else {
                double angle = (tickCount + getId() * 37) * 0.08;
                goal = target.position().add(Math.cos(angle) * 6, 6, Math.sin(angle) * 6);
                speed = 0.35;
                if (phaseTicks > 60 && hasLineOfSight(target)) {
                    dive(true);
                    playSound(SoundEvents.PHANTOM_SWOOP, 1.5f, 1.4f);
                }
            }
            Vec3 toward = goal.subtract(position());
            Vec3 move = toward.length() > speed ? toward.normalize().scale(speed) : toward;
            setDeltaMovement(move);
            if (move.horizontalDistanceSqr() > 1.0E-4) {
                setYRot((float) (Math.atan2(move.z, move.x) * 180 / Math.PI) - 90);
                yBodyRot = getYRot();
            }
        }

        void strike(LivingEntity target) {
            if (!doHurtTarget(target)) return;
            target.addEffect(new MobEffectInstance(Arsenal.STUNNED, 20), this);
            if (level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1, target.getZ(),
                        30, 0.4, 0.6, 0.4, 0.3);
            }
            playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6f, 1.6f);
        }

        @Override
        public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
            return false;
        }

        @Override
        public void die(DamageSource source) {
            setNoGravity(false);
            super.die(source);
        }

        @Override
        protected SoundEvent getAmbientSound() {
            return SoundEvents.PHANTOM_AMBIENT;
        }

        @Override
        protected SoundEvent getHurtSound(DamageSource source) {
            return SoundEvents.PARROT_HURT;
        }

        @Override
        protected SoundEvent getDeathSound() {
            return SoundEvents.PARROT_DEATH;
        }
    }
}

package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The great spirit beasts of the sky isle. Each has one blow that is shown before it lands, and one way to
 * beat it: wound the python to break its coil, punish the thunderbird when it lands, jump the tyrant's slam
 * and get behind its armour.
 */
public class IsleBeasts {
    public static final DeferredHolder<EntityType<?>, EntityType<Python>> PYTHON =
            register("jade_python", Python::new, 1.8f, 1.4f);
    public static final DeferredHolder<EntityType<?>, EntityType<Thunderbird>> THUNDERBIRD =
            register("thunderbird", Thunderbird::new, 2.4f, 1.8f);
    public static final DeferredHolder<EntityType<?>, EntityType<Tyrant>> TYRANT =
            register("stoneback_tyrant", Tyrant::new, 2.2f, 2.8f);

    private static <T extends Monster> DeferredHolder<EntityType<?>, EntityType<T>> register(
            String name, EntityType.EntityFactory<T> factory, float width, float height) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(width, height).clientTrackingRange(10).fireImmune().build(name));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(PYTHON.get(), stats(220, 9, 0.27).add(Attributes.KNOCKBACK_RESISTANCE, 0.8).build());
            event.put(THUNDERBIRD.get(), stats(160, 8, 0.3).add(Attributes.KNOCKBACK_RESISTANCE, 0.6).build());
            event.put(TYRANT.get(), stats(300, 14, 0.22).add(Attributes.ARMOR, 8)
                    .add(Attributes.KNOCKBACK_RESISTANCE, 1).build());
        });
        modBus.addListener((RegisterSpawnPlacementsEvent event) -> {
            event.register(PYTHON.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (type, level, reason, pos, random) -> room(level, reason, pos, type, false, 2, random),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
            event.register(THUNDERBIRD.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (type, level, reason, pos, random) -> room(level, reason, pos, type, false, 1, random),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
            event.register(TYRANT.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (type, level, reason, pos, random) -> room(level, reason, pos, type, true, 2, random),
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
    }

    private static AttributeSupplier.Builder stats(double health, double damage, double speed) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.STEP_HEIGHT, 1.1);
    }

    /** Few of a kind, never at the traveller's feet; the tyrant keeps to the caves, the others to open sky. */
    private static boolean room(ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, EntityType<?> type,
                                boolean cave, int most, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        if (reason != MobSpawnType.NATURAL) return true;
        if (pos.distSqr(SkyIsle.LANDING) < 56 * 56) return false;
        // nothing gets into the sealed vault
        if (level.getLevel().dimension() == SkyIsle.LEVEL && Shipwright.sealed(pos)) return false;
        // the shores past the void have no caves to keep to
        if (level.getLevel().dimension() != SkyIsle.LEVEL) cave = false;
        int roof = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        if (cave ? roof < pos.getY() + 6 : roof > pos.getY() + 1) return false;
        return random.nextInt(3) == 0
                && level.getLevel().getEntities(type, new AABB(pos).inflate(72), e -> true).size() < most;
    }

    /** What the three share: a synced stance for the renderer, and the insight their death teaches. */
    public abstract static class GreatBeast extends Monster {
        public static final int CALM = 0, WINDING = 1, ACTING = 2, SPENT = 3;
        private static final EntityDataAccessor<Integer> STANCE =
                SynchedEntityData.defineId(GreatBeast.class, EntityDataSerializers.INT);
        /** Ticks left in the present stance, and until the next great blow. */
        int time, rest = 60;

        GreatBeast(EntityType<? extends Monster> type, Level level) {
            super(type, level);
            xpReward = 60;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(STANCE, CALM);
        }

        public int stance() {
            return entityData.get(STANCE);
        }

        void stance(int stance, int ticks) {
            entityData.set(STANCE, stance);
            time = ticks;
        }

        @Override
        protected void registerGoals() {
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }

        void roar(SoundEvent sound, float pitch) {
            level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), 2f, pitch);
        }

        /** A ring of particles on the ground: where not to stand. */
        void warn(Vec3 at, double radius) {
            if (!(level() instanceof ServerLevel server) || tickCount % 3 != 0) return;
            for (int i = 0; i < 24; i++) {
                double angle = i * Math.PI / 12;
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x + Math.cos(angle) * radius, at.y + 0.2,
                        at.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
            }
        }

        @Override
        public void die(DamageSource source) {
            super.die(source);
            if (!level().isClientSide && source.getEntity() instanceof Player player) Progression.insight(player, 10);
        }

        @Override
        public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
            return false;
        }
    }

    /** Rears its head, lunges, and coils round whoever it reaches until it is hurt badly enough to let go. */
    public static class Python extends GreatBeast {
        public static final float BREAK = 20;
        private LivingEntity held;
        private float struggle;
        private Vec3 aim = Vec3.ZERO;

        public Python(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            super.registerGoals();
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.1, true));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
        }

        public LivingEntity held() {
            return held;
        }

        public void coil(LivingEntity prey) {
            held = prey;
            struggle = 0;
            stance(ACTING, 100);
            roar(SoundEvents.SPIDER_HURT, 0.4f);
        }

        private void release(int spent) {
            held = null;
            rest = 100;
            stance(spent > 0 ? SPENT : CALM, spent);
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            if (Moves.busy(this)) return; // one of its great moves has it
            LivingEntity target = getTarget();
            if (rest > 0) rest--;
            switch (stance()) {
                case CALM -> {
                    if (rest == 0 && target != null && distanceTo(target) < 9 && hasLineOfSight(target)) {
                        stance(WINDING, 22);
                        roar(SoundEvents.SPIDER_AMBIENT, 0.4f);
                    }
                }
                case WINDING -> {
                    getNavigation().stop();
                    // it takes aim as it rears, and commits half a second before it strikes
                    if (target != null && time > 10) {
                        getLookControl().setLookAt(target);
                        aim = target.position().subtract(position()).multiply(1, 0, 1).normalize();
                    }
                    warn(position().add(aim.scale(4)), 1.5);
                    if (--time <= 0) {
                        stance(ACTING, 10);
                        setDeltaMovement(aim.x * 1.4, 0.25, aim.z * 1.4);
                        hurtMarked = true;
                        roar(SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f);
                    }
                }
                case ACTING -> {
                    if (held != null) squeeze();
                    else if (target != null && distanceTo(target) < 2.8) coil(target);
                    else if (--time <= 0) release(20);
                }
                default -> {
                    getNavigation().stop();
                    if (--time <= 0) stance(CALM, 0);
                }
            }
        }

        private void squeeze() {
            getNavigation().stop();
            if (!held.isAlive() || held.isRemoved() || distanceTo(held) > 6 || --time <= 0) {
                release(0);
                return;
            }
            held.setDeltaMovement(0, Math.min(0, held.getDeltaMovement().y), 0);
            held.hurtMarked = true;
            held.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 6, false, false));
            if (time % 20 == 0) {
                Guard.unblockable(() -> held.hurt(damageSources().mobAttack(this), 4));
                held.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            }
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            float before = getHealth();
            boolean hurt = super.hurt(source, amount);
            if (hurt && held != null) {
                struggle += before - getHealth();
                if (struggle >= BREAK) release(50);
            }
            return hurt;
        }
    }

    /** Circles overhead, calls lightning onto a marked spot, and every third time dives and must gather itself. */
    public static class Thunderbird extends GreatBeast {
        public static final int MARK = 30;
        private Vec3 mark;
        private int strikes;

        public Thunderbird(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        public Vec3 mark() {
            return mark;
        }

        /** Chooses where the next bolt falls. */
        public void call(LivingEntity prey) {
            mark = prey.position();
            stance(WINDING, MARK);
            roar(SoundEvents.PHANTOM_AMBIENT, 0.5f);
        }

        /** The bolt: only those still near the marked spot are struck. */
        public void strike() {
            if (mark == null || !(level() instanceof ServerLevel server)) return;
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(server);
            if (bolt != null) {
                bolt.moveTo(mark);
                bolt.setVisualOnly(true);
                server.addFreshEntity(bolt);
            }
            LivingEntity target = getTarget();
            for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, new AABB(mark, mark).inflate(3, 4, 3),
                    e -> e != this && (e == target || e instanceof Player))) {
                if (other.position().subtract(mark).multiply(1, 0, 1).length() <= 3) {
                    Guard.unblockable(() -> other.hurt(damageSources().mobAttack(this), 12));
                }
            }
            mark = null;
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            setNoGravity(stance() != SPENT);
            if (Moves.busy(this)) return; // one of its great moves has it
            LivingEntity target = getTarget();
            if (rest > 0) rest--;
            if (stance() == SPENT) {
                if (--time <= 0) {
                    stance(CALM, 0);
                    rest = 80;
                }
                return;
            }
            if (target == null) {
                setDeltaMovement(getDeltaMovement().scale(0.8));
                return;
            }
            getLookControl().setLookAt(target);
            if (stance() == ACTING) {
                // the dive
                fly(target.position(), 1.1);
                boolean hit = distanceTo(target) < 3;
                if (hit) doHurtTarget(target);
                if (hit || --time <= 0) stance(SPENT, 70);
                return;
            }
            double turn = tickCount * 0.03 + getId();
            fly(target.position().add(Math.cos(turn) * 10, 9, Math.sin(turn) * 10), 0.45);
            if (stance() == WINDING) {
                warn(mark, 3);
                if (--time <= 0) {
                    strike();
                    stance(CALM, 0);
                    rest = 60;
                }
            } else if (rest == 0 && distanceTo(target) < 28) {
                if (++strikes % 3 == 0) {
                    stance(ACTING, 40);
                    roar(SoundEvents.PHANTOM_SWOOP, 0.5f);
                } else {
                    call(target);
                }
            }
        }

        private void fly(Vec3 to, double speed) {
            Vec3 way = to.subtract(position());
            if (way.lengthSqr() > 1) way = way.normalize().scale(speed);
            setDeltaMovement(getDeltaMovement().scale(0.6).add(way.scale(0.4)));
            float yaw = (float) (Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
            setYRot(yaw);
            setYBodyRot(yaw);
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            // grounded after a dive, it is at its weakest
            return super.hurt(source, stance() == SPENT ? amount * 1.5f : amount);
        }
    }

    /** A cave brute plated across face and chest. Its slam throws down whoever is standing; its back is soft. */
    public static class Tyrant extends GreatBeast {
        public static final double SLAM = 6.5;

        public Tyrant(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            super.registerGoals();
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10));
        }

        /** The ground shakes: anyone with their feet on it, within reach, is thrown. */
        public void slam() {
            LivingEntity target = getTarget();
            for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SLAM, 2, SLAM),
                    e -> e != this && (e == target || e instanceof Player))) {
                if (!other.onGround() || distanceTo(other) > SLAM) continue;
                Guard.unblockable(() -> {
                    if (other.hurt(damageSources().mobAttack(this), 16)) {
                        other.setDeltaMovement(other.getDeltaMovement().add(0, 0.8, 0));
                        other.hurtMarked = true;
                    }
                });
            }
            roar(SoundEvents.GENERIC_EXPLODE.value(), 0.6f);
            if (level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 6, 2.5, 0.1, 2.5, 0);
            }
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            if (Moves.busy(this)) return; // one of its great moves has it
            LivingEntity target = getTarget();
            if (rest > 0) rest--;
            if (stance() == WINDING) {
                getNavigation().stop();
                warn(position(), SLAM);
                if (--time <= 0) {
                    slam();
                    stance(SPENT, 40);
                    rest = 120;
                }
            } else if (stance() == SPENT) {
                getNavigation().stop();
                if (--time <= 0) stance(CALM, 0);
            } else if (rest == 0 && target != null && distanceTo(target) < 6) {
                stance(WINDING, 26);
                roar(SoundEvents.RAVAGER_ROAR, 0.6f);
            }
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            Vec3 from = source.getSourcePosition();
            if (from != null) {
                Vec3 to = from.subtract(position()).multiply(1, 0, 1).normalize();
                if (to.dot(Vec3.directionFromRotation(0, yBodyRot)) > 0.3) {
                    amount *= 0.4f;
                    playSound(SoundEvents.ANVIL_LAND, 0.5f, 0.6f);
                }
            }
            return super.hurt(source, amount);
        }
    }
}

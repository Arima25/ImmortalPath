package com.immortalpath;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Human enemies. Bandits roam the dark; the Frost Lotus and Iron Mountain sects answer at their gates.
 * Every one of them fights with a weapon from the armoury and has a pattern of its own.
 */
public class Foes {
    // ---- bandits ----
    public static final DeferredHolder<EntityType<?>, EntityType<Bandit>> CUTTHROAT = bandit("cutthroat", 0.6f, 1.95f);
    public static final DeferredHolder<EntityType<?>, EntityType<Bandit>> ARCHER = bandit("bandit_archer", 0.6f, 1.95f);
    public static final DeferredHolder<EntityType<?>, EntityType<Bandit>> BRUTE = bandit("bandit_brute", 0.8f, 2.3f);
    public static final DeferredHolder<EntityType<?>, EntityType<Bandit>> CHIEFTAIN = bandit("bandit_chieftain", 0.7f, 2.1f);

    // ---- rival sects ----
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> FROST_DISCIPLE =
            rival("frost_disciple", Frost::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> FROST_ELDER =
            rival("frost_elder", Frost::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> IRON_DISCIPLE =
            rival("iron_disciple", Iron::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> IRON_ELDER =
            rival("iron_elder", Iron::new);

    public static final DeferredBlock<SectContent.SectGateBlock> FROST_GATE =
            gate("frost_gate", "frost", FROST_DISCIPLE, FROST_ELDER);
    public static final DeferredBlock<SectContent.SectGateBlock> IRON_GATE =
            gate("iron_gate", "iron", IRON_DISCIPLE, IRON_ELDER);

    // ---- the three great sects of the mortal world ----
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> LOOM_DISCIPLE =
            rival("loom_disciple", Loom::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> LOOM_ELDER =
            rival("loom_elder", AzureTiger::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> THUNDER_DISCIPLE =
            rival("thunder_disciple", Thunder::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> THUNDER_ELDER =
            rival("thunder_elder", ThunderLord::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> LANTERN_DISCIPLE =
            rival("lantern_disciple", Lantern::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> LANTERN_ELDER =
            rival("lantern_elder", Lantern::new);

    public static final DeferredBlock<SectContent.SectGateBlock> LOOM_GATE =
            gate("loom_gate", "loom", LOOM_DISCIPLE, LOOM_ELDER);
    public static final DeferredBlock<SectContent.SectGateBlock> THUNDER_GATE =
            gate("thunder_gate", "thunder", THUNDER_DISCIPLE, THUNDER_ELDER);
    public static final DeferredBlock<SectContent.SectGateBlock> LANTERN_GATE =
            gate("lantern_gate", "lantern", LANTERN_DISCIPLE, LANTERN_ELDER);

    // ---- the Ghost Valley, in the swamps ----
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> GHOST_DISCIPLE =
            rival("ghost_disciple", Ghost::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> GHOST_ELDER =
            rival("ghost_elder", GhostDevil::new);
    public static final DeferredBlock<SectContent.SectGateBlock> GHOST_GATE =
            gate("ghost_gate", "ghost", GHOST_DISCIPLE, GHOST_ELDER);

    static {
        SectContent.ITEMS.registerSimpleBlockItem(GHOST_GATE);
        SectContent.ITEMS.registerSimpleBlockItem(LOOM_GATE);
        SectContent.ITEMS.registerSimpleBlockItem(THUNDER_GATE);
        SectContent.ITEMS.registerSimpleBlockItem(LANTERN_GATE);
        SectContent.ITEMS.registerSimpleBlockItem(FROST_GATE);
        SectContent.ITEMS.registerSimpleBlockItem(IRON_GATE);
    }

    private static DeferredHolder<EntityType<?>, EntityType<Bandit>> bandit(String name, float width, float height) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(Bandit::new, MobCategory.MONSTER)
                .sized(width, height).clientTrackingRange(8).build(name));
    }

    private static DeferredHolder<EntityType<?>, EntityType<SectContent.SectFighter>> rival(
            String name, EntityType.EntityFactory<SectContent.SectFighter> factory) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(0.6f, 1.95f).clientTrackingRange(8).build(name));
    }

    private static DeferredBlock<SectContent.SectGateBlock> gate(String name, String sect,
            Supplier<EntityType<SectContent.SectFighter>> disciple, Supplier<EntityType<SectContent.SectFighter>> elder) {
        return SectContent.BLOCKS.registerBlock(name, p -> new SectContent.SectGateBlock(p, disciple, elder, sect),
                BlockBehaviour.Properties.of().strength(3f, 6f).requiresCorrectToolForDrops());
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            attributes(event, CUTTHROAT.get(), 20, 4, 0.34, 0);
            attributes(event, ARCHER.get(), 18, 3, 0.28, 0);
            attributes(event, BRUTE.get(), 55, 8, 0.22, 0.7);
            attributes(event, CHIEFTAIN.get(), 70, 6, 0.3, 0.4);
            attributes(event, FROST_DISCIPLE.get(), 26, 3, 0.29, 0);
            attributes(event, FROST_ELDER.get(), 90, 5, 0.31, 0.3);
            attributes(event, IRON_DISCIPLE.get(), 36, 4, 0.25, 0.4);
            attributes(event, IRON_ELDER.get(), 130, 7, 0.27, 0.8);
            attributes(event, LOOM_DISCIPLE.get(), 28, 4, 0.29, 0);
            attributes(event, LOOM_ELDER.get(), 100, 10, 0.3, 0.3);
            attributes(event, THUNDER_DISCIPLE.get(), 32, 5, 0.3, 0.2);
            attributes(event, THUNDER_ELDER.get(), 120, 11, 0.33, 0.5);
            attributes(event, LANTERN_DISCIPLE.get(), 30, 4, 0.28, 0.1);
            attributes(event, LANTERN_ELDER.get(), 110, 6, 0.28, 0.4);
            attributes(event, GHOST_DISCIPLE.get(), 30, 5, 0.3, 0.1);
            attributes(event, GHOST_ELDER.get(), 120, 11, 0.31, 0.6);
        });
        modBus.addListener((RegisterSpawnPlacementsEvent event) -> {
            for (var type : List.of(CUTTHROAT, ARCHER, BRUTE, CHIEFTAIN)) {
                event.register(type.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Monster::checkMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            }
        });
    }

    private static <T extends Monster> void attributes(EntityAttributeCreationEvent event, EntityType<T> type,
            double health, double damage, double speed, double steadiness) {
        event.put(type, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.KNOCKBACK_RESISTANCE, steadiness)
                .add(Attributes.FOLLOW_RANGE, 24)
                .build());
    }

    /** Area attacks hit players, soul shades and whatever is being fought, sparing fellow enemies. */
    private static boolean victim(Monster self, LivingEntity other) {
        if (other == self || !other.isAlive()) return false;
        if (other instanceof Player player) return !player.isCreative() && !player.isSpectator();
        return other instanceof SoulBanner.Shade || self.getTarget() == other;
    }

    static void burst(Entity at, ParticleOptions type, int count, double spread) {
        if (at.level() instanceof ServerLevel level) {
            level.sendParticles(type, at.getX(), at.getY() + 0.5, at.getZ(), count, spread, 0.3, spread, 0.05);
        }
    }

    private static void cry(Entity at, SoundEvent sound, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, at.getSoundSource(), 1f, pitch);
    }

    static void arm(Monster mob, Item item) {
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        mob.setDropChance(EquipmentSlot.MAINHAND, 0); // loot comes from the loot tables
    }

    private static void leap(Monster mob, Vec3 toward, double speed, double height) {
        Vec3 flat = new Vec3(toward.x, 0, toward.z).normalize();
        mob.setDeltaMovement(flat.x * speed, height, flat.z * speed);
        mob.hurtMarked = true;
    }

    /** All four bandits; the entity type decides the weapon and the pattern. */
    public static class Bandit extends Monster implements RangedAttackMob {
        private int retreat;
        private int windup;
        private int slamWait;
        private boolean calledForHelp;

        public Bandit(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            if (getType() == ARCHER.get()) {
                goalSelector.addGoal(2, new RangedBowAttackGoal<>(this, 1.0, 30, 15f));
            } else {
                goalSelector.addGoal(2, new MeleeAttackGoal(this, getType() == BRUTE.get() ? 1.0 : 1.15, false));
            }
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
            populateDefaultEquipmentSlots(level.getRandom(), difficulty);
            return data;
        }

        @Override
        protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
            arm(this, getType() == ARCHER.get() ? Items.BOW
                    : getType() == BRUTE.get() ? Arsenal.GREAT_SABRE.get()
                    : getType() == CHIEFTAIN.get() ? Arsenal.DAO.get() : Arsenal.TWIN_DAGGERS.get());
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            LivingEntity target = getTarget();
            if (slamWait > 0) slamWait--;
            if (windup > 0) {
                getNavigation().stop();
                burst(this, ParticleTypes.CRIT, 4, 0.8);
                if (--windup == 0) slam();
                return;
            }
            if (target == null) return;
            if (getType() == CUTTHROAT.get()) {
                // darts in, strikes, slips away again
                if (retreat > 0) {
                    retreat--;
                    Vec3 away = position().subtract(target.position()).normalize().scale(5);
                    getNavigation().moveTo(getX() + away.x, getY(), getZ() + away.z, 1.3);
                } else if (tickCount % 20 == 0 && onGround() && distanceToSqr(target) > 16 && distanceToSqr(target) < 64) {
                    leap(this, target.position().subtract(position()), 0.9, 0.35);
                }
            } else if (getType() == ARCHER.get()) {
                if (tickCount % 30 == 0 && onGround() && distanceToSqr(target) < 25) {
                    leap(this, position().subtract(target.position()), 0.9, 0.35);
                }
            } else if (getType() == BRUTE.get()) {
                if (slamWait == 0 && distanceToSqr(target) < 16) {
                    windup = 20;
                    slamWait = 100;
                    cry(this, SoundEvents.RAVAGER_ROAR, 0.8f);
                }
            } else if (getType() == CHIEFTAIN.get() && getHealth() < getMaxHealth() / 2) {
                callGang();
            }
        }

        /** The brute's overhead blow: everyone close is hurt and thrown upward. */
        void slam() {
            float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
            for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4, 1, 4),
                    e -> victim(this, e))) {
                if (other.hurt(damageSources().mobAttack(this), damage)) {
                    other.setDeltaMovement(other.getDeltaMovement().add(0, 0.6, 0));
                    other.hurtMarked = true;
                }
            }
            burst(this, ParticleTypes.EXPLOSION, 8, 2);
            cry(this, SoundEvents.GENERIC_EXPLODE.value(), 1.3f);
        }

        /** Once, when badly hurt, the chieftain whistles up cutthroats and rallies them. */
        boolean callGang() {
            if (calledForHelp || !(level() instanceof ServerLevel server)) return false;
            calledForHelp = true;
            for (int i = 0; i < 3; i++) {
                double angle = i * Math.PI * 2 / 3;
                Bandit helper = CUTTHROAT.get().spawn(server,
                        blockPosition().offset((int) Math.round(Math.cos(angle) * 2), 0, (int) Math.round(Math.sin(angle) * 2)),
                        MobSpawnType.MOB_SUMMONED);
                if (helper == null) continue;
                helper.setTarget(getTarget());
                helper.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200));
            }
            cry(this, SoundEvents.RAID_HORN.value(), 1f);
            return true;
        }

        @Override
        public boolean doHurtTarget(Entity target) {
            boolean hit = super.doHurtTarget(target);
            if (hit && target instanceof LivingEntity living) {
                if (getType() == CUTTHROAT.get() || getType() == CHIEFTAIN.get()) {
                    living.addEffect(new MobEffectInstance(Arsenal.BLEEDING, 60), this);
                }
                if (getType() == BRUTE.get()) living.addEffect(new MobEffectInstance(Arsenal.SUNDERED, 100), this);
                if (getType() == CUTTHROAT.get()) retreat = 30;
            }
            return hit;
        }

        @Override
        public void performRangedAttack(LivingEntity target, float power) {
            ItemStack bow = getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, Items.BOW));
            AbstractArrow arrow = ProjectileUtil.getMobArrow(this, new ItemStack(Items.ARROW), power, bow);
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            double dy = target.getY(0.33) - arrow.getY();
            arrow.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, 1.6f, 6);
            cry(this, SoundEvents.SKELETON_SHOOT, 1f);
            level().addFreshEntity(arrow);
        }

        @Override
        public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putBoolean("called_for_help", calledForHelp);
        }

        @Override
        public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            calledForHelp = tag.getBoolean("called_for_help");
        }
    }

    /** Shared by the rival sects: they arrive armed and keep their sect's name. */
    abstract static class Rival extends MortalSectNpc {
        Rival(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        abstract Item weapon();

        @Override
        protected java.util.List<Art> arts() {
            return java.util.List.of(); // the rival sects have patterns of their own, paid from the same qi
        }

        @Override
        @Nullable
        public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                            MobSpawnType reason, @Nullable SpawnGroupData data) {
            data = super.finalizeSpawn(level, difficulty, reason, data);
            arm(this, weapon());
            return data;
        }

        /** An elder below half health fights in earnest. */
        boolean secondPhase() {
            return isMaster() && getHealth() < getMaxHealth() / 2;
        }
    }

    /** A great sect: its disciples share one telegraphed art, its master fights by Moves. */
    abstract static class Great extends Rival {
        Great(EntityType<SectContent.SectFighter> type, Level level) {
            super(type, level);
        }

        abstract Art art();

        @Override
        protected java.util.List<Art> arts() {
            return isMaster() ? java.util.List.of() : java.util.List.of(art());
        }
    }

    /** Cerulean Loom Pavilion, of the northern grasslands. */
    public static class Loom extends Great {
        Loom(EntityType<SectContent.SectFighter> type, Level level) {
            super(type, level);
        }

        @Override
        public String sect() {
            return "loom";
        }

        @Override
        Item weapon() {
            return isMaster() ? Arsenal.UMBRELLA.get() : Arsenal.JIAN.get();
        }

        @Override
        Art art() {
            return SWORD_FLURRY;
        }
    }

    /** Gilded Thunder Court, of the western mountains. */
    public static class Thunder extends Great {
        Thunder(EntityType<SectContent.SectFighter> type, Level level) {
            super(type, level);
        }

        @Override
        public String sect() {
            return "thunder";
        }

        @Override
        Item weapon() {
            return isMaster() ? Arsenal.THUNDER_GREATSWORD.get() : Wild.IRON_SPEAR.get();
        }

        @Override
        Art art() {
            return SPEAR_LUNGE;
        }
    }

    /** Hollow Lantern Valley, of the south-eastern isles. */
    public static class Lantern extends Great {
        Lantern(EntityType<SectContent.SectFighter> type, Level level) {
            super(type, level);
        }

        @Override
        public String sect() {
            return "lantern";
        }

        @Override
        Item weapon() {
            return isMaster() ? Arsenal.IRON_STAFF.get() : Arsenal.TWIN_DAGGERS.get();
        }

        @Override
        Art art() {
            return DAGGER_POUNCE;
        }
    }

    /** The Ghost Valley: daggers out of the mist. Its master is the Ghost Devil. */
    public static class Ghost extends Great {
        Ghost(EntityType<SectContent.SectFighter> type, Level level) {
            super(type, level);
        }

        @Override
        public String sect() {
            return "ghost";
        }

        @Override
        Item weapon() {
            return isMaster() ? Arsenal.SPIRIT_PIPA.get() : Arsenal.TWIN_DAGGERS.get();
        }

        @Override
        Art art() {
            return DAGGER_POUNCE;
        }
    }

    /** Frost Lotus: fans that throw freezing waves. The elder steps behind you and rings the ground with frost. */
    public static class Frost extends Rival {
        Frost(EntityType<SectContent.SectFighter> type, Level level) {
            super(type, level);
        }

        @Override
        public String sect() {
            return "frost";
        }

        @Override
        Item weapon() {
            return isMaster() ? Arsenal.JIAN.get() : Arsenal.IRON_FAN.get();
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            LivingEntity target = getTarget();
            if (target == null || isMaster()) return; // the matron has a move set of her own, see Moves
            if (tickCount % 60 == 0 && distanceToSqr(target) < 100 && hasLineOfSight(target) && spendQi(12)) {
                frostWave(target);
            }
            if (secondPhase() && tickCount % 80 == 0 && spendQi(20)) {
                stepBehind(target);
                frostRing();
            }
        }

        private void chill(LivingEntity target, float damage) {
            if (target.hurt(damageSources().mobAttack(this), damage)) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), this);
                target.setTicksFrozen(target.getTicksFrozen() + 100);
            }
        }

        /** A wave of cold that reaches ten blocks toward the target. */
        void frostWave(LivingEntity target) {
            Vec3 start = getEyePosition();
            Vec3 aim = target.getEyePosition().subtract(start).normalize();
            for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(10),
                    e -> e != this && e.isAlive() && (e == target || victim(this, e)))) {
                Vec3 to = other.getEyePosition().subtract(start);
                if (to.length() <= 10 && to.normalize().dot(aim) > 0.85) chill(other, 3);
            }
            if (level() instanceof ServerLevel server) {
                for (double d = 1; d < 10; d += 0.7) {
                    Vec3 at = start.add(aim.scale(d));
                    server.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y - 0.3, at.z, 4, 0.2, 0.2, 0.2, 0.02);
                }
            }
            cry(this, SoundEvents.PLAYER_HURT_FREEZE, 1.4f);
        }

        private void frostRing() {
            for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4, 1, 4),
                    e -> victim(this, e))) {
                chill(other, 4);
            }
            burst(this, ParticleTypes.SNOWFLAKE, 120, 2.5);
            cry(this, SoundEvents.GLASS_BREAK, 0.6f);
        }

        private void stepBehind(LivingEntity target) {
            Vec3 behind = target.position().subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(2));
            burst(this, ParticleTypes.CLOUD, 20, 0.4);
            randomTeleport(behind.x, target.getY(), behind.z, false);
            burst(this, ParticleTypes.CLOUD, 20, 0.4);
        }
    }

    /** Iron Mountain: plants the staff to guard, then charges. The elder's charge ends in a quake. */
    public static class Iron extends Rival {
        private static final int GUARD_TICKS = 40, CHARGE_TICKS = 15;
        private int guard;
        private int charge;

        Iron(EntityType<SectContent.SectFighter> type, Level level) {
            super(type, level);
        }

        @Override
        public String sect() {
            return "iron";
        }

        @Override
        Item weapon() {
            return isMaster() ? Arsenal.GUANDAO.get() : Arsenal.IRON_STAFF.get();
        }

        void startGuard() {
            guard = GUARD_TICKS;
            cry(this, SoundEvents.ANVIL_PLACE, 1.5f);
        }

        @Override
        protected void customServerAiStep() {
            super.customServerAiStep();
            LivingEntity target = getTarget();
            if (charge > 0) {
                charge--;
                boolean reached = target != null && distanceToSqr(target) < 5;
                if (reached) doHurtTarget(target);
                if ((reached || charge == 0) && secondPhase()) quake();
                if (reached) charge = 0;
                return;
            }
            if (guard > 0) {
                getNavigation().stop();
                burst(this, ParticleTypes.WAX_ON, 2, 0.5);
                if (--guard == 0 && target != null) {
                    charge = CHARGE_TICKS;
                    leap(this, target.position().subtract(position()), 1.4, 0.25);
                    cry(this, SoundEvents.RAVAGER_ATTACK, 1.2f);
                }
                return;
            }
            if (!isMaster() && target != null && tickCount % 120 == 0 && distanceToSqr(target) > 9
                    && distanceToSqr(target) < 144 && spendQi(25)) {
                startGuard();
            }
        }

        private void quake() {
            for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4, 1, 4),
                    e -> victim(this, e))) {
                if (other.hurt(damageSources().mobAttack(this), 6)) {
                    other.addEffect(new MobEffectInstance(Arsenal.STUNNED, 30), this);
                }
            }
            burst(this, ParticleTypes.EXPLOSION, 6, 2);
            cry(this, SoundEvents.GENERIC_EXPLODE.value(), 0.9f);
        }

        /** While guarding, most of a blow is lost on the planted staff. */
        @Override
        public boolean hurt(DamageSource source, float amount) {
            return super.hurt(source, guard > 0 ? amount * 0.25f : amount);
        }

        @Override
        public boolean doHurtTarget(Entity target) {
            boolean hit = super.doHurtTarget(target);
            if (hit && target instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(Arsenal.STUNNED, 20), this);
            }
            return hit;
        }
    }
}

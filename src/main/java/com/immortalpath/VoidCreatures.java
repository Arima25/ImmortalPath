package com.immortalpath;

import com.immortalpath.AscensionPassage.Sign;
import com.immortalpath.AscensionPassage.Voyage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

/**
 * What lives between the worlds. All of them shrug off the five elements, and all of them can be set alight from
 * within: a weapon art, a parry or a Heart cultivator's blade wakes the tribulation they were born under, and they burst.
 */
public class VoidCreatures {
    public enum Kind { SCOUT, LEECH, MANTA, WATCHER }

    public static final DeferredHolder<EntityType<?>, EntityType<Scout>> SCOUT = register("void_scout", Scout::new, 1.1f, 0.9f);
    public static final DeferredHolder<EntityType<?>, EntityType<Leech>> LEECH = register("void_leech", Leech::new, 1.4f, 1.8f);
    public static final DeferredHolder<EntityType<?>, EntityType<Manta>> MANTA = register("void_manta", Manta::new, 3f, 0.9f);
    public static final DeferredHolder<EntityType<?>, EntityType<Watcher>> WATCHER = register("void_watcher", Watcher::new, 2.6f, 2.6f);

    private static <T extends Monster> DeferredHolder<EntityType<?>, EntityType<T>> register(
            String name, EntityType.EntityFactory<T> factory, float width, float height) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(width, height).clientTrackingRange(8).updateInterval(1).fireImmune().build(name));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(SCOUT.get(), stats(22, 7).build());
            event.put(LEECH.get(), stats(40, 5).build());
            event.put(MANTA.get(), stats(60, 11).build());
            event.put(WATCHER.get(), stats(80, 9).build());
        });
    }

    private static AttributeSupplier.Builder stats(double health, double damage) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7);
    }

    /** One of them comes up out of the dark, off to one side of the ship. */
    static Lifeform call(Voyage v, Kind kind) {
        int side = v.random.nextBoolean() ? 1 : -1;
        Vec3 at = v.at.add(side * (18 + v.random.nextInt(8)), kind == Kind.WATCHER ? 7 : 3 - v.random.nextInt(12),
                v.random.nextInt(19) - 9);
        Lifeform form = spawn(v.level, kind, at, side);
        if (form != null) form.ship = v;
        return form;
    }

    static Lifeform spawn(ServerLevel level, Kind kind, Vec3 at, int side) {
        Lifeform form = switch (kind) {
            case SCOUT -> SCOUT.get().create(level);
            case LEECH -> LEECH.get().create(level);
            case MANTA -> MANTA.get().create(level);
            case WATCHER -> WATCHER.get().create(level);
        };
        if (form == null) return null;
        form.moveTo(at.x, at.y, at.z, 0, 0);
        form.side = side;
        level.addFreshEntity(form);
        ImmortalSounds.VOID_SHRIEK.play(form);
        return form;
    }

    public abstract static class Lifeform extends Monster {
        public static final int DRIFT = 0, GATHER = 1, STRIKE = 2, SPENT = 3;
        /** The golden-and-colourless lightning takes this long to tear one apart. */
        public static final int FUSE = 16;
        private static final EntityDataAccessor<Integer> STANCE =
                SynchedEntityData.defineId(Lifeform.class, EntityDataSerializers.INT);
        private static final EntityDataAccessor<Integer> BURNING =
                SynchedEntityData.defineId(Lifeform.class, EntityDataSerializers.INT);
        private static final EntityDataAccessor<Vector3f> AIM =
                SynchedEntityData.defineId(Lifeform.class, EntityDataSerializers.VECTOR3);

        int side = 1, time, rest = 30, heartBlows;
        private Player lighter;
        /** The ship it came for, if it was called to one. */
        Voyage ship;

        Lifeform(EntityType<? extends Monster> type, Level level) {
            super(type, level);
            noPhysics = true;
            setNoGravity(true);
            xpReward = 15;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(STANCE, DRIFT);
            builder.define(BURNING, 0);
            builder.define(AIM, new Vector3f());
        }

        public int stance() {
            return entityData.get(STANCE);
        }

        void stance(int stance, int ticks) {
            entityData.set(STANCE, stance);
            time = ticks;
        }

        /** Ticks until it bursts, 0 while whole. */
        public int burning() {
            return entityData.get(BURNING);
        }

        public Vec3 aim() {
            return new Vec3(entityData.get(AIM));
        }

        void aim(Vec3 at) {
            entityData.set(AIM, at.toVector3f());
        }

        Voyage voyage() {
            return ship != null ? ship : AscensionPassage.near(level(), position());
        }

        /** Whoever smells most of immortal qi. */
        LivingEntity prey() {
            LivingEntity held = getTarget();
            if (held != null && held.isAlive() && held.level() == level()) return held;
            Player best = null;
            for (Player player : level().players()) {
                if (player.isAlive() && !player.isCreative() && !player.isSpectator() && player.distanceToSqr(this) < 64 * 64
                        && (best == null || player.distanceToSqr(this) < best.distanceToSqr(this))) best = player;
            }
            return best;
        }

        abstract void think(LivingEntity prey, Voyage voyage);

        @Override
        protected void customServerAiStep() {
            int fuse = burning();
            if (fuse > 0) {
                setDeltaMovement(getDeltaMovement().scale(0.7));
                if (fuse == 1) burst();
                else entityData.set(BURNING, fuse - 1);
                return;
            }
            LivingEntity prey = prey();
            if (prey == null) {
                setDeltaMovement(getDeltaMovement().scale(0.9));
                return;
            }
            think(prey, voyage());
        }

        /** They swim through nothing: no gravity, no ground, and walls mean little. */
        @Override
        public void travel(Vec3 input) {
            move(MoverType.SELF, getDeltaMovement());
        }

        void glide(Vec3 to, double speed) {
            Vec3 way = to.subtract(position());
            double far = way.length();
            Vec3 want = far < 0.05 ? Vec3.ZERO : way.scale(Math.min(speed, far) / far);
            setDeltaMovement(getDeltaMovement().scale(0.75).add(want.scale(0.25)));
        }

        void face(Vec3 at) {
            Vec3 to = at.subtract(position());
            setYRot((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90);
            yBodyRot = yHeadRot = getYRot();
        }

        // ---- the fire within ----

        private static boolean elemental(DamageSource source) {
            return source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_LIGHTNING)
                    || source.is(DamageTypeTags.IS_FREEZING) || source.is(DamageTypeTags.IS_EXPLOSION)
                    || source.is(DamageTypeTags.WITCH_RESISTANT_TO);
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (level().isClientSide || burning() > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
            if (elemental(source)) amount *= 0.3f;
            boolean art = DaoPath.striking();
            boolean hit = super.hurt(source, amount);
            if (hit && source.getEntity() instanceof Player player) {
                struck();
                boolean heart = source.getDirectEntity() == player
                        && DaoPath.of(Cultivation.of(player)) == DaoPath.Path.HEART && ++heartBlows % 3 == 0;
                if (isAlive() && !elemental(source) && (art || heart)) ignite(player);
            }
            return hit;
        }

        /** What a wound interrupts. */
        void struck() {}

        /** Wakes the tribulation inside it. */
        public boolean ignite(Player by) {
            if (burning() > 0 || !isAlive()) return false;
            lighter = by;
            entityData.set(BURNING, FUSE);
            stance(SPENT, FUSE);
            ImmortalSounds.TRIBULATION_CHARGE.play(this);
            return true;
        }

        void burst() {
            if (!(level() instanceof ServerLevel server)) return;
            Vec3 middle = position().add(0, getBbHeight() / 2, 0);
            AscensionPassage.show(server, Sign.BURST, middle, 4, 0, 12);
            AscensionPassage.sound(server, middle, ImmortalSounds.VOID_BURST);
            boolean met = false;
            for (Player player : server.players()) {
                if (player.isAlive() && !player.isSpectator() && player.position().distanceToSqr(middle) < 16) {
                    met |= AscensionPassage.meet(player, 0.14f, true);
                }
            }
            Voyage v = voyage();
            if (v != null && !met) {
                Vec3 to = middle.subtract(v.at);
                if (Math.abs(to.x) < 10 && Math.abs(to.z) < 20 && Math.abs(to.y) < 7) v.damage(6);
            }
            entityData.set(BURNING, 0);
            // one takes the next with it
            for (Lifeform other : server.getEntitiesOfClass(Lifeform.class, getBoundingBox().inflate(5),
                    l -> l != this && l.isAlive())) other.ignite(lighter);
            if (lighter != null) {
                Cultivation.addTraining(lighter, 10);
                lighter.giveExperiencePoints(xpReward);
            }
            discard();
        }

        /** A bite from close by, which a roll or a parry answers through {@link Guard}. */
        boolean bite(LivingEntity prey, boolean parry) {
            boolean[] hit = {false};
            float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
            Runnable blow = () -> hit[0] = prey.hurt(damageSources().mobAttack(this), damage);
            if (parry) blow.run();
            else Guard.unblockable(blow);
            return hit[0];
        }

        // ---- a thing of the void: it does not fall, burn, save or wander off ----

        @Override
        protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {}

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        protected boolean shouldDespawnInPeaceful() {
            return true;
        }

        @Override
        public void checkDespawn() {
            if (level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL
                    || tickCount > 200 && prey() == null && voyage() == null) discard();
        }

        @Override
        public boolean isPushable() {
            return false;
        }

        @Override
        protected void pushEntities() {}

        @Override
        protected SoundEvent getHurtSound(DamageSource source) {
            return SoundEvents.SCULK_CLICKING;
        }

        @Override
        protected SoundEvent getDeathSound() {
            return ImmortalSounds.VOID_SHRIEK.get();
        }

        @Override
        public boolean shouldRenderAtSqrDistance(double distance) {
            return distance < 160 * 160;
        }
    }

    /** Wriggling starlight and flesh. Lunges along a red line, and lies stunned in the planks if it misses. */
    public static class Scout extends Lifeform {
        public Scout(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        void think(LivingEntity prey, Voyage v) {
            switch (stance()) {
                case GATHER -> {
                    setDeltaMovement(getDeltaMovement().scale(0.8));
                    if (time > 5) aim(prey.position().add(0, 0.5, 0));
                    face(aim());
                    if (--time <= 0) stance(STRIKE, 12);
                }
                case STRIKE -> {
                    Vec3 way = aim().subtract(position());
                    if (way.lengthSqr() > 0.5) setDeltaMovement(way.normalize().scale(0.95));
                    if (getBoundingBox().inflate(0.35).intersects(prey.getBoundingBox())) {
                        bite(prey, false);
                        stance(SPENT, 26);
                    } else if (--time <= 0 || way.lengthSqr() <= 0.5) {
                        if (v != null) v.damage(2);
                        stance(SPENT, 34);
                    }
                }
                case SPENT -> {
                    setDeltaMovement(getDeltaMovement().scale(0.5));
                    if (--time <= 0) {
                        stance(DRIFT, 0);
                        rest = 30 + random.nextInt(30);
                    }
                }
                default -> {
                    double turn = tickCount * 0.05 + getId();
                    glide(prey.position().add(Math.cos(turn) * 7, 2.5 + Math.sin(turn * 2), Math.sin(turn) * 7), 0.5);
                    face(prey.position());
                    if (--rest <= 0 && distanceToSqr(prey) < 14 * 14) {
                        stance(GATHER, 18);
                        aim(prey.position().add(0, 0.5, 0));
                        Intent.warn(this, prey, false, 16);
                        ImmortalSounds.VOID_SHRIEK.play(this);
                    }
                }
            }
        }
    }

    /** A lantern that drinks. It hangs beside the rail and drains the ward, or, when there is none, the player. */
    public static class Leech extends Lifeform {
        public Leech(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        void think(LivingEntity prey, Voyage v) {
            Vec3 centre = v == null ? prey.position() : v.at;
            double bob = Math.sin((tickCount + getId() * 7) * 0.08) * 0.4;
            Vec3 perch = centre.add(side * (v == null ? 5 : 7.6), 0.9 + bob, (getId() % 5 - 2) * 3);
            glide(perch, 0.3);
            face(centre);
            if (rest > 0) {
                rest--;
                if (stance() != DRIFT) stance(DRIFT, 0);
                return;
            }
            if (position().distanceToSqr(perch) > 4) return;
            stance(STRIKE, 0);
            boolean ward = v != null && !v.broken;
            aim(ward ? v.at.add(side * 5.2, 1.6, getZ() - v.at.z) : prey.position().add(0, 1, 0));
            if (tickCount % 20 != 0) return;
            if (ward) {
                v.damage(1);
            } else if (prey instanceof Player player && distanceToSqr(player) < 16 * 16) {
                Cultivation c = Cultivation.of(player);
                c.energy = Math.max(0, c.energy - 12);
                Network.sync(player);
            }
        }

        /** Any wound cuts the thread. */
        @Override
        void struck() {
            rest = 70;
            stance(DRIFT, 0);
        }

        public boolean drinking() {
            return stance() == STRIKE;
        }
    }

    /** Wings of obsidian. It crosses the whole deck in one cut, and the cut can be turned aside. */
    public static class Manta extends Lifeform {
        private boolean landed;
        private double lane;

        public Manta(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        void think(LivingEntity prey, Voyage v) {
            Vec3 centre = v == null ? prey.position() : v.at;
            switch (stance()) {
                case GATHER -> {
                    if (time > 6) lane = prey.getZ();
                    glide(new Vec3(centre.x + side * 15, prey.getY() + 0.9, lane), 0.7);
                    aim(new Vec3(centre.x - side * 15, prey.getY() + 0.7, lane));
                    face(aim());
                    if (--time <= 0) {
                        stance(STRIKE, 26);
                        landed = false;
                    }
                }
                case STRIKE -> {
                    setDeltaMovement(aim().subtract(position()).normalize().scale(1.35));
                    if (!landed && getBoundingBox().inflate(0.4, 0.8, 0.5).intersects(prey.getBoundingBox())) {
                        landed = true;
                        bite(prey, true);
                    }
                    if (--time <= 0 || distanceToSqr(aim()) < 3) {
                        side = -side;
                        stance(SPENT, 50);
                    }
                }
                case SPENT -> {
                    // it hangs by the rail, winded
                    glide(new Vec3(centre.x + side * 7.4, centre.y + 1, lane), 0.6);
                    face(centre);
                    if (--time <= 0) {
                        stance(DRIFT, 0);
                        rest = 30 + random.nextInt(30);
                    }
                }
                default -> {
                    glide(centre.add(side * 20, 5 + Math.sin(tickCount * 0.06) * 2, Math.cos(tickCount * 0.03) * 9), 0.7);
                    face(position().add(getDeltaMovement()));
                    if (--rest <= 0) {
                        stance(GATHER, 34);
                        lane = prey.getZ();
                        Intent.warn(this, prey, true, 16);
                        ImmortalSounds.VOID_SHRIEK.play(this);
                    }
                }
            }
        }
    }

    /** Too many eyes, none of which close. A slow beam that scars the deck; any wound while it gathers blinds it. */
    public static class Watcher extends Lifeform {
        static final int CHARGE = 46;

        public Watcher(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        void think(LivingEntity prey, Voyage v) {
            Vec3 centre = v == null ? prey.position() : v.at;
            face(prey.position());
            switch (stance()) {
                case GATHER -> {
                    setDeltaMovement(getDeltaMovement().scale(0.8));
                    if (time > 9) aim(prey.position());
                    if (--time <= 0) fire(prey, v);
                }
                case SPENT -> {
                    glide(centre.add(side * 7.8, 1.2, Mth.clamp(prey.getZ() - centre.z, -9, 9)), 0.35);
                    if (--time <= 0) {
                        stance(DRIFT, 0);
                        rest = 50;
                    }
                }
                default -> {
                    glide(centre.add(side * 13, 5, Math.sin(tickCount * 0.02 + getId()) * 8), 0.35);
                    if (--rest <= 0 && distanceToSqr(prey) < 30 * 30) {
                        stance(GATHER, CHARGE);
                        aim(prey.position());
                        Intent.warn(this, prey, false, 16);
                        ImmortalSounds.TRIBULATION_CHARGE.play(this);
                    }
                }
            }
        }

        private void fire(LivingEntity prey, Voyage v) {
            stance(SPENT, 80);
            if (!(level() instanceof ServerLevel server)) return;
            Vec3 at = aim();
            AscensionPassage.show(server, Sign.SCAR, at, 1.6, 0, 100);
            AscensionPassage.sound(server, at, ImmortalSounds.VOID_BURST);
            if (prey.position().subtract(at).horizontalDistance() < 1.7) {
                if (prey instanceof Player player) AscensionPassage.meet(player, 0.24f, false);
                else prey.hurt(damageSources().mobAttack(this), 9);
            }
            if (v != null) v.damage(5);
            scar = at;
            scarLeft = 100;
        }

        private Vec3 scar;
        private int scarLeft;

        @Override
        public void aiStep() {
            super.aiStep();
            if (level().isClientSide || scarLeft <= 0) return;
            if (--scarLeft % 10 != 0) return;
            for (Player player : level().players()) {
                if (player.isAlive() && player.position().subtract(scar).horizontalDistance() < 1.5
                        && Math.abs(player.getY() - scar.y) < 2) AscensionPassage.hurt(player, 0.03f);
            }
        }

        @Override
        void struck() {
            if (stance() == GATHER) stance(SPENT, 90);
        }
    }

    /** At the Star-Grave the void leaks in, and so do its scouts: never more than three about one player. */
    static void haunt(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL || player.isCreative() || player.tickCount % 200 != 0
                || level.getEntitiesOfClass(Lifeform.class, new AABB(player.blockPosition()).inflate(48), Entity::isAlive).size() >= 3) return;
        double turn = player.getRandom().nextDouble() * Math.PI * 2;
        Kind kind = player.getRandom().nextInt(4) == 0 ? Kind.LEECH : Kind.SCOUT;
        spawn(level, kind, player.position().add(Math.cos(turn) * 24, 8, Math.sin(turn) * 24), 1);
    }
}

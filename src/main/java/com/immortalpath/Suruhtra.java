package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Suruhtra, the 176th child of Surtr, who stands before the Ascension Gate. A proud and careful fighter: he probes
 * with wide sweeps, commits to a slam only when the challenger's step is spent or their life is low, and springs
 * away behind a wall of magma the moment they hit him too hard.
 */
public class Suruhtra extends Monster {
    public enum Attack { NONE, CLEAVE, SLAM, RETREAT, AURA, METEOR, ASHEN, ECHO, TRANSITION, STAGGER }

    public enum Fx {
        TRENCH, ARC, EMBERS, HEAT, FISSURE, SHOCK, WALL, FLARE, BURST, FLASH, PILLAR, CRESCENT, SCORCH, RETICLE,
        GEYSER, PHANTOM, DOME, DUST, CLEAR
    }

    /** 2.8 seconds between the two lives, and the two seconds he kneels when his posture breaks. */
    public static final int TRANSITION_TICKS = 56, STAGGER_TICKS = 40;
    /** Harm within {@link #BURST_WINDOW} ticks, as a share of one bar, that makes him back away. */
    public static final float BURST_SHARE = 0.14f;
    private static final int BURST_WINDOW = 60, RETREAT_EVERY = 200, ECHO_EVERY = 500, RETURNS_AFTER = 72000;
    private static final int LOST_AFTER = 200, LEASH = 40;
    /** How far the sculpted body is scaled up: about eight blocks to the tips of his horns. */
    public static final float SCALE = 2.5f;
    /** Where he keeps watch: the foot of the stair below the gate. */
    public static final BlockPos POST = new BlockPos(0, SkyIsle.SURFACE + 1, -16);

    // ---- what he is made of and what he leaves ----

    public static final DeferredHolder<EntityType<?>, EntityType<Suruhtra>> TYPE = SectContent.ENTITIES.register("suruhtra",
            () -> EntityType.Builder.of(Suruhtra::new, MobCategory.MONSTER).sized(3.2f, 7.5f).fireImmune()
                    .clientTrackingRange(10).build("suruhtra"));
    /** Forged into the molten greatsword or the cinderheart spear. */
    public static final DeferredItem<Item> MAGMA_CORE = SectContent.ITEMS.registerSimpleItem("magma_core",
            new Item.Properties().fireResistant());
    /** Opens the Ascension Gate to a Pinnacle cultivator who lacks the comprehension or the insight. Spent on use. */
    public static final DeferredItem<Item> STELE = SectContent.ITEMS.register("ascension_stele",
            () -> new Item(new Item.Properties().stacksTo(1).fireResistant()) {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines,
                                            net.minecraft.world.item.TooltipFlag flag) {
                    lines.add(Component.translatable("item.immortalpath.ascension_stele.hint"));
                }
            });

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(TYPE.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 150).add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.0)
                .build()));
    }

    private static final EntityDataAccessor<Integer> MOVE = SynchedEntityData.defineId(Suruhtra.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BEAT = SynchedEntityData.defineId(Suruhtra.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(Suruhtra.class, EntityDataSerializers.INT);

    private record Harm(long at, float amount) {}

    /** A crescent of flame running along the ground. */
    private static final class Crescent {
        final Vec3 from, way;
        final long born;
        final List<LivingEntity> struck = new ArrayList<>();

        Crescent(Vec3 from, Vec3 way, long born) {
            this.from = from;
            this.way = way;
            this.born = born;
        }
    }

    private final ServerBossEvent bar = new ServerBossEvent(title(1), BossEvent.BossBarColor.RED,
            BossEvent.BossBarOverlay.PROGRESS);
    private final ArrayDeque<Harm> harm = new ArrayDeque<>();
    private final List<LivingEntity> struck = new ArrayList<>();
    private final List<Crescent> crescents = new ArrayList<>();
    private final List<Vec3> geysers = new ArrayList<>();
    private Attack attack = Attack.NONE, last = Attack.NONE;
    private int time, rest = 20, lonely;
    private float posture;
    private long nextRetreat, nextAura, nextEcho, wallUntil, lastStrain;
    private boolean greeted;
    private Vec3 aim = new Vec3(0, 0, 1), mark = Vec3.ZERO, wallAt = Vec3.ZERO, wallWay = new Vec3(0, 0, 1);
    private Vec3 seen = Vec3.ZERO, drift = Vec3.ZERO;
    @Nullable
    private Player quarry;
    @Nullable
    private BlockPos post;

    /** Client only: the tick at which the pose now held began. */
    public int poseBegan;

    public Suruhtra(EntityType<? extends Suruhtra> type, Level level) {
        super(type, level);
        xpReward = 500;
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOVE, 0).define(BEAT, 0).define(LIFE, 1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BEAT.equals(key)) poseBegan = tickCount;
    }

    /** The move he is shown making. */
    public Attack shown() {
        return Attack.values()[Mth.clamp(entityData.get(MOVE), 0, Attack.values().length - 1)];
    }

    public int phase() {
        return entityData.get(LIFE);
    }

    public Attack attack() {
        return attack;
    }

    public boolean transforming() {
        return attack == Attack.TRANSITION;
    }

    private static Component title(int phase) {
        return Component.translatable("bossbar.immortalpath.suruhtra_" + phase);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** His blade and fire reach far past his body, so he stays drawn while any of it could be in view. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(12, 8, 12);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    // ---- being struck ----

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (attack == Attack.TRANSITION) return false;
        // on one knee, and for as long as he recovers from his father's blow, he is open
        boolean open = attack == Attack.STAGGER || attack == Attack.ECHO && time > 30;
        float before = getHealth();
        if (!super.hurt(source, open ? amount * 1.4f : amount)) return false;
        if (source.getEntity() instanceof Player && !isDeadOrDying() && attack != Attack.TRANSITION) {
            weigh(before - getHealth());
        }
        return true;
    }

    /** Adds up what he has just taken; too much too fast and he will not stand and trade. */
    private void weigh(float lost) {
        long now = level().getGameTime();
        harm.add(new Harm(now, lost));
        while (!harm.isEmpty() && now - harm.peek().at > BURST_WINDOW) harm.poll();
        float sum = 0;
        for (Harm h : harm) sum += h.amount;
        if (sum < getMaxHealth() * BURST_SHARE || now < nextRetreat
                || attack == Attack.ECHO || attack == Attack.STAGGER || attack == Attack.RETREAT) return;
        LivingEntity target = getTarget();
        if (target == null) return;
        harm.clear();
        say("disengage");
        begin(Attack.RETREAT, target);
    }

    /** A clean parry tells on him; three in a row put him on a knee. */
    public void parried() {
        strain(34);
    }

    /** Posture damage, from a parry or a honed blade. */
    public void strain(float amount) {
        if (attack == Attack.STAGGER || attack == Attack.TRANSITION) return;
        lastStrain = level().getGameTime();
        posture += amount;
        if (posture >= 100) {
            posture = 0;
            cancel();
            show(Attack.STAGGER);
            fx(Fx.BURST, position().add(0, 3, 0), aim, 6, 14, 0);
            sound(SoundEvents.SHIELD_BREAK, 3, 0.5f);
            sound(SoundEvents.ANVIL_LAND, 2, 0.5f);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && phase() == 1 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            beginTransition();
            return;
        }
        if (level() instanceof ServerLevel server) {
            say("defeat_final");
            // whoever saw him fall may call the tribulation down by stillness alone, for the rest of this life
            for (Player witness : server.players()) {
                if (witness.distanceToSqr(this) < 64 * 64) Cultivation.of(witness).social.suruhtra = 1;
            }
            cancel();
            bar.removeAllPlayers();
            if (post != null && server.dimension() == SkyIsle.LEVEL) {
                Watch.of(server).returns = server.getGameTime() + RETURNS_AFTER;
                Watch.of(server).setDirty();
            }
        }
        super.die(source);
    }

    /** He goes to his knee and crumbles; he does not simply vanish. */
    @Override
    protected void tickDeath() {
        if (++deathTime >= 60 && !level().isClientSide && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    // ---- the tick ----

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (post == null) post = blockPosition();
        updateBar();
        long now = level().getGameTime();
        if (posture > 0 && now - lastStrain > 120) posture = Math.max(0, posture - 0.3f);
        hazards(now);
        if (attack == Attack.TRANSITION) {
            transitionStep();
            return;
        }
        if (quarry != null && !quarry.isAlive()) {
            quarry = null;
            say("player_defeat");
            setTarget(null);
        }
        LivingEntity target = getTarget();
        if (target instanceof Player player && player.isAlive()) quarry = player;
        if (target == null || !target.isAlive()) {
            if (attack != Attack.NONE) cancel();
            if ((greeted || phase() == 2) && ++lonely > LOST_AFTER) reset();
            return;
        }
        lonely = 0;
        // he does not leave his post
        if (position().distanceToSqr(Vec3.atBottomCenterOf(post)) > LEASH * LEASH) {
            teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
        }
        if (!greeted) {
            greeted = true;
            say("aggro");
            sound(SoundEvents.RAVAGER_ROAR, 3, 0.5f);
        }
        drift = seen.distanceToSqr(target.position()) < 9 ? target.position().subtract(seen) : Vec3.ZERO;
        seen = target.position();
        if (attack != Attack.NONE) {
            getNavigation().stop();
            perform(target);
            return;
        }
        double distance = distanceTo(target);
        getLookControl().setLookAt(target);
        if (distance > 7) getNavigation().moveTo(target, 1);
        else {
            getNavigation().stop();
            face(target);
        }
        if (distance < 5.5 && now >= nextAura) {
            begin(Attack.AURA, target);
            return;
        }
        if (rest > 0) {
            rest--;
            return;
        }
        if (hasLineOfSight(target) && distance < 30) {
            Attack next = choose(distance, opening(target));
            if (next != Attack.NONE) begin(next, target);
        }
    }

    /** Whether the challenger cannot easily get out of the way: the step is spent, or life is low. */
    public static boolean opening(LivingEntity target) {
        if (target.getHealth() < target.getMaxHealth() * 0.4f) return true;
        if (!(target instanceof Player player)) return false;
        return Cultivation.of(player).knows(Skills.Skill.VOID_STEP) ? VoidStep.charges(player) <= 0
                : Guard.rolledWithin(player, 30);
    }

    /** What he does from this far off, given whether he sees an opening. */
    public Attack choose(double distance, boolean opening) {
        List<Attack> options = new ArrayList<>();
        boolean echo = level().getGameTime() >= nextEcho;
        if (phase() == 1) {
            if (distance <= 9) options.add(opening ? Attack.SLAM : Attack.CLEAVE);
            else if (distance <= 18) options.add(Attack.SLAM);
        } else if (opening && echo && distance <= 18) {
            return Attack.ECHO;
        } else if (distance <= 9) {
            options.add(Attack.CLEAVE);
            options.add(Attack.METEOR);
        } else {
            options.add(Attack.METEOR);
            options.add(Attack.ASHEN);
            if (echo && distance <= 18) options.add(Attack.ECHO);
        }
        if (options.size() > 1) options.remove(last);
        return options.isEmpty() ? Attack.NONE : options.get(random.nextInt(options.size()));
    }

    // ---- the moves ----

    private void show(Attack next) {
        attack = next;
        time = 0;
        entityData.set(MOVE, next.ordinal());
        entityData.set(BEAT, entityData.get(BEAT) + 1);
    }

    /** Starts a move with its warning. */
    public void begin(Attack next, LivingEntity target) {
        show(next);
        last = next;
        struck.clear();
        getNavigation().stop();
        face(target);
        long now = level().getGameTime();
        Intent.warn(this, target, next);
        switch (next) {
            case CLEAVE -> {
                fx(Fx.TRENCH, position(), aim, 7, 18, 0);
                sound(SoundEvents.GRINDSTONE_USE, 2.5f, 0.5f);
            }
            case SLAM -> {
                mark = target.position();
                fx(Fx.HEAT, mark, aim, 3, 18, 0);
                sound(SoundEvents.LAVA_AMBIENT, 3, 0.5f);
                sound(SoundEvents.WARDEN_HEARTBEAT, 3, 0.6f);
            }
            case RETREAT -> {
                nextRetreat = now + RETREAT_EVERY;
                fx(Fx.DUST, position(), aim, 5, 14, 0);
                setDeltaMovement(aim.x * -1.5, 0.55, aim.z * -1.5);
                hurtMarked = true;
                sound(SoundEvents.BLAZE_SHOOT, 2, 0.6f);
            }
            case AURA -> {
                nextAura = now + 100 + random.nextInt(21);
                fx(Fx.FLARE, position(), aim, 7, 12, 0);
                sound(SoundEvents.FIRECHARGE_USE, 2, 0.5f);
            }
            case METEOR -> {
                crescents.clear();
                setDeltaMovement(aim.x * -1.1, 0.5, aim.z * -1.1);
                hurtMarked = true;
                fx(Fx.TRENCH, position(), aim, 7, 16, 0);
                sound(SoundEvents.GRINDSTONE_USE, 3, 0.7f);
            }
            case ASHEN -> {
                geysers.clear();
                sound(SoundEvents.BEACON_POWER_SELECT, 3, 0.5f);
            }
            case ECHO -> {
                nextEcho = now + ECHO_EVERY;
                say("ultimate");
                fx(Fx.PHANTOM, position(), aim, 18, 36, 0);
                sound(SoundEvents.WARDEN_SONIC_CHARGE, 4, 0.5f);
                sound(SoundEvents.RAVAGER_ROAR, 3, 0.4f);
            }
            default -> {}
        }
    }

    private void perform(LivingEntity target) {
        time++;
        switch (attack) {
            case CLEAVE -> cleave(target);
            case SLAM -> slam(target);
            case RETREAT -> {
                if (time < 8) face(target);
                if (time == 9) raiseWall(target);
                if (time >= 22) end(20);
            }
            case AURA -> {
                if (time == 12) {
                    fx(Fx.SHOCK, position(), aim, 7, 10, 1);
                    sound(SoundEvents.GENERIC_EXPLODE.value(), 2.5f, 1.2f);
                    for (LivingEntity foe : marks(12)) {
                        Vec3 away = foe.position().subtract(position()).multiply(1, 0, 1);
                        if (away.length() <= 7 && Math.abs(foe.getY() - getY()) < 4 && blow(foe, 0.7f, false)) {
                            shove(foe, away, 1.1, 0.4);
                        }
                    }
                }
                if (time >= 22) end(10);
            }
            case METEOR -> meteor(target);
            case ASHEN -> ashen(target);
            case ECHO -> echo(target);
            case STAGGER -> {
                if (time >= STAGGER_TICKS) end(10);
            }
            default -> {}
        }
    }

    /** The blade drags back, then sweeps the whole front and throws a low wave of embers past it. */
    private void cleave(LivingEntity target) {
        if (time < 12) face(target);
        if (time == 16) {
            fx(Fx.ARC, position(), aim, 10, 10, 0);
            fx(Fx.EMBERS, position(), aim, 14, 12, 0);
            sound(SoundEvents.BLAZE_SHOOT, 3, 0.5f);
            sound(SoundEvents.ANVIL_LAND, 1.5f, 0.6f);
            for (LivingEntity foe : marks(16)) {
                Vec3 to = foe.position().subtract(position()).multiply(1, 0, 1);
                if (to.length() <= 10 && to.dot(aim) >= -0.2 && Math.abs(foe.getY() - getY()) < 3.5
                        && blow(foe, 1f, true)) {
                    struck.add(foe);
                    shove(foe, to, 1.0, 0.35);
                }
            }
        }
        if (time > 16 && time <= 24) front(10 + (time - 16) * 0.5, 0.5f);
        if (time >= 34) end(14);
    }

    /** The ember wave: low, so a jump clears it. */
    private void front(double radius, float power) {
        for (LivingEntity foe : marks(20)) {
            Vec3 to = foe.position().subtract(position()).multiply(1, 0, 1);
            if (!struck.contains(foe) && foe.onGround() && to.dot(aim) > 0 && Math.abs(to.length() - radius) < 0.6) {
                struck.add(foe);
                blow(foe, power, true);
            }
        }
    }

    /** Both hands overhead, then a line of magma pillars toward where you stood and a ring about his feet. */
    private void slam(LivingEntity target) {
        if (time < 14) {
            face(target);
            mark = target.position();
            if (time % 4 == 0) fx(Fx.HEAT, mark, aim, 3, 19 - time, 0);
        }
        double length = Math.min(22, mark.subtract(position()).horizontalDistance() + 4);
        if (time == 18) {
            fx(Fx.FISSURE, position(), aim, (float) length, 26, 0);
            fx(Fx.SHOCK, position(), aim, 11, 14, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 4, 0.4f);
            sound(SoundEvents.LAVA_EXTINGUISH, 2, 0.6f);
        }
        if (time >= 18 && time <= 32) {
            double reach = (time - 17) * 1.6, ring = (time - 17) * 0.75;
            for (LivingEntity foe : marks(26)) {
                if (struck.contains(foe) || Math.abs(foe.getY() - getY()) > 4) continue;
                Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
                double along = flat.dot(aim), across = flat.subtract(aim.scale(along)).length();
                if (along > 0 && along <= Math.min(length, reach) && along > reach - 2.5 && across <= 1.8) {
                    struck.add(foe);
                    if (blow(foe, 1.3f, false)) shove(foe, aim, 0.3, 0.8);
                } else if (ring <= 11 && foe.onGround() && Math.abs(flat.length() - ring) < 0.55) {
                    struck.add(foe);
                    blow(foe, 0.7f, false);
                }
            }
        }
        if (time >= 44) end(18);
    }

    private void raiseWall(LivingEntity target) {
        face(target);
        wallAt = position();
        wallWay = aim;
        wallUntil = level().getGameTime() + 60;
        fx(Fx.WALL, wallAt, wallWay, 6.5f, 60, 0);
        sound(SoundEvents.LAVA_POP, 3, 0.5f);
        sound(SoundEvents.ANVIL_LAND, 2, 0.4f);
    }

    /** Three crescents, staggered, across the whole field. */
    private void meteor(LivingEntity target) {
        if (time < 14) face(target);
        if (time == 14 || time == 21 || time == 28) {
            face(target);
            Vec3 way = AzureTiger.turned(aim, time == 14 ? -14 : time == 21 ? 14 : 0);
            crescents.add(new Crescent(position(), way, level().getGameTime()));
            fx(Fx.CRESCENT, position(), way, 28, 19, time == 21 ? 1 : 0);
            fx(Fx.SCORCH, position(), way, 28, 100, 0);
            sound(SoundEvents.BLAZE_SHOOT, 3, 0.4f);
            sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2, 0.6f);
        }
        if (time >= 46) end(16);
    }

    /** Reticles close on where you are going, then burst one after another. */
    private void ashen(LivingEntity target) {
        face(target);
        if (time <= 20 && time % 4 == 0) {
            int index = time / 4 - 1;
            // the later ones lead further, so running straight does not save you
            Vec3 at = target.position().add(drift.multiply(1, 0, 1).scale(index * 4.0));
            geysers.add(at);
            fx(Fx.RETICLE, at, aim, 2, 28 - time + index * 5, 0);
            sound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 3, 0.5f + index * 0.1f);
        }
        if (time >= 28 && time <= 48 && (time - 28) % 5 == 0) {
            int index = (time - 28) / 5;
            if (index < geysers.size()) {
                Vec3 at = geysers.get(index);
                fx(Fx.GEYSER, at, aim, 2, 20, 0);
                level().playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 2, 0.8f);
                for (LivingEntity foe : marks(32)) {
                    Vec3 to = foe.position().subtract(at);
                    if (to.horizontalDistance() <= 2 && Math.abs(to.y) < 4 && blow(foe, 1.1f, false)) {
                        shove(foe, to.lengthSqr() < 0.01 ? aim : to, 0.25, 0.85);
                    }
                }
            }
        }
        if (time >= 62) end(18);
    }

    /** His father's blade, twice the length of his own: one crash, a dome of fire and rings running out. */
    private void echo(LivingEntity target) {
        if (time < 24) face(target);
        if (time == 30) {
            mark = position().add(aim.scale(9));
            fx(Fx.BURST, mark, aim, 6, 14, 0);
            fx(Fx.FLASH, mark, aim, 1, 4, 0);
            fx(Fx.DOME, mark, aim, 10, 24, 0);
            fx(Fx.SHOCK, mark, aim, 22, 30, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 6, 0.3f);
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 4, 0.5f);
            sound(SoundEvents.END_PORTAL_SPAWN, 2, 0.5f);
            for (LivingEntity foe : marks(32)) {
                Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
                double along = flat.dot(aim), across = flat.subtract(aim.scale(along)).length();
                boolean bladed = along > 0 && along <= 18 && across <= 3;
                boolean domed = foe.position().subtract(mark).horizontalDistance() <= 10;
                if ((bladed || domed) && Math.abs(foe.getY() - getY()) < 9 && blow(foe, 2.2f, false)) {
                    struck.add(foe);
                    shove(foe, flat, 1.4, 0.6);
                }
            }
        }
        if (time > 30 && time <= 60) {
            double ring = 10 + (time - 30) * 0.4;
            for (LivingEntity foe : marks(32)) {
                if (!struck.contains(foe) && foe.onGround()
                        && Math.abs(foe.position().subtract(mark).horizontalDistance() - ring) < 0.5) {
                    struck.add(foe);
                    blow(foe, 0.8f, false);
                }
            }
        }
        // 1.6 seconds of recovery after the crash
        if (time >= 62) end(6);
    }

    /** The wall and the crescents run on their own, whatever he does next. */
    private void hazards(long now) {
        if (now < wallUntil) {
            for (LivingEntity foe : marks(16)) {
                Vec3 to = foe.position().subtract(wallAt);
                double out = to.horizontalDistance();
                if (Math.abs(out - 6.5) < 0.9 && Math.abs(to.y) < 3 && onWall(to)) {
                    shove(foe, to.scale(out < 6.5 ? -1 : 1), 0.55, 0.3);
                    if (foe.invulnerableTime == 0) Guard.unblockable(() -> foe.hurt(damageSources().onFire(), 3));
                }
            }
            for (Projectile shot : level().getEntitiesOfClass(Projectile.class, new AABB(wallAt, wallAt).inflate(8, 5, 8))) {
                Vec3 to = shot.position().subtract(wallAt);
                if (Math.abs(to.horizontalDistance() - 6.5) < 1 && onWall(to) && shot.getOwner() != this) shot.discard();
            }
        }
        for (int i = crescents.size() - 1; i >= 0; i--) {
            Crescent c = crescents.get(i);
            double run = (now - c.born) * 1.5;
            if (run > 28) {
                crescents.remove(i);
                continue;
            }
            for (LivingEntity foe : marks(36)) {
                Vec3 flat = foe.position().subtract(c.from).multiply(1, 0, 1);
                double along = flat.dot(c.way), across = flat.subtract(c.way.scale(along)).length();
                if (!c.struck.contains(foe) && Math.abs(along - run) <= 1 && across <= 2
                        && Math.abs(foe.getY() - c.from.y) < 4) {
                    c.struck.add(foe);
                    if (blow(foe, 1.2f, false)) shove(foe, c.way, 0.8, 0.4);
                }
            }
        }
    }

    private boolean onWall(Vec3 from) {
        Vec3 flat = from.multiply(1, 0, 1);
        return flat.lengthSqr() > 0.01 && flat.normalize().dot(wallWay) > 0.45;
    }

    private void end(int breath) {
        show(Attack.NONE);
        rest = phase() == 2 ? Math.max(4, breath - 6) : breath;
    }

    // ---- one life into the next ----

    public void beginTransition() {
        cancel();
        entityData.set(LIFE, 2);
        show(Attack.TRANSITION);
        posture = 0;
        harm.clear();
        setHealth(1);
        bar.setName(title(2));
        say("transition");
        fx(Fx.FLASH, position(), aim, 1, 3, 0);
        sound(SoundEvents.DEEPSLATE_BREAK, 4, 0.4f);
        sound(SoundEvents.GENERIC_EXPLODE.value(), 3, 0.5f);
    }

    private void transitionStep() {
        time++;
        getNavigation().stop();
        if (time < 8) setDeltaMovement(aim.x * -0.25, getDeltaMovement().y, aim.z * -0.25);
        if (time == 24) {
            fx(Fx.PILLAR, position(), aim, 5, 40, 0);
            fx(Fx.SHOCK, position(), aim, 12, 16, 0);
            sound(SoundEvents.BLAZE_SHOOT, 4, 0.3f);
            sound(SoundEvents.FIRE_AMBIENT, 4, 0.4f);
            sound(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), 6, 0.5f);
            for (LivingEntity foe : marks(18)) {
                Vec3 away = foe.position().subtract(position()).multiply(1, 0, 1);
                if (away.length() < 12) shove(foe, away, 1.1, 0.4);
            }
        }
        if (time >= 24) setHealth(Math.max(1, getMaxHealth() * (time - 24) / (TRANSITION_TICKS - 24f)));
        if (time >= TRANSITION_TICKS) {
            setHealth(getMaxHealth());
            nextEcho = level().getGameTime() + 200;
            show(Attack.NONE);
            rest = 10;
        }
    }

    private void cancel() {
        show(Attack.NONE);
        struck.clear();
        crescents.clear();
        geysers.clear();
        wallUntil = 0;
        setDeltaMovement(Vec3.ZERO);
        fx(Fx.CLEAR, position(), aim, 0, 1, 0);
    }

    private void reset() {
        cancel();
        entityData.set(LIFE, 1);
        greeted = false;
        lonely = 0;
        posture = 0;
        quarry = null;
        harm.clear();
        nextRetreat = nextAura = nextEcho = 0;
        setHealth(getMaxHealth());
        setTarget(null);
        bar.setName(title(1));
        bar.removeAllPlayers();
        if (post != null) teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
    }

    // ---- what the blows touch ----

    private List<LivingEntity> marks(double reach) {
        List<LivingEntity> marks = new ArrayList<>(level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator()));
        LivingEntity target = getTarget();
        if (target != null && target.isAlive() && !(target instanceof Player)) marks.add(target);
        return marks;
    }

    private boolean blow(LivingEntity foe, float power, boolean parry) {
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * power;
        foe.invulnerableTime = 0;
        boolean[] landed = new boolean[1];
        Runnable strike = () -> landed[0] = foe.hurt(damageSources().mobAttack(this), damage);
        if (parry) strike.run();
        else Guard.unblockable(strike);
        return landed[0];
    }

    private static void shove(LivingEntity foe, Vec3 away, double force, double lift) {
        Vec3 flat = away.multiply(1, 0, 1).normalize();
        foe.setDeltaMovement(flat.x * force, lift, flat.z * force);
        foe.hurtMarked = true;
    }

    private void face(LivingEntity target) {
        Vec3 way = target.position().subtract(position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.01) return;
        aim = way.normalize();
        float yaw = (float) (Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    /** Whether he stands between this player and the gate: while he fights them it will not open. */
    static boolean bars(Player player) {
        return !player.level().getEntitiesOfClass(Suruhtra.class, player.getBoundingBox().inflate(64),
                s -> s.isAlive() && s.getTarget() == player).isEmpty();
    }

    // ---- telling the players ----

    private void say(String line) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 48 * 48 && player.connection.hasChannel(Effect.TYPE)) {
                player.displayClientMessage(Component.translatable("suruhtra.immortalpath." + line), false);
            }
        }
    }

    private void updateBar() {
        if (tickCount % 5 != 0 && attack != Attack.TRANSITION) return;
        if (!(level() instanceof ServerLevel server)) return;
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        boolean fighting = greeted || phase() == 2 || getHealth() < getMaxHealth();
        for (ServerPlayer player : server.players()) {
            if (fighting && isAlive() && player.distanceToSqr(this) < 48 * 48) bar.addPlayer(player);
            else bar.removePlayer(player);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), volume, pitch);
    }

    private void fx(Fx kind, Vec3 at, Vec3 way, float size, int ticks, int extra) {
        send(this, new Effect(getId(), kind.ordinal(), at, way, size, ticks, extra));
    }

    private static void send(net.minecraft.world.entity.Entity from, Effect effect) {
        if (!(from.level() instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(from) < 72 * 72 && player.connection.hasChannel(Effect.TYPE)) {
                PacketDistributor.sendToPlayer(player, effect);
            }
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BLAZE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 2;
    }

    @Override
    public float getVoicePitch() {
        return 0.5f;
    }

    // ---- what is left behind ----

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        drop(level, new ItemStack(STELE.get()));
        drop(level, new ItemStack(MAGMA_CORE.get()));
        if (random.nextFloat() < 0.005f) drop(level, new ItemStack(Arsenal.MOLTEN_GREATSWORD.get()));
        // the only way to the Void-Severing Eclipse
        if (random.nextFloat() < 0.1f) drop(level, new ItemStack(SectContent.manual(Skills.Skill.VOID_ECLIPSE)));
    }

    private void drop(ServerLevel level, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, getX(), getY() + 0.5, getZ(), stack);
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (post != null) tag.putLong("suruhtra_post", post.asLong());
        tag.putInt("suruhtra_life", phase());
        tag.putBoolean("suruhtra_rising", attack == Attack.TRANSITION);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("suruhtra_post")) post = BlockPos.of(tag.getLong("suruhtra_post"));
        if (tag.getInt("suruhtra_life") == 2) {
            entityData.set(LIFE, 2);
            bar.setName(title(2));
        }
        if (tag.getBoolean("suruhtra_rising")) setHealth(getMaxHealth());
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        bar.removeAllPlayers();
        super.remove(reason);
    }

    // ---- the watch over the gate ----

    /** When he may next stand at his post, kept with the sky realm. */
    public static class Watch extends SavedData {
        long returns;

        static Watch of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Watch::new, (tag, lookup) -> {
                Watch watch = new Watch();
                watch.returns = tag.getLong("returns");
                return watch;
            }), "immortalpath_suruhtra");
        }

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
            tag.putLong("returns", returns);
            return tag;
        }
    }

    /** Sets him at his post when someone comes near and he is not already there. */
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        arts(level);
        if (level.dimension() != SkyIsle.LEVEL || level.getGameTime() % 40 != 0
                || level.getDifficulty() == Difficulty.PEACEFUL || level.getGameTime() < Watch.of(level).returns) return;
        Vec3 at = Vec3.atBottomCenterOf(POST);
        if (level.players().stream().noneMatch(p -> p.isAlive() && !p.isSpectator() && p.distanceToSqr(at) < 80 * 80)
                || !level.areEntitiesLoaded(ChunkPos.asLong(POST))
                || !level.getEntities(TYPE.get(), s -> s.isAlive()).isEmpty()) return;
        Suruhtra guard = TYPE.get().spawn(level, POST, MobSpawnType.EVENT);
        if (guard != null) {
            guard.post = POST;
            guard.setYRot(0);
            guard.setYBodyRot(0);
        }
    }

    // ---- the greatsword's art ----

    private static final int ART_COST = 30, ART_COOLDOWN = 120;

    /** A player's crescent in flight, or the wall left behind a leap. */
    private record Art(ServerPlayer player, ServerLevel level, Vec3 from, Vec3 way, long born, boolean wall,
                       List<LivingEntity> struck) {}

    private static final List<Art> ARTS = new ArrayList<>();

    /** A crescent of flame; sneaking, a leap back behind a wall of magma. */
    static boolean moltenArt(Player player) {
        Cultivation c = Cultivation.of(player);
        ItemStack held = player.getMainHandItem();
        String problem = c.rank() < 2 ? "rank_too_low" : player.getCooldowns().isOnCooldown(held.getItem()) ? "cooling"
                : c.energy < ART_COST ? "no_energy" : null;
        if (problem != null) {
            player.displayClientMessage(Component.translatable("msg.immortalpath." + problem), true);
            return false;
        }
        c.energy -= ART_COST;
        player.getCooldowns().addCooldown(held.getItem(), ART_COOLDOWN);
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (player.isShiftKeyDown()) {
            Vec3 feet = player.position();
            player.setDeltaMovement(look.x * -1.2, 0.45, look.z * -1.2);
            player.hurtMarked = true;
            player.fallDistance = 0;
            art(player, feet.subtract(look.scale(1.5)), look, true);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.LAVA_POP,
                    SoundSource.PLAYERS, 2, 0.5f);
        } else {
            art(player, player.position(), look, false);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLAZE_SHOOT,
                    SoundSource.PLAYERS, 1, 0.5f);
        }
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        Cultivation.addTraining(player, 1);
        Network.sync(player);
        return true;
    }

    private static void art(Player player, Vec3 from, Vec3 way, boolean wall) {
        if (!(player instanceof ServerPlayer server) || !(player.level() instanceof ServerLevel level)) return;
        if (ARTS.size() >= 32) ARTS.remove(0);
        ARTS.add(new Art(server, level, from, way, level.getGameTime(), wall, new ArrayList<>()));
        send(player, new Effect(player.getId(), (wall ? Fx.WALL : Fx.CRESCENT).ordinal(), from, way, wall ? 2.5f : 14,
                wall ? 40 : 14, 0));
    }

    private static void arts(ServerLevel level) {
        for (int i = ARTS.size() - 1; i >= 0; i--) {
            Art art = ARTS.get(i);
            if (art.level != level) continue;
            long age = level.getGameTime() - art.born;
            if (age > (art.wall ? 40 : 14) || !art.player.isAlive() || art.player.level() != level) {
                ARTS.remove(i);
                continue;
            }
            float damage = 6 + Cultivation.of(art.player).rank() * 2;
            for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(art.from, art.from).inflate(16, 4, 16),
                    e -> e != art.player && e.isAlive() && !e.isAlliedTo(art.player))) {
                Vec3 flat = foe.position().subtract(art.from).multiply(1, 0, 1);
                if (art.wall) {
                    // the wall only turns aside what would come through it
                    if (foe instanceof Monster && Math.abs(flat.length() - 2.5) < 0.9 && flat.normalize().dot(art.way) > 0.45) {
                        shove(foe, flat, 0.7, 0.3);
                        foe.igniteForSeconds(3);
                    }
                    continue;
                }
                double along = flat.dot(art.way), across = flat.subtract(art.way.scale(along)).length();
                if (!art.struck.contains(foe) && Math.abs(along - age) <= 1.2 && across <= 1.8
                        && Math.abs(foe.getY() - art.from.y) < 3) {
                    art.struck.add(foe);
                    foe.invulnerableTime = 0;
                    if (foe.hurt(level.damageSources().playerAttack(art.player), damage)) foe.igniteForSeconds(3);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ARTS.clear();
    }

    // ---- payload ----

    public record Effect(int source, int kind, Vec3 at, Vec3 way, float size, int ticks, int extra)
            implements CustomPacketPayload {
        public static final Type<Effect> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "suruhtra_fx"));
        public static final StreamCodec<FriendlyByteBuf, Effect> CODEC = StreamCodec.of(
                (buf, e) -> {
                    buf.writeVarInt(e.source);
                    buf.writeVarInt(e.kind);
                    buf.writeVec3(e.at);
                    buf.writeVec3(e.way);
                    buf.writeFloat(e.size);
                    buf.writeVarInt(e.ticks);
                    buf.writeInt(e.extra);
                },
                buf -> new Effect(buf.readVarInt(), buf.readVarInt(), buf.readVec3(), buf.readVec3(), buf.readFloat(),
                        buf.readVarInt(), buf.readInt()));

        @Override
        public Type<Effect> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Effect.TYPE, Effect.CODEC, (p, context) -> SuruhtraClient.accept(p));
    }
}

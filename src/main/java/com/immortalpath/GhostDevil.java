package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The White Bone Ghost Devil of the Ghost Valley, who wears a fairy's face. Her first life plays the pipa and calls the
 * dead; her second burns, with a sword and circling notes; when she seems to die, the third comes from behind, takes
 * the weapon out of her challenger's hand, and keeps it until it is beaten out of her.
 */
public class GhostDevil extends Foes.Ghost implements CourtMaster {
    public enum Attack { NONE, MELODY, SUMMON, SNARE, GALE, LOTUS, BARRAGE, DRONE_DASH, MIRROR, GRASP, HORDE, GUILLOTINE }

    public static final int TRANSITION = 56, FADE = 70, ARRIVE = 40, STRIKE = 56, STAGGER = 60;
    public static final int WAVE = 10, DRONES = 6;
    public static final float MAX_POSTURE = 100;
    public static final ResourceKey<DamageType> BACKSTAB = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "bone_blade"));

    private static final EntityDataAccessor<Integer> FORM =
            SynchedEntityData.defineId(GhostDevil.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> SEIZED =
            SynchedEntityData.defineId(GhostDevil.class, EntityDataSerializers.ITEM_STACK);
    /** Item damage seen last tick, per slot, for those the fire is eating. */
    private static final Map<UUID, int[]> WEAR = new HashMap<>();

    private record Note(Vec3[] at, Vec3[] way, long born) {}

    private record Spot(Vec3 at, long blooms, long ends) {}

    private final ServerBossEvent bar = new ServerBossEvent(title(1), BossEvent.BossBarColor.GREEN,
            BossEvent.BossBarOverlay.PROGRESS);
    private final List<Mob> horde = new ArrayList<>();
    private final ArrayDeque<Boolean> queue = new ArrayDeque<>();
    private final List<Note> notes = new ArrayList<>();
    private final List<Spot> blossoms = new ArrayList<>(), orbs = new ArrayList<>();
    private final List<LivingEntity> struck = new ArrayList<>();
    private Attack attack = Attack.NONE, last = Attack.NONE;
    private int time, rest = 30, transition, fade, stagger, open, lonely, hits, chain;
    private float posture;
    private long lastHit, lastStrain, swung = -1, dronesDownUntil, weakUntil, fissureUntil, nextGuillotine;
    private boolean greeted;
    /** She calls her dead once in a fight, whichever life it is. */
    private boolean summoned;
    private Vec3 aim = new Vec3(0, 0, 1), mark = Vec3.ZERO, fissure = Vec3.ZERO, fissureWay = Vec3.ZERO;
    @Nullable
    private Vec3 home;
    @Nullable
    private Player quarry;
    /** A copy of what was taken, kept here as well as on its owner. Only the owner's copy is ever handed back. */
    /** Whose weapons she holds. Each owner keeps the record itself; this says only whom to pay back. */
    private final java.util.Set<java.util.UUID> owed = new java.util.HashSet<>();

    // ---- the Ghost Valley's altar ----

    /** The revival altar she belongs to, if she was set in her valley, and whether she still waits on it. */
    @Nullable
    private BlockPos court;
    private boolean waiting;

    public boolean waiting() {
        return waiting;
    }

    @Nullable
    public BlockPos altar() {
        return court;
    }

    @Override
    public void enthrone(BlockPos heart) {
        court = heart.immutable();
        home = Vec3.atBottomCenterOf(court.above(2));
        waiting = true;
        await();
    }

    private void await() {
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setPos(home.x, home.y, home.z);
        setYRot(0);
        setYBodyRot(0);
        setYHeadRot(0);
        setTarget(null);
    }

    /** An uninvited player on the altar ground. */
    public boolean challengedBy(Player player) {
        if (court == null || !player.isAlive() || player.isCreative() || player.isSpectator()) return false;
        double x = player.getX() - court.getX() - 0.5, y = player.getY() - court.getY(), z = player.getZ() - court.getZ() - 0.5;
        return x * x + z * z <= 18 * 18 && y > -1 && y < 7
                && !SectCourt.welcomed(player, court.asLong(), SectCourt.Kind.GHOST);
    }

    private void rise(Player player) {
        waiting = false;
        setTarget(player);
    }

    /** She does not leave her altar ground for long, and cannot be lost down the chasm. */
    private void keepToAltar() {
        double x = getX() - court.getX() - 0.5, z = getZ() - court.getZ() - 0.5;
        if (x * x + z * z > 30 * 30 || getY() < court.getY() - 3) {
            teleportTo(home.x, home.y, home.z);
            setDeltaMovement(Vec3.ZERO);
        }
    }

    public GhostDevil(EntityType<SectContent.SectFighter> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FORM, 1);
        builder.define(SEIZED, ItemStack.EMPTY);
    }

    private static Component title(int phase) {
        return Component.translatable("bossbar.immortalpath.ghost_" + phase);
    }

    public int phase() {
        return entityData.get(FORM);
    }

    public ItemStack stolen() {
        return entityData.get(SEIZED);
    }

    public boolean transforming() {
        return transition > 0;
    }

    public boolean faded() {
        return fade > 0;
    }

    public float posture() {
        return posture;
    }

    public boolean broken() {
        return stagger > 0;
    }

    public Attack attack() {
        return attack;
    }

    public boolean dronesUp() {
        return phase() == 2 && level().getGameTime() >= dronesDownUntil;
    }

    public List<Mob> horde() {
        return horde;
    }

    /** Once she burns, nothing else can set her alight. */
    @Override
    public boolean fireImmune() {
        return phase() > 1 || super.fireImmune();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 20));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data) {
        data = super.finalizeSpawn(level, difficulty, reason, data);
        arm();
        return data;
    }

    /** What she holds is the shape of her life; its own numbers add nothing to her blows. */
    private void arm() {
        ItemStack held = new ItemStack(phase() == 3 ? Arsenal.BONE_GREATSWORD.get() : Arsenal.SPIRIT_PIPA.get());
        if (phase() == 2) held.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
        held.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        setItemSlot(EquipmentSlot.MAINHAND, held);
        setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    // ---- being struck ----

    @SubscribeEvent
    public static void onSwing(AttackEntityEvent event) {
        if (event.getTarget() instanceof GhostDevil devil && !devil.level().isClientSide) {
            devil.swung = devil.level().getGameTime();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        // on her altar the first blow only opens the bout
        if (waiting) {
            if (source.getEntity() instanceof Player player && !player.isCreative()) {
                SectCourt.offend(this, player);
                rise(player);
            }
            return false;
        }
        if (transition > 0 || fade > 0) return false;
        // the circling notes swat half of what is shot at her
        if (dronesUp() && source.getDirectEntity() instanceof Projectile && random.nextBoolean()) {
            fx(Fx.DEFLECT, position(), aim, 1.6f, 8, 0);
            sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 2, 1.4f);
            return false;
        }
        boolean opening = open > 0;
        if (!super.hurt(source, stagger > 0 ? amount * 1.5f : amount * 0.75f)) return false;
        if (!(source.getEntity() instanceof Player player) || isDeadOrDying()) return true;
        boolean swing = source.getDirectEntity() == player && swung == level().getGameTime();
        boolean heavy = !swing && amount >= 10;
        // a heavy art knocks the notes out of the air
        if (heavy && phase() == 2) silenceDrones();
        if (stagger > 0) {
            recoverAtHalf();
            return true;
        }
        if (opening) strain(Math.max(8, amount * 1.5f));
        else if (heavy) strain(amount);
        if (dronesUp() && !opening && swing) wild();
        recoverAtHalf();
        return true;
    }

    /** Four blows in a row into her guard of notes and they answer with a chord. */
    void wild() {
        long now = level().getGameTime();
        hits = now - lastHit <= 30 ? hits + 1 : 1;
        lastHit = now;
        if (hits < 4) return;
        hits = 0;
        fx(Fx.CHORD, position(), aim, 5, 12, 0);
        sound(SoundEvents.NOTE_BLOCK_PLING.value(), 3, 0.7f);
        sound(SoundEvents.NOTE_BLOCK_PLING.value(), 3, 1.05f);
        for (LivingEntity foe : marks(8)) {
            Vec3 away = foe.position().subtract(position()).multiply(1, 0, 1);
            if (away.length() > 5) continue;
            blow(foe, 0.5f, false);
            shove(foe, away, 1.2, 0.35);
        }
    }

    private void silenceDrones() {
        dronesDownUntil = level().getGameTime() + 200;
        fx(Fx.DEFLECT, position(), aim, 2.4f, 14, 1);
        sound(SoundEvents.GLASS_BREAK, 2, 1.5f);
    }

    /** Fills her posture; full, she staggers, and loses what she stole. */
    public void strain(float amount) {
        if (stagger > 0 || transition > 0 || fade > 0 || phase() == 1) return;
        lastStrain = level().getGameTime();
        posture = Math.min(MAX_POSTURE, posture + amount);
        if (posture >= MAX_POSTURE) {
            posture = 0;
            cancel();
            stagger = STAGGER;
            pose("ghost_kneel", false, STAGGER);
            fx(Fx.BREAK, position(), aim, 3, 16, 0);
            sound(SoundEvents.SHIELD_BREAK, 3, 0.6f);
            release();
        }
        broadcastState(true);
    }

    void parried() {
        if (attack == Attack.DRONE_DASH) silenceDrones();
        strain(34);
    }

    private void recoverAtHalf() {
        if (phase() == 3 && getHealth() <= getMaxHealth() / 2) release();
    }

    /** Her grip breaks and every weapon she holds flies home. */
    private void release() {
        if (owed.isEmpty()) return;
        fx(Fx.CLASH, position(), aim, 3, 16, 0);
        sound(SoundEvents.ANVIL_LAND, 3, 1.6f);
        sound(SoundEvents.TRIDENT_RETURN, 3, 1);
        say("returned");
        giveBackToOwner();
    }

    private void giveBackToOwner() {
        entityData.set(SEIZED, ItemStack.EMPTY);
        if (owed.isEmpty() || !(level() instanceof ServerLevel server)) return;
        for (java.util.UUID id : owed) {
            Player owner = server.getServer().getPlayerList().getPlayer(id);
            // a player not on the list, as in a test world, is still found in the level
            if (owner == null) owner = server.getPlayerByUUID(id);
            if (owner == null) continue;
            CompoundTag record = Cultivation.of(owner).seized;
            // another of her kind may hold their weapon by now
            if (record.hasUUID("devil") && record.getUUID("devil").equals(getUUID())) giveBack(owner);
        }
        owed.clear();
    }

    @Override
    public void die(DamageSource source) {
        boolean forced = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!level().isClientSide && !forced && phase() == 1) {
            beginTransition();
            return;
        }
        if (!level().isClientSide && !forced && phase() == 2) {
            beginFade();
            return;
        }
        if (!level().isClientSide) {
            say("defeat_final");
            cancel();
            dismissHorde();
            release();
            giveBackToOwner();
            bar.removeAllPlayers();
            broadcastState(false);
        }
        super.die(source);
    }

    // ---- the tick ----

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (home == null) home = position();
        if (waiting) {
            await();
            if (tickCount % 5 == 0) {
                for (Player player : level().players()) {
                    if (challengedBy(player)) {
                        rise(player);
                        break;
                    }
                }
            }
            return;
        }
        if (court != null && fade == 0 && transition == 0) keepToAltar();
        updateBar();
        if (tickCount % 5 == 0) broadcastState(true);
        tickHorde();
        tickNotes();
        tickGround();
        if (open > 0) open--;
        if (posture > 0 && level().getGameTime() - lastStrain > 100) posture = Math.max(0, posture - 0.3f);
        if (transition > 0) {
            transitionStep();
            return;
        }
        if (fade > 0) {
            fadeStep();
            return;
        }
        if (quarry != null && !quarry.isAlive()) {
            quarry = null;
            if (foes(48).isEmpty()) {
                reset();
                return;
            }
        }
        LivingEntity target = getTarget();
        if (target instanceof Player player && player.isAlive()) quarry = player;
        if (target == null || !target.isAlive()) {
            if (attack != Attack.NONE) cancel();
            if ((greeted || phase() > 1) && ++lonely > 200) reset();
            return;
        }
        lonely = 0;
        if (!greeted) {
            greeted = true;
            say("aggro");
        }
        if (stagger > 0) {
            stagger--;
            getNavigation().stop();
            return;
        }
        if (attack != Attack.NONE) {
            getNavigation().stop();
            perform(target);
            return;
        }
        move(target);
        if (rest > 0) {
            rest--;
            return;
        }
        if (distanceTo(target) < 40) begin(choose(target), target);
    }

    /** The fairy keeps her distance; the other two close it. */
    private void move(LivingEntity target) {
        getLookControl().setLookAt(target);
        double distance = distanceTo(target);
        if (phase() == 1) {
            if (distance < 7) {
                Vec3 away = position().add(position().subtract(target.position()).multiply(1, 0, 1).normalize().scale(5));
                getNavigation().moveTo(away.x, away.y, away.z, 1.2);
            } else if (distance > 14) {
                getNavigation().moveTo(target, 1.1);
            } else {
                getNavigation().stop();
            }
        } else if (distance > 3.5) {
            getNavigation().moveTo(target, phase() == 3 ? 1.5 : 1.35);
        } else {
            getNavigation().stop();
        }
    }

    Attack choose(LivingEntity target) {
        long now = level().getGameTime();
        double distance = distanceTo(target);
        List<Attack> options = new ArrayList<>();
        if (phase() == 1) {
            if (!summoned) return Attack.SUMMON;
            options.add(Attack.MELODY);
            options.add(Attack.SNARE);
        } else if (phase() == 2) {
            options.add(Attack.GALE);
            if (distance < 14) options.add(Attack.LOTUS);
            options.add(Attack.BARRAGE);
            if (dronesUp()) options.add(Attack.DRONE_DASH);
        } else {
            if (!summoned) return Attack.HORDE;
            if (now >= nextGuillotine) return Attack.GUILLOTINE;
            options.add(Attack.GRASP);
            options.add(Attack.GALE);
            if (!stolen().isEmpty()) options.add(Attack.MIRROR);
        }
        if (options.size() > 1) options.remove(last);
        return options.get(random.nextInt(options.size()));
    }

    /** Starts an attack with its warning. */
    public void begin(Attack next, LivingEntity target) {
        attack = next;
        last = next;
        time = 0;
        struck.clear();
        getNavigation().stop();
        face(target);
        Intent.warn(this, target, next);
        switch (next) {
            case MELODY -> {
                pose("ghost_pluck", false, 12);
                fx(Fx.THREADS, position(), target.position().subtract(position()), 1, 12, 0);
                fan(Fx.LANE_WARN, 16, 12);
                sound(SoundEvents.NOTE_BLOCK_GUITAR.value(), 3, 0.6f);
            }
            case SUMMON -> summon(1);
            case HORDE -> summon(2);
            case SNARE -> {
                pose("ghost_pluck", false, 24);
                sound(SoundEvents.NOTE_BLOCK_HARP.value(), 3, 0.8f);
            }
            case GALE -> {
                chain = 0;
                pose("ghost_lean", false, 7);
                fx(Fx.CRACKLE, position(), aim, 1, 7, phase());
                sound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1, 1.8f);
            }
            case LOTUS -> {
                pose("ghost_raise", false, 15);
                fx(Fx.LOTUS_WARN, position(), aim, 16, 30, 0);
                sound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 3, 1.6f);
            }
            case BARRAGE -> {
                pose("ghost_raise", false, 12);
                fx(Fx.CHORD, position(), aim, 2, 12, 0);
                sound(SoundEvents.NOTE_BLOCK_BELL.value(), 3, 0.8f);
            }
            case DRONE_DASH -> {
                pose("ghost_pluck", false, 12);
                mark = position().add(0, 1.6, 0);
                fx(Fx.DRONE_WARN, mark, aim, 1, 12, 0);
                sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 3, 1.8f);
            }
            case MIRROR -> {
                pose("ghost_raise", false, 14);
                fx(Fx.CONE_WARN, position(), aim, 4.5f, 14, 0);
                sound(SoundEvents.TRIDENT_RETURN, 2, 0.7f);
            }
            case GRASP -> {
                pose("ghost_grasp", false, 16);
                fan(Fx.LANE_WARN_RED, 14, 16);
                mark = target.position();
                fx(Fx.DANGER, mark, aim, 2, 26, 0);
                sound(SoundEvents.SOUL_ESCAPE.value(), 3, 0.6f);
            }
            case GUILLOTINE -> {
                nextGuillotine = level().getGameTime() + 500;
                setNoGravity(true);
                pose("ghost_guillotine", false, 24);
                sound(SoundEvents.WARDEN_SONIC_CHARGE, 3, 1.2f);
            }
            default -> {}
        }
    }

    private void fan(Fx kind, double length, int ticks) {
        for (int i = -1; i <= 1; i++) fx(kind, position(), AzureTiger.turned(aim, i * 25), (float) length, ticks, 0);
    }

    private void perform(LivingEntity target) {
        time++;
        switch (attack) {
            case MELODY -> melody();
            case SUMMON, HORDE -> {
                setDeltaMovement(0, time < 20 ? 0.06 : -0.06, 0);
                hurtMarked = true;
                if (time % 4 == 0) sound(SoundEvents.NOTE_BLOCK_HARP.value(), 3, 0.7f + (time % 24) * 0.05f);
                if (time >= 40) end(20, 20);
            }
            case SNARE -> {
                if (time % 8 == 1 && time < 24) {
                    Vec3 at = target.position().add(target.getDeltaMovement().multiply(8, 0, 8));
                    if (blossoms.size() >= 6) blossoms.remove(0);
                    long now = level().getGameTime();
                    blossoms.add(new Spot(at, now + 16, now + 96));
                    fx(Fx.BLOSSOM, at, aim, 1.5f, 96, 0);
                }
                if (time >= 28) end(14, 10);
            }
            case GALE -> gale(target);
            case LOTUS -> lotus();
            case BARRAGE -> barrage(target);
            case DRONE_DASH -> droneDash(target);
            case MIRROR -> mirror();
            case GRASP -> grasp();
            case GUILLOTINE -> guillotine(target);
            default -> {}
        }
    }

    /** Three crescents of sound; each drinks from whoever it cuts. */
    private void melody() {
        if (time == 12) {
            pose("ghost_strum", true, 12);
            for (int i = -1; i <= 1; i++) fx(Fx.SOUNDWAVE, position(), AzureTiger.turned(aim, i * 25), 16, 16, 0);
            sound(SoundEvents.NOTE_BLOCK_GUITAR.value(), 4, 1.2f);
            sound(SoundEvents.SOUL_ESCAPE.value(), 2, 1.4f);
        }
        if (time == 14) say("drain");
        if (time > 12 && time <= 28) {
            double front = time - 12;
            for (LivingEntity foe : marks(20)) {
                Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
                for (int i = -1; i <= 1 && !struck.contains(foe); i++) {
                    Vec3 way = AzureTiger.turned(aim, i * 25);
                    double along = flat.dot(way), across = flat.subtract(way.scale(along)).length();
                    if (Math.abs(along - front) <= 0.8 && across <= 1.1 && Math.abs(foe.getY() - getY()) < 3) {
                        struck.add(foe);
                        float before = foe.getHealth();
                        if (blow(foe, 0.8f, true)) {
                            foe.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), this);
                            drink(foe, before - foe.getHealth(), 2);
                        }
                    }
                }
            }
        }
        if (time >= 34) end(12, 16);
    }

    private void drink(LivingEntity from, float taken, float times) {
        if (taken <= 0) return;
        if (level().getGameTime() < weakUntil) times /= 4;
        heal(taken * times);
        fx(Fx.ORB, from.position().add(0, 1, 0), position().subtract(from.position()), 1, 16, phase());
        sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.5f, 0.5f);
    }

    /** Ten rise, not all at once. */
    private void summon(int elites) {
        summoned = true;
        dismissHorde();
        say("summon");
        pose("ghost_arpeggio", false, 40);
        fx(Fx.BAGUA, position(), aim, 10, 80, phase() == 3 ? 1 : 0);
        sound(SoundEvents.BELL_RESONATE, 3, 0.6f);
        for (int i = 0; i < WAVE; i++) queue.add(i < elites || random.nextFloat() < 0.08f);
    }

    private void tickHorde() {
        if (!(level() instanceof ServerLevel server)) return;
        LivingEntity target = getTarget();
        horde.removeIf(mob -> mob.isRemoved() || !mob.isAlive());
        if (!queue.isEmpty() && target != null && tickCount % 4 == 0) {
            boolean elite = queue.poll();
            double angle = (WAVE - queue.size()) * Math.PI * 2 / WAVE;
            // in her valley they rise along the ribs, on sure ground
            BlockPos near = court != null ? SectCourt.summonPoint(court, WAVE - queue.size() - 1)
                    : BlockPos.containing(position().add(Math.cos(angle) * 8, 0, Math.sin(angle) * 8));
            call(server, target, elite, near);
        }
        // a summon that has lost its way is turned back to the challenger
        if (target != null && tickCount % 20 == 0) {
            for (Mob mob : horde) {
                LivingEntity prey = mob.getTarget();
                if (prey == null || !prey.isAlive() || prey == this || GhostHorde.summoned(prey)) GhostHorde.hunt(mob, target);
                if (mob.distanceToSqr(this) > 48 * 48 || court != null && mob.getY() < court.getY() - 4) {
                    mob.teleportTo(getX(), getY(), getZ());
                }
            }
        }
    }

    void call(ServerLevel server, LivingEntity target, boolean elite, BlockPos near) {
        if (horde.size() >= WAVE) return;
        Mob mob = GhostHorde.call(server, this, target, elite, near);
        if (mob == null) return;
        horde.add(mob);
        fx(Fx.PILLAR, mob.position(), aim, mob.getBbWidth() + 0.4f, 20, phase() == 3 ? 1 : 0);
        sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 2, 0.7f + horde.size() * 0.05f);
    }

    /** One of hers has fallen: a wisp of it comes home. */
    void soulReturns(Mob fallen) {
        horde.remove(fallen);
        if (distanceToSqr(fallen) > 32 * 32 || !isAlive() || fade > 0 || transition > 0) return;
        heal(getMaxHealth() * 0.01f);
        fx(Fx.ORB, fallen.position().add(0, 1, 0), position().subtract(fallen.position()), 0.6f, 18, phase());
        if (phase() == 3) {
            // and leaves behind an anchor that, taken, weakens her drinking
            if (orbs.size() >= 6) orbs.remove(0);
            long now = level().getGameTime();
            orbs.add(new Spot(fallen.position(), now + 10, now + 160));
            fx(Fx.ANCHOR, fallen.position(), aim, 1, 160, 0);
        }
    }

    public void dismissHorde() {
        queue.clear();
        for (Mob mob : horde) if (mob.isAlive()) GhostHorde.dismiss(mob);
        horde.clear();
    }

    /** Three zig-zag cuts across the floor. */
    private void gale(LivingEntity target) {
        int beat = (time - 7) % 9;
        if (time >= 7 && chain < 3 && beat == 0) {
            Vec3 to = target.position().subtract(position()).multiply(1, 0, 1);
            double side = chain % 2 == 0 ? 35 : -35;
            Vec3 way = chain == 2 ? to.normalize() : AzureTiger.turned(to.normalize(), side);
            double length = Math.min(14, to.length() + 3);
            Vec3 from = position();
            aim = way;
            mark = from.add(way.scale(length));
            fx(Fx.GALE, from, way, (float) length, 26, phase());
            pose("ghost_slash", true, 7);
            sound(SoundEvents.PLAYER_ATTACK_SWEEP, 3, 0.6f);
            sound(SoundEvents.BLAZE_SHOOT, 2, 1.2f);
            line(from, way, 0, length, 2, 0.8f, true);
            chain++;
        }
        if (time >= 7 && time < 34 && beat < 4) {
            double speed = Math.min(2.2, position().distanceTo(mark) * 0.5);
            setDeltaMovement(aim.x * speed, getDeltaMovement().y, aim.z * speed);
            hurtMarked = true;
        }
        if (time >= 36) end(8, 20);
    }

    /** She springs back, raises the blade, and a ring of fire runs out to sixteen blocks. */
    private void lotus() {
        if (time < 6) {
            setDeltaMovement(-aim.x * 0.6, time < 3 ? 0.35 : 0, -aim.z * 0.6);
            hurtMarked = true;
        }
        if (time == 15) {
            pose("ghost_slash", true, 14);
            fx(Fx.LOTUS_RING, position(), aim, 16, 24, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 4, 0.7f);
            sound(SoundEvents.FIRECHARGE_USE, 3, 0.7f);
        }
        if (time > 15 && time <= 35) {
            double radius = (time - 15) * 0.8;
            for (LivingEntity foe : marks(20)) {
                double distance = foe.position().subtract(position()).multiply(1, 0, 1).length();
                if (!struck.contains(foe) && Math.abs(distance - radius) < 0.6 && foe.getY() - getY() < 1) {
                    struck.add(foe);
                    if (blow(foe, 1.4f, false)) scorch(foe, 100);
                }
            }
        }
        if (time >= 40) end(10, 26);
    }

    /** The six notes loose their fire while she closes for two thrusts. */
    private void barrage(LivingEntity target) {
        if (time >= 12 && time < 36 && (time - 12) % 4 == 0 && dronesUp()) {
            int i = (time - 12) / 4;
            double angle = i * Math.PI / 3 + tickCount * 0.1;
            Vec3 from = position().add(Math.cos(angle) * 2, 1.8, Math.sin(angle) * 2);
            Vec3 way = target.position().add(0, 1, 0).subtract(from).normalize().scale(0.55)
                    .add(Math.cos(angle) * 0.35, 0.15, Math.sin(angle) * 0.35);
            if (notes.size() >= 12) notes.remove(0);
            notes.add(new Note(new Vec3[]{from}, new Vec3[]{way}, level().getGameTime()));
            sound(SoundEvents.NOTE_BLOCK_BELL.value(), 2, 0.8f + i * 0.12f);
        }
        if (time >= 24 && time < 34 && distanceTo(target) > 2.5) {
            face(target);
            setDeltaMovement(aim.x * 0.7, getDeltaMovement().y, aim.z * 0.7);
            hurtMarked = true;
        }
        if (time == 34 || time == 42) {
            face(target);
            pose("ghost_thrust", true, 6);
            fx(Fx.THRUST, position(), aim, 4.5f, 7, 0);
            sound(SoundEvents.PLAYER_ATTACK_STRONG, 3, 0.8f);
            cone(position(), aim, 4.5, 0.8, 0.9f, true);
        }
        if (time >= 50) end(10, 22);
    }

    private void droneDash(LivingEntity target) {
        if (time >= 12 && time <= 24) {
            Vec3 want = target.position().add(0, 1, 0).subtract(mark);
            mark = mark.add(want.normalize().scale(Math.min(1.1, want.length())));
            fx(Fx.DRONE, mark, want.normalize(), 1, 2, 0);
            if (struck.isEmpty() && mark.distanceTo(target.position().add(0, 1, 0)) < 1) {
                struck.add(target);
                blow(target, 0.7f, true);
            }
        }
        if (time >= 30) end(8, 14);
    }

    private void tickNotes() {
        LivingEntity target = getTarget();
        long now = level().getGameTime();
        for (Iterator<Note> it = notes.iterator(); it.hasNext(); ) {
            Note note = it.next();
            if (now - note.born > 60 || target == null) {
                it.remove();
                continue;
            }
            Vec3 aimAt = target.position().add(0, 1, 0);
            Vec3 pull = aimAt.subtract(note.at[0]).normalize().scale(0.08);
            note.way[0] = note.way[0].add(pull).normalize().scale(0.6);
            note.at[0] = note.at[0].add(note.way[0]);
            fx(Fx.NOTE, note.at[0], note.way[0], 1, 2, 0);
            if (note.at[0].distanceTo(aimAt) < 0.9) {
                if (blow(target, 0.4f, true)) scorch(target, 60);
                it.remove();
            }
        }
    }

    /** The stolen weapon's likeness, swung out and brought back. */
    private void mirror() {
        if (time == 14) {
            pose("ghost_slash", true, 12);
            fx(Fx.MIRROR, position(), aim, 12, 28, 0);
            sound(SoundEvents.TRIDENT_THROW.value(), 3, 0.7f);
            cone(position(), aim, 4.5, 0.3, 1f, true);
        }
        if (time == 28) struck.clear();
        if (time > 14 && time <= 42) {
            double out = Math.sin((time - 14) / 28.0 * Math.PI) * 12;
            Vec3 at = position().add(aim.scale(out));
            for (LivingEntity foe : marks(16)) {
                if (!struck.contains(foe) && foe.position().distanceTo(at) < 1.6) {
                    struck.add(foe);
                    blow(foe, 0.9f, true);
                }
            }
        }
        if (time >= 46) end(10, 20);
    }

    /** Three ribbons lunge and hands rise from the floor; whoever is caught is held and drunk from. */
    private void grasp() {
        if (time == 16) {
            pose("ghost_strum", true, 12);
            for (int i = -1; i <= 1; i++) {
                Vec3 way = AzureTiger.turned(aim, i * 25);
                fx(Fx.RIBBON, position(), way, 14, 14, 0);
                for (LivingEntity foe : marks(18)) {
                    Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
                    double along = flat.dot(way), across = flat.subtract(way.scale(along)).length();
                    if (along > 0 && along <= 14 && across <= 1) seize(foe);
                }
            }
            sound(SoundEvents.PHANTOM_BITE, 3, 0.6f);
        }
        if (time == 26) {
            fx(Fx.HANDS, mark, aim, 2, 24, 0);
            sound(SoundEvents.SKELETON_HURT, 3, 0.5f);
            for (LivingEntity foe : marks(24)) {
                if (foe.position().subtract(mark).multiply(1, 0, 1).length() <= 2) seize(foe);
            }
        }
        if (time >= 36) end(10, 22);
    }

    private void seize(LivingEntity foe) {
        if (struck.contains(foe)) return;
        float before = foe.getHealth();
        if (!blow(foe, 0.7f, false)) return;
        struck.add(foe);
        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 6), this);
        drink(foe, before - foe.getHealth(), 2);
    }

    /** Up into the mist, and down in one cut that leaves the ground bleeding smoke. */
    private void guillotine(LivingEntity target) {
        if (time <= 12) {
            setDeltaMovement(0, 0.5, 0);
            hurtMarked = true;
        } else if (time < 24) {
            setDeltaMovement(Vec3.ZERO);
        }
        if (time < 16) face(target);
        if (time == 2) fx(Fx.SWELL, position().add(0, 6, 0), aim, 1, 22, 0);
        if (time == 16) fx(Fx.FISSURE_WARN, new Vec3(getX(), target.getY(), getZ()), aim, 20, 9, 0);
        if (time == 24) {
            setNoGravity(false);
            setDeltaMovement(0, -1.5, 0);
            hurtMarked = true;
            pose("ghost_guillotine", true, 16);
            fissure = new Vec3(getX(), target.getY(), getZ());
            fissureWay = aim;
            fissureUntil = level().getGameTime() + 100;
            fx(Fx.CLEAVE, fissure, aim, 20, 16, 0);
            fx(Fx.FISSURE, fissure, aim, 20, 100, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 4, 0.5f);
            sound(SoundEvents.WARDEN_SONIC_BOOM, 2, 1.4f);
            line(fissure, fissureWay, -1, 20, 1.8, 2f, false);
        }
        if (time > 24) open = 2;
        if (time >= 60) end(14, 0);
    }

    private void end(int breath, int opening) {
        attack = Attack.NONE;
        open = Math.max(open, opening);
        setNoGravity(false);
        rest = opening + (phase() == 3 ? 2 : breath);
    }

    /** Blossoms underfoot, the fissure, and the anchors lying about. */
    private void tickGround() {
        long now = level().getGameTime();
        blossoms.removeIf(s -> now > s.ends);
        orbs.removeIf(s -> now > s.ends);
        if (tickCount % 10 == 0) {
            for (Spot spot : blossoms) {
                if (now < spot.blooms) continue;
                for (LivingEntity foe : marks(24)) {
                    if (foe.position().distanceTo(spot.at) > 1.5) continue;
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2), this);
                    if (foe instanceof Player player) {
                        Cultivation c = Cultivation.of(player);
                        c.energy = Math.max(0, c.energy - 6);
                        Network.sync(player);
                    }
                }
            }
            if (now < fissureUntil) line(fissure, fissureWay, -1, 20, 1.2, 0.3f, false);
        }
        for (Iterator<Spot> it = orbs.iterator(); it.hasNext(); ) {
            Spot orb = it.next();
            for (Player player : foes(32)) {
                if (now >= orb.blooms && player.position().distanceTo(orb.at) < 1.5) {
                    weakUntil = now + 200;
                    fx(Fx.ANCHOR_TAKEN, orb.at, aim, 1, 12, 0);
                    sound(SoundEvents.AMETHYST_BLOCK_CHIME, 2, 0.7f);
                    it.remove();
                    break;
                }
            }
        }
    }

    // ---- fire that eats at what is worn ----

    private void scorch(LivingEntity foe, int ticks) {
        foe.addEffect(new MobEffectInstance(Arsenal.SCORCHED, ticks, 0), this);
    }

    /** While scorched, everything held and worn wears half as fast again. */
    @SubscribeEvent
    public static void onWear(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        if (player.tickCount % 40 == 0 && !Cultivation.of(player).seized.isEmpty()) strayed(player);
        if (!player.hasEffect(Arsenal.SCORCHED)) {
            WEAR.remove(player.getUUID());
            return;
        }
        wear(player);
    }

    /** Looks at what is worn now against what was worn a tick ago, and adds half again to any new wear. */
    static void wear(Player player) {
        EquipmentSlot[] slots = EquipmentSlot.values();
        int[] seen = WEAR.get(player.getUUID());
        boolean first = seen == null;
        if (first) {
            seen = new int[slots.length * 2];
            WEAR.put(player.getUUID(), seen);
        }
        for (EquipmentSlot slot : slots) {
            int i = slot.ordinal();
            ItemStack stack = player.getItemBySlot(slot);
            int which = System.identityHashCode(stack), damage = stack.getDamageValue();
            if (!first && stack.isDamageableItem() && seen[slots.length + i] == which && damage > seen[i]) {
                int worn = damage - seen[i], extra = worn / 2 + (worn % 2 == 1 && player.getRandom().nextBoolean() ? 1 : 0);
                // never breaks a thing outright; the next ordinary use does that
                damage = Math.max(damage, Math.min(stack.getMaxDamage() - 1, damage + extra));
                stack.setDamageValue(damage);
            }
            seen[i] = damage;
            seen[slots.length + i] = which;
        }
    }

    // ---- the second life ----

    public void beginTransition() {
        cancel();
        dismissHorde();
        blossoms.clear();
        entityData.set(FORM, 2);
        transition = TRANSITION;
        stagger = open = hits = 0;
        posture = 0;
        setHealth(1);
        bar.setName(title(2));
        bar.setColor(BossEvent.BossBarColor.RED);
        say("transform");
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        pose("ghost_snap", false, TRANSITION);
        fx(Fx.STRINGS, position(), aim, 3, 12, 0);
        fx(Fx.FLASH, position(), aim, 0, 3, 0);
        for (int i = 0; i < 4; i++) sound(SoundEvents.TRIPWIRE_CLICK_OFF, 4, 0.5f + i * 0.2f);
        sound(SoundEvents.NOTE_BLOCK_GUITAR.value(), 4, 0.5f);
        broadcastState(true);
    }

    private void transitionStep() {
        int t = TRANSITION - transition;
        transition--;
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (t == 6) fx(Fx.EMBERS, position(), aim, 3, 36, 0);
        if (t == 36) {
            arm();
            sound(SoundEvents.FIRECHARGE_USE, 3, 0.6f);
            fx(Fx.ARENA_FIRE, position(), aim, 16, 600, 0);
            for (LivingEntity foe : marks(32)) scorch(foe, 600);
        }
        setHealth(Math.max(1, getMaxHealth() * t / (TRANSITION - 1f)));
        if (transition == 0) {
            setHealth(getMaxHealth());
            rest = 12;
            broadcastState(true);
        }
    }

    // ---- the fake death, and the third life ----

    private void beginFade() {
        cancel();
        dismissHorde();
        blossoms.clear();
        fade = FADE;
        stagger = open = 0;
        posture = 0;
        setHealth(1);
        say("fake_death");
        fx(Fx.CLEAR_GROUND, position(), aim, 0, 1, 0);
        fx(Fx.ASH, position(), aim, 2, 40, 0);
        sound(SoundEvents.SOUL_SAND_BREAK, 4, 0.5f);
        sound(SoundEvents.WARDEN_HEARTBEAT, 4, 0.5f);
        setInvisible(true);
        setCustomNameVisible(false);
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        bar.removeAllPlayers();
    }

    private void fadeStep() {
        int t = FADE - fade;
        fade--;
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        LivingEntity victim = quarry != null && quarry.isAlive() ? quarry : getTarget();
        if (t == 36) {
            // in the valley the mist stands up out of the altar, taller than the ribs
            fx(Fx.ALTAR, home == null ? position() : home, aim, court != null ? 6 : 2, court != null ? 56 : 30, 0);
            sound(SoundEvents.WITHER_SPAWN, 1, 1.6f);
        }
        if (t == ARRIVE) {
            entityData.set(FORM, 3);
            setInvisible(false);
            arm();
            if (victim != null) {
                behind(victim);
                pose("ghost_stab", false, STRIKE - ARRIVE);
                fx(Fx.AMBUSH, position(), aim, 1, STRIKE - ARRIVE, victim.getId());
            }
        }
        if (t > ARRIVE && t < STRIKE && victim != null) behind(victim);
        if (t == STRIKE && victim instanceof Player player) backstab(player);
        if (fade == 0) {
            setHealth(getMaxHealth());
            setCustomNameVisible(true);
            bar.setName(title(3));
            bar.setColor(BossEvent.BossBarColor.WHITE);
            rest = 14;
            nextGuillotine = level().getGameTime() + 260;
            broadcastState(true);
        }
    }

    private void behind(LivingEntity victim) {
        Vec3 look = Vec3.directionFromRotation(0, victim.getYRot());
        Vec3 spot = victim.position().subtract(look.scale(1.3));
        if (!level().noCollision(this, getDimensions(getPose()).makeBoundingBox(spot))) spot = victim.position();
        teleportTo(spot.x, spot.y, spot.z);
        face(victim);
    }

    /** The blade through: a quarter of all the life there is, but never the last of it, and the weapon goes with it. */
    public void backstab(Player victim) {
        if (victim.isCreative() || victim.isSpectator() || !(level() instanceof ServerLevel server)) return;
        pose("ghost_stab", true, 12);
        fx(Fx.STAB, victim.position(), aim, 1, 10, 0);
        fx(Fx.FLASH, victim.position(), aim, 1, 4, 0);
        say("ambush");
        sound(SoundEvents.PLAYER_ATTACK_CRIT, 4, 0.5f);
        sound(SoundEvents.ANVIL_LAND, 1, 0.5f);
        float harm = Math.min(victim.getMaxHealth() * 0.25f, victim.getHealth() - 1);
        if (harm > 0) {
            victim.setHealth(victim.getHealth() - harm);
            server.broadcastDamageEvent(victim, new DamageSource(
                    server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BACKSTAB), this));
        }
        take(victim);
    }

    /** Takes what is in the hand. The owner keeps the record that matters; hers is a mirror of it. */
    public void take(Player victim) {
        ItemStack held = victim.getMainHandItem();
        Cultivation c = Cultivation.of(victim);
        if (held.isEmpty() || !c.seized.isEmpty()) return;
        CompoundTag record = new CompoundTag();
        record.put("item", held.save(level().registryAccess()));
        record.putUUID("owner", victim.getUUID());
        record.putUUID("devil", getUUID());
        c.seized = record;
        owed.add(victim.getUUID());
        entityData.set(SEIZED, held.copy());
        victim.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        victim.displayClientMessage(Component.translatable("msg.immortalpath.weapon_seized"), false);
    }

    /** Hands a seized weapon back, if one is owed. Safe to call at any time: it can only happen once. */
    public static void giveBack(Player player) {
        Cultivation c = Cultivation.of(player);
        if (c.seized.isEmpty()) return;
        ItemStack stack = ItemStack.parseOptional(player.level().registryAccess(), c.seized.getCompound("item"));
        // a mod that has been removed since leaves the record in place, for if it returns
        if (stack.isEmpty()) return;
        c.seized = new CompoundTag();
        if (player.getMainHandItem().isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        else if (!player.getInventory().add(stack)) player.drop(stack, false);
        player.displayClientMessage(Component.translatable("msg.immortalpath.weapon_returned"), false);
    }

    /** She is gone, or out of reach: whatever she held comes home. */
    private static void strayed(Player player) {
        CompoundTag record = Cultivation.of(player).seized;
        if (!(player.level() instanceof ServerLevel level) || !record.hasUUID("devil")
                || !(level.getEntity(record.getUUID("devil")) instanceof GhostDevil devil) || !devil.isAlive()
                || devil.distanceToSqr(player) > 64 * 64) {
            giveBack(player);
        }
    }

    /** Before the dead drop anything, so that it falls, or is buried, with the rest. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVictimDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) giveBack(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        giveBack(event.getEntity());
        WEAR.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        giveBack(event.getEntity());
    }

    // ---- what the blows touch ----

    private List<Player> foes(double reach) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
    }

    private List<LivingEntity> marks(double reach) {
        List<LivingEntity> marks = new ArrayList<>(foes(reach));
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

    private void cone(Vec3 from, Vec3 way, double reach, double cos, float power, boolean parry) {
        for (LivingEntity foe : marks(20)) {
            Vec3 flat = foe.position().subtract(from).multiply(1, 0, 1);
            if (flat.length() <= reach && Math.abs(foe.getY() - from.y) < 3
                    && (flat.lengthSqr() < 1 || flat.normalize().dot(way) >= cos)) {
                blow(foe, power, parry);
            }
        }
    }

    private void line(Vec3 from, Vec3 way, double start, double length, double half, float power, boolean fire) {
        for (LivingEntity foe : marks(32)) {
            Vec3 flat = foe.position().subtract(from).multiply(1, 0, 1);
            double along = flat.dot(way), across = flat.subtract(way.scale(along)).length();
            if (along > start && along <= length && across <= half && Math.abs(foe.getY() - from.y) < 3
                    && blow(foe, power, fire) && fire) {
                scorch(foe, 80);
            }
        }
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

    private void cancel() {
        attack = Attack.NONE;
        struck.clear();
        notes.clear();
        chain = 0;
        fissureUntil = 0;
        setNoGravity(false);
        Choreo.send(this, Choreo.END, 1);
    }

    private void reset() {
        cancel();
        dismissHorde();
        giveBackToOwner();
        blossoms.clear();
        orbs.clear();
        entityData.set(FORM, 1);
        transition = fade = stagger = open = lonely = hits = 0;
        posture = 0;
        greeted = false;
        quarry = null;
        summoned = false;
        setInvisible(false);
        setCustomNameVisible(true);
        arm();
        setHealth(getMaxHealth());
        setTarget(null);
        bar.setName(title(1));
        bar.setColor(BossEvent.BossBarColor.GREEN);
        bar.removeAllPlayers();
        fx(Fx.CLEAR, position(), aim, 0, 1, 0);
        broadcastState(false);
        if (court != null) {
            waiting = true;
            await();
        }
    }

    // ---- telling the players ----

    private void say(String line) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 48 * 48 && player.connection.hasChannel(Effect.TYPE)) {
                player.displayClientMessage(Component.translatable("ghost.immortalpath." + line), false);
            }
        }
    }

    private void updateBar() {
        if (tickCount % 5 != 0 && transition == 0) return;
        if (!(level() instanceof ServerLevel server)) return;
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        boolean fighting = fade == 0 && (greeted || phase() > 1 || getHealth() < getMaxHealth());
        for (ServerPlayer player : server.players()) {
            if (fighting && isAlive() && player.distanceToSqr(this) < 48 * 48) bar.addPlayer(player);
            else bar.removePlayer(player);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), volume, pitch);
    }

    private void send(CustomPacketPayload payload, CustomPacketPayload.Type<?> type) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 64 * 64 && player.connection.hasChannel(type)) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    private void fx(Fx kind, Vec3 at, Vec3 way, float size, int ticks, int extra) {
        send(new Effect(getId(), kind.ordinal(), at, way, size, ticks, extra), Effect.TYPE);
    }

    private void broadcastState(boolean fighting) {
        int[] called = horde.stream().mapToInt(Mob::getId).toArray();
        send(new State(getId(), phase(), posture / MAX_POSTURE, stagger > 0, dronesUp(),
                fighting && (greeted || phase() > 1) && isAlive(), position(), called), State.TYPE);
    }

    private void pose(String move, boolean strike, int ticks) {
        Choreo.send(this, new Choreo.Cue(getId(), strike ? Choreo.POSE : Choreo.GATHER, move, 0, ticks, (byte) 0, 0, 0, 0,
                false, position(), aim, List.of()));
    }

    // ---- what is left behind ----

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        // neither is certain; her own rewards take the place of an elder's writing
        if (random.nextFloat() < 0.005f) drop(level, new ItemStack(Arsenal.SPIRIT_PIPA.get()));
        if (random.nextFloat() < 0.25f) drop(level, new ItemStack(Progression.WHITE_BONE_SEAL.get()));
    }

    private void drop(ServerLevel level, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, getX(), getY() + 0.5, getZ(), stack);
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ghost_phase", phase());
        tag.putBoolean("ghost_faded", fade > 0);
        tag.putBoolean("ghost_summoned", summoned);
        if (court != null) tag.putLong("revival_altar_anchor", court.asLong());
        tag.putBoolean("court_waiting", waiting);
        if (home != null) {
            tag.putDouble("home_x", home.x);
            tag.putDouble("home_y", home.y);
            tag.putDouble("home_z", home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int form = Mth.clamp(tag.getInt("ghost_phase"), 1, 3);
        if (tag.getBoolean("ghost_faded")) {
            form = 3;
            setHealth(getMaxHealth());
            setInvisible(false);
            setCustomNameVisible(true);
        }
        entityData.set(FORM, form);
        summoned = tag.getBoolean("ghost_summoned");
        if (tag.contains("home_x")) home = new Vec3(tag.getDouble("home_x"), tag.getDouble("home_y"), tag.getDouble("home_z"));
        court = tag.contains("revival_altar_anchor") ? BlockPos.of(tag.getLong("revival_altar_anchor")) : null;
        waiting = court != null && tag.getBoolean("court_waiting");
        // a theft is not remembered over a reload: the owner's own record settles it
        owed.clear();
        bar.setName(title(form));
        bar.setColor(form == 1 ? BossEvent.BossBarColor.GREEN : form == 2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.WHITE);
        arm();
        setNoGravity(false);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    /** Defeated, discarded or unloaded: the horde goes and the weapon comes home. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            dismissHorde();
            giveBackToOwner();
            bar.removeAllPlayers();
        }
        super.remove(reason);
    }

    @Override
    public void onRemovedFromLevel() {
        if (!level().isClientSide) {
            dismissHorde();
            giveBackToOwner();
        }
        super.onRemovedFromLevel();
    }

    // ---- payloads ----

    public enum Fx {
        THREADS, LANE_WARN, LANE_WARN_RED, SOUNDWAVE, ORB, BAGUA, PILLAR, BLOSSOM, CRACKLE, GALE, LOTUS_WARN,
        LOTUS_RING, CHORD, DEFLECT, BREAK, CLASH, DRONE_WARN, DRONE, NOTE, THRUST, CONE_WARN, MIRROR, DANGER, RIBBON,
        HANDS, SWELL, FISSURE_WARN, CLEAVE, FISSURE, ANCHOR, ANCHOR_TAKEN, STRINGS, FLASH, EMBERS, ARENA_FIRE, ASH,
        CLEAR_GROUND, ALTAR, AMBUSH, STAB, CLEAR
    }

    public record Effect(int source, int kind, Vec3 at, Vec3 way, float size, int ticks, int extra)
            implements CustomPacketPayload {
        public static final Type<Effect> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "ghost_fx"));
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

    public record State(int boss, int phase, float posture, boolean broken, boolean drones, boolean fighting, Vec3 at,
                        int[] horde) implements CustomPacketPayload {
        public static final Type<State> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "ghost_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeVarInt(s.boss);
                    buf.writeByte(s.phase);
                    buf.writeFloat(s.posture);
                    buf.writeBoolean(s.broken);
                    buf.writeBoolean(s.drones);
                    buf.writeBoolean(s.fighting);
                    buf.writeVec3(s.at);
                    buf.writeVarIntArray(s.horde);
                },
                buf -> new State(buf.readVarInt(), buf.readByte(), buf.readFloat(), buf.readBoolean(), buf.readBoolean(),
                        buf.readBoolean(), buf.readVec3(), buf.readVarIntArray(32)));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Effect.TYPE, Effect.CODEC, (p, context) -> GhostDevilClient.accept(p));
        registrar.playToClient(State.TYPE, State.CODEC, (p, context) -> GhostDevilClient.accept(p));
    }
}

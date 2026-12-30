package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Thunder Lord Kang of the Gilded Thunder Court: a fight in two lives. The first is measured and punishes poor
 * spacing; when it is spent the Four Axis seals open, a storm takes the sky and the second begins.
 */
public class ThunderLord extends Foes.Thunder implements CourtMaster {
    public enum Attack { NONE, PALM, ARRAY, STEP, GUARD, TETHERS, MIRAGE, SPEARS, JUDGMENT, HEAVEN }

    public static final int TRANSITION = 60, JUDGMENT_WINDUP = 34, HEAVEN = 100;
    /** The Sacred Lightning Body is a hidden find: one defeat in a thousand. */
    public static final float BODY_CHANCE = 0.001f;
    public static final double ARENA = 24, TETHER_LENGTH = 20, DOME = 11;
    /** In his own court the four tethers run to the spires at the arena's corners. */
    public static final double SPIRE_REACH = SectCourt.ARENA * Math.sqrt(2) + 0.2;
    private static final EntityDataAccessor<Boolean> SEATED =
            SynchedEntityData.defineId(ThunderLord.class, EntityDataSerializers.BOOLEAN);

    /** A blow that lands later: a sigil, a clone's slash, a falling spear. */
    private record Delayed(long at, Vec3 where, Vec3 way, byte shape, double size, float power, boolean parry) {}

    private static final byte CIRCLE = 0, CROSS = 1;

    private final ServerBossEvent bar = new ServerBossEvent(title(1), BossEvent.BossBarColor.YELLOW,
            BossEvent.BossBarOverlay.PROGRESS);
    private final List<Delayed> delayed = new ArrayList<>();
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private Attack attack = Attack.NONE, last = Attack.NONE;
    private int time, rest = 30, phase = 1, transition, stagger, poise, chain, lonely, spin = 1;
    private long nextJudgment, nextLine, lastDodge;
    @Nullable
    private Player quarry;
    private boolean greeted;
    private Vec3 aim = new Vec3(0, 0, 1);
    private Vec3 hub = Vec3.ZERO;
    /** The heart of the floating court he rules from, if this is that Thunder Lord. */
    @Nullable
    private BlockPos court;

    public ThunderLord(EntityType<SectContent.SectFighter> type, Level level) {
        super(type, level);
    }

    private static Component title(int phase) {
        return Component.translatable("bossbar.immortalpath.thunder_" + phase);
    }

    public int phase() {
        return phase;
    }

    public boolean transforming() {
        return transition > 0;
    }

    public Attack attack() {
        return attack;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SEATED, false);
    }

    // ---- the throne ----

    public boolean seated() {
        return entityData.get(SEATED);
    }

    /** Takes the throne of the court whose heart is here, to wait for whoever comes. */
    public void enthrone(BlockPos heart) {
        court = heart;
        entityData.set(SEATED, true);
        sit();
    }

    private void sit() {
        setNoGravity(true);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setPos(court.getX() + 0.5, court.getY() + 3.35, court.getZ() - 23.3);
        setYRot(0);
        setYBodyRot(0);
        setYHeadRot(0);
        setTarget(null);
    }

    /** Whether this player's coming is enough to stand him up: uninvited, and out on the fighting floor. */
    public boolean challengedBy(Player player) {
        if (court == null || !player.isAlive() || player.isCreative() || player.isSpectator()) return false;
        double x = player.getX() - court.getX() - 0.5, y = player.getY() - court.getY(), z = player.getZ() - court.getZ() - 0.5;
        return Math.abs(x) <= 18 && Math.abs(z) <= 18 && y > -1 && y < 6 && !SectCourt.welcomed(player, court.asLong(), SectCourt.Kind.THUNDER);
    }

    /** He leaves the throne for the floor, and the fight opens as it always does. */
    private void rise(Player player) {
        entityData.set(SEATED, false);
        setNoGravity(false);
        Vec3 from = position();
        teleportTo(court.getX() + 0.5, court.getY() + 1, court.getZ() - 8.5);
        fx(Fx.STREAK, from, position().subtract(from), 1, 12, 0);
        sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 3, 0.8f);
        setTarget(player);
    }

    private double reach() {
        return court != null ? SPIRE_REACH : TETHER_LENGTH;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.MobSpawnType reason,
            @Nullable net.minecraft.world.entity.SpawnGroupData data) {
        data = super.finalizeSpawn(level, difficulty, reason, data);
        arm();
        return data;
    }

    /** His greatsword, held for its look: his arts are what strike, so it adds nothing to them. */
    private void arm() {
        ItemStack blade = new ItemStack(Arsenal.THUNDER_GREATSWORD.get());
        blade.set(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS,
                net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, blade);
        // the sword a victor takes comes from his loot, never from his hand
        setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0);
    }

    // ---- being struck ----

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        // the first blow only stands him up
        if (seated()) {
            if (source.getEntity() instanceof Player player && !player.isCreative()) {
                SectCourt.offend(this, player);
                rise(player);
            }
            return false;
        }
        // untouchable while he rises, at the start and between his two lives
        if (transition > 0 || attack == Attack.HEAVEN) return false;
        if (attack == Attack.GUARD && source.getEntity() instanceof LivingEntity attacker && source.getDirectEntity() == attacker) {
            counter(attacker);
            return false;
        }
        return super.hurt(source, stagger > 0 ? amount * 1.5f : amount);
    }

    /** The first life does not end him: it opens the second. */
    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && phase == 1 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            beginTransition();
            return;
        }
        if (!level().isClientSide) {
            say("defeat_final");
            cancel();
            bar.removeAllPlayers();
            broadcastState(false);
        }
        super.die(source);
    }

    /** Enough parries break his stance for a breath. */
    void parried() {
        if (++poise < 3 || transition > 0) return;
        poise = 0;
        cancel();
        stagger = 50;
        pose("thunder_stagger", false, 50);
        ImmortalSounds.POSTURE_BREAK.play(this);
    }

    private void counter(LivingEntity attacker) {
        // the guard is spent before he strikes: whatever answers his counter must not set off another
        attack = Attack.NONE;
        rest = 20;
        fx(Fx.RING, position(), aim, 9, 14, 0);
        ImmortalSounds.THUNDER_GUARD.play(this);
        area(position(), 6.5, 1.3f, false, false);
        // whoever dared is answered, player or not
        if (!(attacker instanceof Player) && attacker != getTarget()) blow(attacker, 1.3f, false);
    }

    // ---- the tick ----

    @Override
    protected void customServerAiStep() {
        if (seated()) {
            sit();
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
        super.customServerAiStep();
        // he does not leave his own court
        if (court != null && position().distanceToSqr(Vec3.atCenterOf(court)) > 45 * 45) {
            teleportTo(court.getX() + 0.5, court.getY() + 1, court.getZ() + 0.5);
        }
        updateBar();
        if (tickCount % 10 == 0) broadcastState(true);
        landDelayed();
        if (transition > 0) {
            transitionStep();
            return;
        }
        if (quarry != null && !quarry.isAlive()) {
            quarry = null;
            say("player_defeat");
            if (foes(48).isEmpty()) {
                reset();
                return;
            }
        }
        LivingEntity target = getTarget();
        if (target instanceof Player player && player.isAlive()) quarry = player;
        if (target == null || !target.isAlive()) {
            // no one left to show it to: he does not hang in the air
            if (attack == Attack.HEAVEN) cancel();
            // left alone for a while, he gathers himself again
            if ((greeted || phase == 2) && ++lonely > 200) reset();
            return;
        }
        lonely = 0;
        trail.addLast(target.position());
        while (trail.size() > 12) trail.removeFirst();
        if (!greeted) {
            greeted = true;
            say("aggro");
            if (target instanceof Player player && Threat.of(this) != null && Threat.dealt(Threat.of(this), player) < 1) {
                nextLine = level().getGameTime() + 80;
            }
            // he opens the fight from the sky
            if (phase == 1) {
                begin(Attack.HEAVEN, target);
                return;
            }
        } else if (nextLine != 0 && level().getGameTime() >= nextLine) {
            nextLine = 0;
            say("low_realm");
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
        double distance = distanceTo(target);
        if (distance > 7) getNavigation().moveTo(target, phase == 2 ? 1.35 : 1);
        else if (distance < 3) getNavigation().stop();
        else getNavigation().moveTo(target, 0.8);
        getLookControl().setLookAt(target);
        if (rest > 0) {
            rest--;
            return;
        }
        if (hasLineOfSight(target) && distance < ARENA + 8) begin(choose(distance), target);
    }

    private Attack choose(double distance) {
        List<Attack> options = new ArrayList<>();
        if (phase == 1) {
            if (distance < 16) options.add(Attack.PALM);
            options.add(Attack.ARRAY);
            if (distance > 3) options.add(Attack.STEP);
            if (distance < 6) options.add(Attack.GUARD);
        } else {
            if (getHealth() < getMaxHealth() * 0.6f && level().getGameTime() >= nextJudgment) return Attack.JUDGMENT;
            options.add(Attack.TETHERS);
            options.add(Attack.MIRAGE);
            options.add(Attack.SPEARS);
            options.add(Attack.ARRAY);
            if (distance < 16) options.add(Attack.PALM);
        }
        if (options.size() > 1) options.remove(last);
        return options.get(random.nextInt(options.size()));
    }

    /** Starts an attack with its warning. */
    public void begin(Attack next, LivingEntity target) {
        attack = next;
        last = next;
        time = 0;
        getNavigation().stop();
        face(target);
        boolean fast = phase == 2;
        Intent.warn(this, target, next);
        switch (next) {
            case PALM -> {
                pose("thunder_palm", false, 13);
                fx(Fx.PALM_CHARGE, position(), aim, 8, 13, 0);
                ImmortalSounds.THUNDER_TELEGRAPH.windup(this, 13);
            }
            case ARRAY -> {
                pose("thunder_stamp", false, 18);
                fx(Fx.RING, position(), aim, 10, 12, 1);
                ImmortalSounds.THUNDER_TELEGRAPH.windup(this, 13);
            }
            case STEP -> {
                pose("thunder_step", false, 6);
                fx(Fx.SILHOUETTE, position(), aim, 1, 6, 0);
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.9f);
            }
            case GUARD -> {
                pose("thunder_guard", false, 64);
                fx(Fx.BARRIER, position(), aim, 2.2f, 64, 0);
                sound(SoundEvents.BEACON_ACTIVATE, 1, 1.4f);
            }
            case TETHERS -> {
                spin = -spin;
                if (court != null) {
                    // from the middle of the floor, the four locked onto the four spires
                    teleportTo(court.getX() + 0.5, court.getY() + 1, court.getZ() + 0.5);
                    aim = new Vec3(1, 0, 1).normalize();
                    setYRot(-45);
                    setYBodyRot(-45);
                    setYHeadRot(-45);
                }
                hub = position();
                pose("thunder_axis", false, 96);
                fx(Fx.TETHERS, hub, aim, (float) reach(), 96, spin);
                sound(SoundEvents.BEACON_AMBIENT, 2, 1.6f);
            }
            case MIRAGE -> {
                pose("thunder_step", false, 10);
                fx(Fx.SILHOUETTE, position(), aim, 1, 10, 0);
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.5f);
            }
            case SPEARS -> {
                pose("thunder_point", false, 14);
                fx(Fx.VORTEX, target.position().add(0, 18, 0), aim, 4, 50, 0);
                sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 1, 0.6f);
            }
            case JUDGMENT -> {
                say("ultimate");
                hub = position();
                nextJudgment = level().getGameTime() + 600;
                pose("thunder_judgment", false, JUDGMENT_WINDUP);
                fx(Fx.JUDGMENT, hub, aim, (float) DOME, JUDGMENT_WINDUP, 0);
                sound(SoundEvents.BEACON_DEACTIVATE, 2, 0.5f);
            }
            case HEAVEN -> {
                hub = position();
                setNoGravity(true);
                setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                pose("thunder_heaven", false, HEAVEN - 8);
                fx(Fx.HEAVEN, hub, aim, 1, HEAVEN, 0);
                sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 3, 0.6f);
                sound(SoundEvents.ELYTRA_FLYING, 1.5f, 0.6f);
            }
            default -> {}
        }
        if (fast && next == Attack.ARRAY) sound(SoundEvents.TRIDENT_RETURN, 1, 1.5f);
    }

    private void perform(LivingEntity target) {
        time++;
        switch (attack) {
            case PALM -> {
                if (time < 9) face(target);
                if (time == 13) {
                    pose("thunder_palm", true, 14);
                    fx(Fx.CRESCENT, position(), aim, 16, 14, 0);
                    ImmortalSounds.THUNDER_PALM.play(this);
                }
                // the wave travels, so it can be rolled through or outrun
                if (time > 13 && time <= 27) wave((time - 13) * 16.0 / 14);
                if (time >= 30) end(14);
            }
            case ARRAY -> {
                if (time == 4 || time == 8 || time == 12) {
                    List<Vec3> seen = new ArrayList<>(trail);
                    int back = time == 4 ? 8 : time == 8 ? 4 : 0;
                    Vec3 at = seen.isEmpty() ? target.position() : seen.get(Math.max(0, seen.size() - 1 - back));
                    fx(Fx.SIGIL, at, aim, 2.2f, 18, 0);
                    delay(18, at, CIRCLE, 2.2, 1.1f, false);
                }
                if (time == 14) pose("thunder_stamp", true, 12);
                if (time >= 34) end(14);
            }
            case STEP -> {
                if (time == 6) blinkBeside(target, 12);
                if (time == 8) {
                    pose("thunder_swipe", false, 8);
                    fx(Fx.CONE, position(), aim, 4.5f, 8, 0);
                }
                if (time == 16) {
                    pose("thunder_swipe", true, 10);
                    fx(Fx.SWIPE, position(), aim, 4.5f, 10, 0);
                    sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.7f);
                    cone(4.5, 0.2, 1f);
                }
                if (time >= 24) end(10);
            }
            case GUARD -> {
                if (time < 20) face(target);
                if (time >= 64) end(12);
            }
            case TETHERS -> {
                setDeltaMovement(Vec3.ZERO);
                if (time > 16 && time % 2 == 0) sweep(time - 16);
                if (time % 20 == 0) sound(SoundEvents.BEACON_AMBIENT, 2, 1.8f);
                if (time >= 96) end(8);
            }
            case MIRAGE -> {
                if (time == 10 || time == 16 || time == 22) {
                    Vec3 from = position();
                    blinkAround(target, 4.5);
                    fx(Fx.CLONE, from, aim, 4, 10, 0);
                    delay(10, from, CROSS, 4, 0.8f, false);
                }
                if (time == 26) pose("thunder_swipe", false, 8);
                if (time == 34) {
                    face(target);
                    pose("thunder_swipe", true, 10);
                    fx(Fx.SWIPE, position(), aim, 4.5f, 10, 0);
                    cone(4.5, 0.2, 1.1f);
                }
                if (time >= 40) end(8);
            }
            case SPEARS -> {
                if (time >= 14 && time < 44 && (time - 14) % 6 == 0) {
                    Vec3 ahead = target.getDeltaMovement().multiply(8, 0, 8);
                    Vec3 at = target.position().add(ahead);
                    fx(Fx.SPEAR, at, new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5), 1.8f, 12, 0);
                    delay(12, at, CIRCLE, 1.8, 1f, false);
                    sound(SoundEvents.TRIDENT_THROW.value(), 1, 1.8f);
                }
                if (time == 14) pose("thunder_point", true, 10);
                if (time >= 56) end(12);
            }
            case JUDGMENT -> {
                setDeltaMovement(Vec3.ZERO);
                if (time == JUDGMENT_WINDUP - 13) ImmortalSounds.THUNDER_TELEGRAPH.windup(this, 13);
                if (time == JUDGMENT_WINDUP) {
                    pose("thunder_judgment", true, 20);
                    fx(Fx.DOME, hub, aim, (float) DOME, 30, 0);
                    ImmortalSounds.THUNDER_PALM.play(this);
                    ImmortalSounds.THUNDER_PILLAR.play(this);
                    sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 3, 0.5f);
                    area(hub, DOME, 2.2f, false, false);
                }
                // the ring at its rim runs outward along the floor: jump it
                if (time > JUDGMENT_WINDUP && time <= JUDGMENT_WINDUP + 8) {
                    shockRing(DOME + (time - JUDGMENT_WINDUP) * 0.9);
                }
                if (time >= JUDGMENT_WINDUP + 40) end(10);
            }
            case HEAVEN -> heaven(target);
            default -> {}
        }
    }

    /** He rises with his arms open while lightning falls all about, then comes down with his sword. */
    private void heaven(LivingEntity target) {
        setDeltaMovement(0, time <= 25 ? 0.24 : time >= 80 && !onGround() ? -0.5 : 0, 0);
        hurtMarked = true;
        if (time >= 16 && time <= 72 && time % 4 == 0) {
            // one bolt seeks where the foe stands, another falls anywhere around
            Vec3 near = new Vec3(target.getX() + random.nextDouble() * 2 - 1, hub.y, target.getZ() + random.nextDouble() * 2 - 1);
            double angle = random.nextDouble() * Math.PI * 2, reach = 3 + random.nextDouble() * 11;
            Vec3 wide = hub.add(Math.cos(angle) * reach, 0, Math.sin(angle) * reach);
            for (Vec3 at : time % 8 == 0 ? new Vec3[]{near, wide} : new Vec3[]{wide}) {
                fx(Fx.SIGIL, at, aim, 1.8f, 16, 0);
                delay(16, at, CIRCLE, 1.8, 0.8f, false);
            }
        }
        if (time == 92) {
            arm();
            fx(Fx.PILLAR, position(), aim, 2.5f, 14, 0);
            ImmortalSounds.THUNDER_PILLAR.play(this);
        }
        if (time >= HEAVEN) {
            setNoGravity(false);
            attack = Attack.NONE;
            rest = 12;
        }
    }

    private void end(int breath) {
        attack = Attack.NONE;
        // in the second life he strings two together before drawing breath
        if (phase == 2 && ++chain < 2) {
            rest = 4;
        } else {
            chain = 0;
            rest = phase == 2 ? 24 : breath + 14;
        }
    }

    // ---- what the blows touch ----

    private List<Player> foes(double reach) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
    }

    /** Everyone this attack may strike: players, and whatever else is being fought. */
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
        // untouched after rolling or stepping out of it: he notices
        long now = level().getGameTime();
        if (!landed[0] && foe instanceof Player player && Guard.rolledWithin(player, 12) && now - lastDodge > 600) {
            lastDodge = now;
            say("dodged");
        }
        return landed[0];
    }

    private void area(Vec3 at, double radius, float power, boolean parry, boolean grounded) {
        for (LivingEntity foe : marks(32)) {
            Vec3 to = foe.position().subtract(at);
            if (to.multiply(1, 0, 1).length() <= radius && Math.abs(to.y) < 6 && (!grounded || foe.onGround())) {
                blow(foe, power, parry);
            }
        }
    }

    private void cone(double reach, double cos, float power) {
        for (LivingEntity foe : marks(reach + 2)) {
            Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
            if (flat.length() <= reach && (flat.lengthSqr() < 1 || flat.normalize().dot(aim) >= cos)) blow(foe, power, true);
        }
    }

    /** The palm's crescent, at this distance from him. */
    private void wave(double distance) {
        for (LivingEntity foe : marks(20)) {
            Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
            double along = flat.dot(aim), across = flat.subtract(aim.scale(along)).length();
            if (Math.abs(along - distance) <= 0.8 && across <= 2 + distance * 0.12 && blow(foe, 1.2f, true)) {
                foe.knockback(1.6, -aim.x, -aim.z);
                foe.hurtMarked = true;
            }
        }
    }

    /** Whether a tether, at this many ticks into its turn, passes through this spot. */
    public boolean tetherTouches(Vec3 spot, int turning) {
        Vec3 flat = spot.subtract(hub).multiply(1, 0, 1);
        double distance = flat.length();
        if (distance < 1 || distance > reach()) return false;
        double start = Math.atan2(aim.z, aim.x) + spin * turning * TETHER_SPEED;
        double angle = Math.atan2(flat.z, flat.x);
        for (int i = 0; i < 4; i++) {
            double gap = Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(angle - start - i * Math.PI / 2)));
            if (Math.sin(Math.toRadians(Math.min(90, gap))) * distance < 0.7) return true;
        }
        return false;
    }

    /** Radians a tether turns each tick. */
    public static final double TETHER_SPEED = Math.toRadians(1.8);

    private void sweep(int turning) {
        for (LivingEntity foe : marks(reach() + 2)) {
            // the beams run low: a jump clears them
            if (foe.getY() > hub.y + 0.6) continue;
            if (tetherTouches(foe.position(), turning) && foe.invulnerableTime <= 10) blow(foe, 0.7f, false);
        }
    }

    private void shockRing(double radius) {
        for (LivingEntity foe : marks(24)) {
            double distance = foe.position().subtract(hub).multiply(1, 0, 1).length();
            if (foe.onGround() && Math.abs(distance - radius) < 0.6) blow(foe, 0.9f, false);
        }
    }

    private void delay(int ticks, Vec3 where, byte shape, double size, float power, boolean parry) {
        if (delayed.size() >= 16) delayed.remove(0);
        delayed.add(new Delayed(level().getGameTime() + ticks, where, aim, shape, size, power, parry));
    }

    private void landDelayed() {
        long now = level().getGameTime();
        for (int i = delayed.size() - 1; i >= 0; i--) {
            Delayed d = delayed.get(i);
            if (now < d.at) continue;
            delayed.remove(i);
            if (d.shape == CROSS) {
                fx(Fx.CROSS, d.where, d.way, (float) d.size, 10, 0);
                sound(SoundEvents.TRIDENT_HIT, 1, 1.7f);
                Vec3 side = new Vec3(-d.way.z, 0, d.way.x);
                for (LivingEntity foe : marks(24)) {
                    Vec3 flat = foe.position().subtract(d.where).multiply(1, 0, 1);
                    double a = Math.abs(flat.dot(d.way)), b = Math.abs(flat.dot(side));
                    if (a <= d.size && b <= 0.8 || b <= d.size && a <= 0.8) blow(foe, d.power, d.parry);
                }
            } else {
                fx(Fx.PILLAR, d.where, d.way, (float) d.size, 14, 0);
                // his opening rains a bolt every four ticks: every other one is heard, or it is only a roar
                if (attack != Attack.HEAVEN || time % 8 < 4) ImmortalSounds.THUNDER_PILLAR.play(this, d.where);
                area(d.where, d.size, d.power, d.parry, false);
            }
        }
    }

    // ---- moving ----

    private void face(LivingEntity target) {
        Vec3 way = target.position().subtract(position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.01) return;
        aim = way.normalize();
        float yaw = (float) (Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private void blinkTo(Vec3 to, LivingEntity target) {
        Vec3 from = position();
        if (from.distanceTo(to) > 14) to = from.add(to.subtract(from).normalize().scale(14));
        if (!randomTeleport(to.x, target.getY(), to.z, false)) return;
        fx(Fx.STREAK, from, position().subtract(from), 1, 12, 0);
        sound(SoundEvents.ENDERMAN_TELEPORT, 1, 1.8f);
        face(target);
    }

    private void blinkBeside(LivingEntity target, double reach) {
        Vec3 behind = Vec3.directionFromRotation(0, target.getYRot()).scale(-2.6);
        Vec3 side = new Vec3(-behind.z, 0, behind.x);
        Vec3 to = target.position().add(random.nextBoolean() ? behind : random.nextBoolean() ? side : side.scale(-1));
        blinkTo(to, target);
    }

    private void blinkAround(LivingEntity target, double radius) {
        double angle = random.nextDouble() * Math.PI * 2;
        blinkTo(target.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius), target);
    }

    // ---- the second life ----

    /** The first bar is empty: he kneels, rises, and takes the sky. */
    public void beginTransition() {
        cancel();
        phase = 2;
        transition = TRANSITION;
        hub = position();
        setHealth(1);
        setNoGravity(true);
        bar.setName(title(2));
        bar.setColor(BossEvent.BossBarColor.PURPLE);
        say("transition");
        pose("thunder_kneel", false, 20);
        fx(Fx.FLASH, position(), aim, 1, 4, 0);
        // the bell, the swell and the clap at tick 44 are one recording
        ImmortalSounds.THUNDER_PHASE2.play(this);
        broadcastState(true);
    }

    private void transitionStep() {
        int t = TRANSITION - transition;
        transition--;
        getNavigation().stop();
        setDeltaMovement(0, t >= 20 && t < 35 ? 0.2 : 0, 0);
        hurtMarked = true;
        if (t == 20) {
            pose("thunder_ascend", false, 40);
        }
        if (t == 44) {
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2;
                Vec3 anchor = court == null ? hub.add(Math.cos(angle) * ARENA, 0, Math.sin(angle) * ARENA)
                        : Vec3.atBottomCenterOf(court).add((i < 2 ? 1 : -1) * SectCourt.ARENA, 1,
                                (i % 2 == 0 ? 1 : -1) * SectCourt.ARENA);
                fx(Fx.ANCHOR, anchor, position().add(0, 1.5, 0).subtract(anchor), 1, 30, 0);
            }
        }
        setHealth(Math.max(1, getMaxHealth() * t / (TRANSITION - 1f)));
        if (transition == 0) {
            setHealth(getMaxHealth());
            setNoGravity(false);
            rest = 10;
            chain = 0;
            nextJudgment = level().getGameTime() + 200;
            broadcastState(true);
        }
    }

    private void cancel() {
        ImmortalSounds.hush(this);
        attack = Attack.NONE;
        delayed.clear();
        chain = 0;
        Choreo.send(this, Choreo.END, 1);
        // whatever was interrupted, he is left standing with his sword
        setNoGravity(false);
        if (getMainHandItem().isEmpty()) arm();
        fx(Fx.CLEAR, position(), aim, 0, 1, 0);
    }

    private void reset() {
        cancel();
        phase = 1;
        transition = stagger = poise = lonely = 0;
        greeted = false;
        nextLine = 0;
        quarry = null;
        setNoGravity(false);
        setHealth(getMaxHealth());
        setTarget(null);
        bar.setName(title(1));
        bar.setColor(BossEvent.BossBarColor.YELLOW);
        bar.removeAllPlayers();
        broadcastState(false);
        if (court != null) enthrone(court);
    }

    // ---- telling the players ----

    private void say(String line) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 48 * 48 && player.connection.hasChannel(Effect.TYPE)) {
                player.displayClientMessage(Component.translatable("thunder.immortalpath." + line), false);
            }
        }
    }

    private void updateBar() {
        if (tickCount % 5 != 0 && transition == 0) return;
        if (!(level() instanceof ServerLevel server)) return;
        bar.setProgress(net.minecraft.util.Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        boolean fighting = greeted || phase == 2 || getHealth() < getMaxHealth();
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
        send(new State(getId(), phase, transition, fighting && (greeted || phase == 2) && isAlive(), position()), State.TYPE);
    }

    private void pose(String move, boolean strike, int ticks) {
        Choreo.send(this, new Choreo.Cue(getId(), strike ? Choreo.POSE : Choreo.GATHER, move, 0, ticks, (byte) 0, 0, 0, 0,
                false, position(), aim, List.of()));
    }

    // ---- what is left behind ----

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        // his own reward takes the place of an elder's ordinary writing
        drop(level, new ItemStack(Progression.GOLDEN_SEAL.get()));
        if (source.getEntity() instanceof Player player) {
            Cultivation c = Cultivation.of(player);
            var lesson = java.util.stream.Stream.of(Skills.Skill.THUNDER_PALM, Skills.Skill.SEVEN_THUNDERS, Skills.Skill.THUNDER_PALACE).filter(s -> !c.knows(s)).findFirst().orElse(null);
            if (lesson != null) drop(level, new ItemStack(SectContent.manual(lesson)));
            if (random.nextFloat() < BODY_CHANCE) {
                drop(level, new ItemStack(SectContent.manual(Skills.Skill.THUNDER_BODY)));
            }
        }
    }

    private void drop(ServerLevel level, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, getX(), getY() + 0.5, getZ(), stack);
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("thunder_phase", phase);
        tag.putBoolean("thunder_rising", transition > 0);
        if (court != null) tag.putLong("thunder_court", court.asLong());
        tag.putBoolean("thunder_seated", seated());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        phase = tag.getInt("thunder_phase") == 2 ? 2 : 1;
        if (phase == 2) {
            bar.setName(title(2));
            bar.setColor(BossEvent.BossBarColor.PURPLE);
        }
        if (tag.getBoolean("thunder_rising")) setHealth(getMaxHealth());
        setNoGravity(false);
        if (tag.contains("thunder_court")) court = BlockPos.of(tag.getLong("thunder_court"));
        entityData.set(SEATED, court != null && tag.getBoolean("thunder_seated"));
        if (getMainHandItem().isEmpty()) arm();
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

    // ---- payloads ----

    public enum Fx {
        PALM_CHARGE, CRESCENT, RING, SIGIL, PILLAR, SILHOUETTE, STREAK, CONE, SWIPE, BARRIER, TETHERS, CLONE, CROSS,
        VORTEX, SPEAR, JUDGMENT, DOME, ANCHOR, FLASH, CLEAR, HEAVEN
    }

    /** One effect to draw. way is a direction or an offset, depending on the kind. */
    public record Effect(int source, int kind, Vec3 at, Vec3 way, float size, int ticks, int extra)
            implements CustomPacketPayload {
        public static final Type<Effect> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "thunder_fx"));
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

    /** Where the fight stands; repeated, so that a client that stops hearing it can clear everything. */
    public record State(int boss, int phase, int transition, boolean fighting, Vec3 at) implements CustomPacketPayload {
        public static final Type<State> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "thunder_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeVarInt(s.boss);
                    buf.writeByte(s.phase);
                    buf.writeVarInt(s.transition);
                    buf.writeBoolean(s.fighting);
                    buf.writeVec3(s.at);
                },
                buf -> new State(buf.readVarInt(), buf.readByte(), buf.readVarInt(), buf.readBoolean(), buf.readVec3()));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Effect.TYPE, Effect.CODEC, (p, context) -> ThunderLordClient.accept(p));
        registrar.playToClient(State.TYPE, State.CODEC, (p, context) -> ThunderLordClient.accept(p));
    }
}

package com.immortalpath;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A martial artist of a mortal sect. Like a player, each has a pool of qi and weapon arts with a cost and a
 * cooldown. Every art is wound up where it can be seen, then struck: stepping out of its reach avoids it.
 */
public abstract class MortalSectNpc extends SectContent.SectFighter {
    /** True while an art is being wound up; the renderer raises the weapon. */
    private static final EntityDataAccessor<Boolean> WINDING =
            SynchedEntityData.defineId(MortalSectNpc.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation RANK = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "gate_rank");

    /** A weapon art. reach and arc describe where it lands; more than one strike makes a combo. */
    public record Art(String name, int cost, int cooldown, int windup, double fromRange, double toRange,
                      double reach, double arc, float power, int strikes, double lunge, SoundEvent sound) {}

    public static final Art SWORD_FLURRY = new Art("sword_flurry", 15, 50, 14, 0, 4, 3.2, 0.4, 0.8f, 3, 0.35,
            SoundEvents.PLAYER_ATTACK_SWEEP);
    public static final Art SPEAR_LUNGE = new Art("spear_lunge", 20, 70, 18, 3, 8, 5.5, 0.92, 1.4f, 1, 0.9,
            SoundEvents.TRIDENT_THROW.value());
    public static final Art DAGGER_POUNCE = new Art("dagger_pounce", 18, 60, 12, 3, 9, 2.8, 0.3, 0.7f, 2, 1.1,
            SoundEvents.PHANTOM_FLAP);
    public static final Art STAFF_SWEEP = new Art("staff_sweep", 20, 80, 22, 0, 3.5, 4, -1, 1.2f, 1, 0,
            SoundEvents.PLAYER_ATTACK_KNOCKBACK);
    /** The elder's thrust, always launched from a glowing guard. */
    public static final Art ELDER_THRUST = new Art("elder_thrust", 30, 100, 24, 0, 12, 6, 0.9, 1.8f, 1, 1.5,
            SoundEvents.TRIDENT_RIPTIDE_1.value());

    protected float qi = 100;
    private final List<Long> ready = new ArrayList<>();
    private Art current;
    private int windup, strikesLeft, between, pause;
    private Vec3 aim = Vec3.ZERO;
    /** Whether the target stood inside the strike when it was wound up, so escaping it counts as a dodge. */
    private boolean threatened;
    /** How many sects the challenger had beaten: each gatekeeper is stronger than the last. */
    private int gateRank;

    protected MortalSectNpc(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    /** The arts this fighter knows. */
    protected abstract List<Art> arts();

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WINDING, false);
    }

    public boolean winding() {
        return entityData.get(WINDING);
    }

    public float qi() {
        return qi;
    }

    public int gateRank() {
        return gateRank;
    }

    /** The same rule a player lives by: no art without the qi for it. */
    protected boolean spendQi(int cost) {
        if (qi < cost) return false;
        qi -= cost;
        return true;
    }

    public void setGateRank(int rank) {
        gateRank = Math.max(0, Math.min(rank, 5));
        scale(Attributes.MAX_HEALTH, gateRank * (isMaster() ? 0.45 : 0.25));
        scale(Attributes.ATTACK_DAMAGE, gateRank * 0.2);
        setHealth(getMaxHealth());
    }

    private void scale(Holder<Attribute> attribute, double amount) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(RANK);
        if (amount > 0) {
            instance.addPermanentModifier(new AttributeModifier(RANK, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 == 0) qi = Math.min(100, qi + 8 + gateRank);
        if (pause > 0) pause--;
        if (current != null) {
            continueArt();
        } else if (pause == 0 && getTarget() != null && hasLineOfSight(getTarget())) {
            choose(getTarget());
        }
    }

    private void choose(LivingEntity target) {
        double distance = distanceTo(target);
        List<Art> arts = arts();
        while (ready.size() < arts.size()) ready.add(0L);
        long now = level().getGameTime();
        List<Art> usable = new ArrayList<>();
        for (int i = 0; i < arts.size(); i++) {
            Art art = arts.get(i);
            if (now >= ready.get(i) && qi >= art.cost() && distance >= art.fromRange() && distance <= art.toRange()) {
                usable.add(art);
            }
        }
        if (usable.isEmpty()) return;
        Art art = usable.get(random.nextInt(usable.size()));
        ready.set(arts.indexOf(art), now + art.cooldown());
        begin(art, target);
    }

    /** Raises the weapon: the warning before the blow. */
    public boolean begin(Art art, LivingEntity target) {
        if (!spendQi(art.cost())) return false;
        current = art;
        // a stronger gatekeeper gives a little less warning, never less than ten ticks
        windup = Math.max(10, art.windup() - gateRank);
        strikesLeft = art.strikes();
        between = 0;
        face(target);
        threatened = inStrike(art, target, art.lunge() * 1.5);
        entityData.set(WINDING, true);
        if (art == ELDER_THRUST) setGlowingTag(true);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), getSoundSource(), 1f, 0.6f);
        return true;
    }

    /** The guard is a brief stance that turns aside most blows. */
    public boolean guarding() {
        return current == ELDER_THRUST && windup > 0;
    }

    private void face(LivingEntity target) {
        aim = target.position().subtract(position()).multiply(1, 0, 1).normalize();
        float yaw = (float) (Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private boolean inStrike(Art art, LivingEntity other, double extra) {
        Vec3 to = other.position().subtract(position());
        Vec3 flat = to.multiply(1, 0, 1);
        return Math.abs(to.y) < 2 && flat.length() <= art.reach() + extra
                && (art.arc() <= -1 || flat.lengthSqr() < 1 || flat.normalize().dot(aim) >= art.arc());
    }

    private void continueArt() {
        getNavigation().stop();
        if (windup > 0) {
            warn();
            if (--windup == 0) {
                entityData.set(WINDING, false);
                setGlowingTag(false);
            }
            return;
        }
        if (between > 0) {
            between--;
            return;
        }
        strike();
        if (--strikesLeft > 0) {
            between = 7;
        } else {
            current = null;
            pause = 12;
        }
    }

    /** Marks on the ground where the blow will fall. */
    private void warn() {
        if (!(level() instanceof ServerLevel server) || windup % 4 != 0) return;
        double half = current.arc() <= -1 ? Math.PI : Math.acos(current.arc());
        double facing = Math.atan2(aim.z, aim.x);
        for (int i = -4; i <= 4; i++) {
            double angle = facing + half * i / 4;
            server.sendParticles(ParticleTypes.CRIT, getX() + Math.cos(angle) * current.reach(), getY() + 0.15,
                    getZ() + Math.sin(angle) * current.reach(), 1, 0, 0, 0, 0);
        }
    }

    /** Lets fly: a lunge if the art has one, then everything still in the way is hit. */
    public void strike() {
        if (current == null) return;
        Art art = current;
        if (art.lunge() > 0) {
            setDeltaMovement(aim.x * art.lunge(), 0.2, aim.z * art.lunge());
            hurtMarked = true;
        }
        swing(InteractionHand.MAIN_HAND);
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * art.power();
        double travel = art.lunge() * 1.5;
        LivingEntity target = getTarget();
        boolean reached = false;
        for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(art.reach() + travel),
                e -> e != this && e.isAlive() && (e == target || e instanceof Player p && !p.isCreative() && !p.isSpectator()))) {
            if (!inStrike(art, other, travel)) continue;
            // a later strike of a combo must land even though the first one just did
            if (art.strikes() > 1) other.invulnerableTime = 0;
            if (other.hurt(damageSources().mobAttack(this), damage)) {
                reached = true;
                if (art == STAFF_SWEEP) other.knockback(1.4, getX() - other.getX(), getZ() - other.getZ());
            }
        }
        level().playSound(null, getX(), getY(), getZ(), art.sound(), getSoundSource(), 1f, 1.2f);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, getX() + aim.x * 2, getY() + 1, getZ() + aim.z * 2, 1, 0, 0, 0, 0);
        }
        // stepping out of a blow that had you in reach is a clean dodge
        if (!reached && threatened && target instanceof Player player) {
            Progression.insight(player, 3);
            threatened = false;
        }
    }

    public boolean busy() {
        return current != null;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, guarding() ? amount * 0.25f : amount);
    }

    /** A beaten elder leaves the writing that opens the challenger's next bottleneck. */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (!isMaster() || !(source.getEntity() instanceof Player player)) return;
        Cultivation c = Cultivation.of(player);
        boolean high = c.realm().ordinal() >= RealmTier.FIVE_ENERGIES.ordinal() && gateRank >= 1;
        spawnAtLocation(new ItemStack(high ? Progression.SEAL.get() : Progression.SCROLL.get()));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("gate_rank", gateRank);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        gateRank = tag.getInt("gate_rank");
    }

    // ---- the Cinder Gate's own ----

    /** Outer disciples come in four schools, each with one art, told apart by the weapon in hand. */
    public static class OuterDisciple extends MortalSectNpc {
        public enum Style { SWORD, SPEAR, DAGGERS, STAFF }

        private Style style = Style.SWORD;

        public OuterDisciple(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        public Style style() {
            return style;
        }

        public void setStyle(Style style) {
            this.style = style;
            Foes.arm(this, switch (style) {
                case SWORD -> Arsenal.JIAN.get();
                case SPEAR -> Wild.IRON_SPEAR.get();
                case DAGGERS -> Arsenal.TWIN_DAGGERS.get();
                case STAFF -> Arsenal.IRON_STAFF.get();
            });
        }

        @Override
        protected List<Art> arts() {
            return List.of(switch (style) {
                case SWORD -> SWORD_FLURRY;
                case SPEAR -> SPEAR_LUNGE;
                case DAGGERS -> DAGGER_POUNCE;
                case STAFF -> STAFF_SWEEP;
            });
        }

        @Override
        @Nullable
        public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                            MobSpawnType reason, @Nullable SpawnGroupData data) {
            data = super.finalizeSpawn(level, difficulty, reason, data);
            setStyle(Style.values()[random.nextInt(Style.values().length)]);
            return data;
        }

        @Override
        public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putInt("style", style.ordinal());
        }

        @Override
        public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            style = Style.values()[Math.floorMod(tag.getInt("style"), Style.values().length)];
        }
    }

    /** The mini-boss: a glowing guard into a dashing thrust, and a sweep for anyone who crowds in. */
    public static class Elder extends MortalSectNpc {
        public Elder(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected List<Art> arts() {
            return List.of(); // the master fights with a move set of its own, see Moves
        }

        @Override
        @Nullable
        public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                            MobSpawnType reason, @Nullable SpawnGroupData data) {
            data = super.finalizeSpawn(level, difficulty, reason, data);
            Foes.arm(this, Arsenal.DAO.get());
            return data;
        }
    }
}

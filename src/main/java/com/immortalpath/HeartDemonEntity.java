package com.immortalpath;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * The cultivator's own shadow: their armour and arms (copies that can never drop), a body a little stronger than
 * theirs, a faster tempo, and every art they know. Its arts scar the land, within the protections.
 */
public class HeartDemonEntity extends Monster {
    public static final String COPY = "heart_demon_copy";
    /** How much shorter its wind-ups and rests are. */
    public static final float TEMPO = 0.75f;
    public static final int MOST_BLOCKS = 80;

    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(HeartDemonEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private Moves.Set moveSet;
    private long nextEvade;

    public HeartDemonEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    /** Steps a shadow of {@code player} out at {@code at}. An echo is a faint one, half as hard to put down. */
    static HeartDemonEntity raise(ServerLevel level, Player player, BlockPos at, boolean echo) {
        if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) at = player.blockPosition();
        HeartDemonEntity mirror = HeartDemon.MIRROR.get().create(level);
        if (mirror == null) return null;
        mirror.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot() + 180, 0);
        mirror.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.MOB_SUMMONED, null);
        // the move set is read as it joins the world, so the shadow is shaped first
        mirror.copy(player, echo);
        if (!level.addFreshEntity(mirror)) return null;
        level.sendParticles(ParticleTypes.SQUID_INK, mirror.getX(), mirror.getY() + 1, mirror.getZ(), 60, 0.4, 0.9, 0.4, 0.05);
        level.playSound(null, at, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2f, 0.5f);
        level.playSound(null, at, SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 0.5f, 0.6f);
        return mirror;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
    }

    public Optional<UUID> owner() {
        return entityData.get(OWNER);
    }

    public Moves.Set moveSet() {
        return moveSet;
    }

    private void copy(Player player, boolean echo) {
        entityData.set(OWNER, Optional.of(player.getUUID()));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot == EquipmentSlot.BODY) continue;
            ItemStack copy = player.getItemBySlot(slot).copy();
            if (!copy.isEmpty()) CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> tag.putBoolean(COPY, true));
            setItemSlot(slot, copy);
            setDropChance(slot, 0);
        }
        float share = echo ? 0.6f : 1;
        base(Attributes.MAX_HEALTH, Math.max(40, player.getMaxHealth() * 1.3) * share);
        // the copied gear adds its own share, so the body only makes up the rest
        base(Attributes.ATTACK_DAMAGE, Math.max(3, player.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.2
                - fromGear(Attributes.ATTACK_DAMAGE)) * share);
        base(Attributes.ARMOR, Math.max(0, player.getAttributeValue(Attributes.ARMOR) * 1.15 - fromGear(Attributes.ARMOR)));
        base(Attributes.ARMOR_TOUGHNESS, player.getAttributeValue(Attributes.ARMOR_TOUGHNESS) * 0.15);
        base(Attributes.MOVEMENT_SPEED, 0.34);
        setHealth(getMaxHealth());
        setCustomName(Component.translatable("entity.immortalpath.heart_mirror"));
        moveSet = Moves.mirrorSet(Cultivation.of(player).learned, player.getMainHandItem());
        setTarget(player);
    }

    private void base(Holder<Attribute> attribute, double value) {
        getAttribute(attribute).setBaseValue(value);
    }

    private double fromGear(Holder<Attribute> attribute) {
        double[] sum = {0};
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            getItemBySlot(slot).forEachModifier(slot, (held, modifier) -> {
                if (held.equals(attribute) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                    sum[0] += modifier.amount();
                }
            });
        }
        return sum[0];
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        // a blink leaves its shape behind in ink
        if (level() instanceof ServerLevel server && tickCount > 1 && distanceToSqr(xo, yo, zo) > 6) {
            server.sendParticles(ParticleTypes.SQUID_INK, xo, yo + 1, zo, 16, 0.2, 0.6, 0.2, 0.01);
        }
        if (tickCount % 10 != 0) return;
        Player prey = prey();
        if (prey == null) discard();
        else if (getTarget() != prey) setTarget(prey);
    }

    /** The player this shadow mirrors, if they are still here to face it. */
    private Player here() {
        Player owner = owner().map(level()::getPlayerByUUID).orElse(null);
        return owner != null && owner.isAlive() && owner.distanceToSqr(this) <= 48 * 48 ? owner : null;
    }

    /**
     * Its own cultivator first. One standing right beside it draws its blows only while the owner is further off;
     * once the owner is gone it turns on whoever is near. Null when there is no one left.
     */
    Player prey() {
        Player owner = here();
        double reach = owner == null ? 24 : 4;
        Player other = level().players().stream()
                .filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && distanceToSqr(p) <= reach * reach
                        && !owner().map(p.getUUID()::equals).orElse(false))
                .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (owner == null) return other;
        return other != null && distanceToSqr(owner) > 36 ? other : owner;
    }

    /** While its owner can still face it, no one else may finish it: the trial is theirs. */
    static void spare(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof HeartDemonEntity mirror && event.getSource().getEntity() instanceof Player player
                && !mirror.owner().map(player.getUUID()::equals).orElse(false) && mirror.here() != null) {
            event.setNewDamage(Math.min(event.getNewDamage(), Math.max(0, mirror.getHealth() - 1)));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof SoulBanner.Shade) return false;
        // one swing in five is stepped around, so mashing does not pay
        if (source.getDirectEntity() instanceof Player && level() instanceof ServerLevel server && amount < getHealth()
                && server.getGameTime() >= nextEvade && random.nextInt(5) == 0) {
            nextEvade = server.getGameTime() + 40;
            Vec3 aside = Vec3.directionFromRotation(0, getYRot() + (random.nextBoolean() ? 90 : -90)).scale(1.1);
            setDeltaMovement(aside.x, 0.15, aside.z);
            hurtMarked = true;
            server.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1, getZ(), 12, 0.2, 0.6, 0.2, 0.02);
            server.playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.HOSTILE, 1f, 0.6f);
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        Player owner = owner().map(level()::getPlayerByUUID).orElse(null);
        if (owner == null || !owner.isAlive() || source.getEntity() != owner) return;
        if (Tribulation.undergoing(owner)) Tribulation.mirrorSlain(owner);
        else HeartDemon.overcome(owner);
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    /** Nothing it wears or holds ever falls: they are copies. */
    @Override
    protected void dropEquipment() {}

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {}

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    // ---- what its arts do to the land ----

    /** Called as a move lands: fire along burning arts, broken ground under heavy ones. */
    void ruin(String move, Vec3 aim, double reach, List<Vec3> spots) {
        if (!(level() instanceof ServerLevel server)
                || !server.getGameRules().getBoolean(HeartDemon.GRIEFING)) return;
        Player owner = owner().map(level()::getPlayerByUUID).orElse(null);
        if (owner == null) return;
        int[] left = {MOST_BLOCKS};
        switch (move) {
            case "echo_eclipse" -> {
                smash(server, owner, position(), 4, left);
                for (int i = 0; i < 8; i++) {
                    ignite(server, owner, position().add(Math.cos(i * 0.8) * 5, 0, Math.sin(i * 0.8) * 5));
                }
            }
            case "echo_thunder", "echo_seven" -> {
                for (Vec3 at : spots.isEmpty() ? List.of(position().add(aim.scale(reach))) : spots) {
                    smash(server, owner, at.add(0, -0.5, 0), 1, left);
                    ignite(server, owner, at);
                }
            }
            case "echo_flame" -> {
                for (double d = 2; d <= reach; d += 1.5) ignite(server, owner, position().add(aim.scale(d)));
            }
            case "echo_palm", "echo_arc", "echo_thrust", "echo_star" ->
                    smash(server, owner, position().add(aim.scale(Math.min(reach, 4))).add(0, 1, 0), 1.6, left);
            default -> {}
        }
    }

    /** The same protections as the Void-Severing Eclipse; a court floor refuses through its break event. */
    private static boolean allowed(ServerLevel level, Player owner, BlockPos pos, BlockState state) {
        if (state.getDestroySpeed(level, pos) < 0 || state.hasBlockEntity() || state.is(BlockTags.WITHER_IMMUNE)) return false;
        if (!owner.mayBuild() || !level.mayInteract(owner, pos)) return false;
        return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, owner)).isCanceled();
    }

    private void smash(ServerLevel level, Player owner, Vec3 middle, double radius, int[] left) {
        BlockPos at = BlockPos.containing(middle);
        int r = (int) Math.ceil(radius);
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            if (left[0] <= 0) return;
            if (pos.distToCenterSqr(middle) > radius * radius) continue;
            // the ground its owner stands on is spared
            if (pos.getY() < owner.getY() && Math.abs(pos.getX() + 0.5 - owner.getX()) < 1.5
                    && Math.abs(pos.getZ() + 0.5 - owner.getZ()) < 1.5) continue;
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.getFluidState().isEmpty() && allowed(level, owner, pos, state)) {
                level.destroyBlock(pos.immutable(), false);
                left[0]--;
            }
        }
    }

    private void ignite(ServerLevel level, Player owner, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        if (!level.getBlockState(pos).isAir()) return;
        BlockState under = level.getBlockState(pos.below());
        if (under.isAir() || !BaseFireBlock.canBePlacedAt(level, pos, getDirection())
                || !allowed(level, owner, pos.below(), under)) return;
        level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
    }
}

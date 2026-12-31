package com.immortalpath;

import com.immortalpath.CelestialSpells.Cast;
import com.immortalpath.CelestialSpells.Spell;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Venerable Qing Xu, the Sealed Celestial. He sits in the frozen mirror at the edge of the Bright Cold Realm, holding
 * his own madness shut with nine golden seals. Whoever wakes him fights him over the sanctuary, then across the open
 * sky, then under a heaven he has torn open. What he casts is in {@link CelestialSpells}; what he breaks is put back
 * by {@link MirrorSanctuaryReset}.
 */
public class NirvanaBossEntity extends Monster {
    /** Players this near are told what he does. */
    static final double SEEN = CelestialSpells.SEEN;
    /** The sky he fights in once the first seals are broken. */
    public static final int LOW = 120, HIGH = 290;
    static final int WAKING = 100, ASCENT = 70, MADNESS = 90, FALL = 100;
    static final float SECOND = 0.7f, THIRD = 0.35f;
    private static final double TETHER = 330;

    public static final DeferredHolder<EntityType<?>, EntityType<NirvanaBossEntity>> TYPE = SectContent.ENTITIES.register("qing_xu",
            () -> EntityType.Builder.of(NirvanaBossEntity::new, MobCategory.MONSTER).sized(0.7f, 2f).fireImmune()
                    .clientTrackingRange(20).updateInterval(1).build("qing_xu"));

    /** Teaches one of his three smaller arts, whichever comes first that the reader lacks. */
    public static final DeferredItem<Item> SCROLL = SectContent.ITEMS.register("celestial_spell_scroll",
            () -> new Item(new Item.Properties().stacksTo(1).fireResistant()) {
                @Override
                public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                    ItemStack stack = player.getItemInHand(hand);
                    if (level.isClientSide) return InteractionResultHolder.success(stack);
                    Cultivation c = Cultivation.of(player);
                    for (Skills.Skill skill : ARTS) {
                        if (c.knows(skill)) continue;
                        if (c.rank() < skill.rank) {
                            player.displayClientMessage(Component.translatable("msg.immortalpath.scroll_too_deep"), true);
                            return InteractionResultHolder.fail(stack);
                        }
                        Cultivation.learn(player, skill);
                        stack.shrink(1);
                        return InteractionResultHolder.success(stack);
                    }
                    player.displayClientMessage(Component.translatable("msg.immortalpath.scroll_spent"), true);
                    return InteractionResultHolder.fail(stack);
                }

                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable("item.immortalpath.celestial_spell_scroll.hint").withStyle(ChatFormatting.GRAY));
                }
            });
    static final Skills.Skill[] ARTS = {Skills.Skill.CALL_WIND, Skills.Skill.MAGIC_ARSENAL, Skills.Skill.ICE_SEAL};

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(TYPE.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 800).add(Attributes.ATTACK_DAMAGE, 18).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 128).add(Attributes.ARMOR, 10).build()));
    }

    private static final EntityDataAccessor<Boolean> SEATED = SynchedEntityData.defineId(NirvanaBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(NirvanaBossEntity.class, EntityDataSerializers.INT);

    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("bossbar.immortalpath.qing_xu"),
            BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
    private final List<CelestialSpells.Working> spells = new ArrayList<>();
    private final Deque<Spell> deck = new ArrayDeque<>();
    private final Set<UUID> warned = new HashSet<>();
    private Vec3 seat = Vec3.ZERO, goal;
    private int transition, busy, rest, opening, lonely, light;
    private boolean awake, slaying;
    private double around;
    /** For tests: break blocks wherever he is. */
    boolean anywhere;

    public NirvanaBossEntity(EntityType<? extends NirvanaBossEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setNoGravity(true);
        xpReward = 500;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SEATED, true);
        builder.define(PHASE, 1);
    }

    @Override
    protected void registerGoals() {
        // nothing of the ordinary kind: see customServerAiStep
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        enthrone(position());
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    // ---- his seat ----

    public boolean seated() {
        return entityData.get(SEATED);
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    /** How many of the nine seals still hold. */
    public int seals() {
        if (phase() >= 3) return 0;
        return Mth.clamp((int) Math.ceil((getHealth() / getMaxHealth() - THIRD) / (1 - THIRD) * 9), 1, 9);
    }

    public boolean transforming() {
        return transition > 0;
    }

    /** Out of breath and open to being struck. */
    public boolean open() {
        return opening > 0;
    }

    List<CelestialSpells.Working> spells() {
        return spells;
    }

    /** Takes his seat here, to wait. */
    public void enthrone(Vec3 at) {
        seat = at;
        entityData.set(SEATED, true);
        entityData.set(PHASE, 1);
        sit();
    }

    private void sit() {
        noPhysics = false;
        setDeltaMovement(Vec3.ZERO);
        if (position().distanceToSqr(seat) > 1e-4) setPos(seat);
        turn(0);
        setXRot(0);
    }

    private void turn(float yaw) {
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    /** His eyes open. For five seconds nothing can touch him. */
    public void rise(@Nullable LivingEntity foe) {
        entityData.set(SEATED, false);
        awake = true;
        transition = WAKING;
        lonely = 0;
        if (foe != null) setTarget(foe);
        // whatever the last fight broke is put back first
        if (level() instanceof ServerLevel level) {
            say("wake");
            broadcast(level, true);
        }
        pose("qing_rise", false, WAKING);
    }

    // ---- being struck ----

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return super.hurt(source, amount);
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // the void below cannot take him; a command can
            if (source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)) return false;
            slaying = true;
            return super.hurt(source, amount);
        }
        if (seated()) {
            if (source.getEntity() instanceof Player player && prey(player)) rise(player);
            return false;
        }
        if (transition > 0 || !awake) return false;
        return super.hurt(source, opening > 0 ? amount * 1.5f : amount);
    }

    /** No single blow carries him past the end of a phase. */
    @Override
    public void setHealth(float health) {
        if (awake && !slaying && entityData != null && !level().isClientSide) health = Math.max(health, floor());
        super.setHealth(health);
    }

    private float floor() {
        return phase() == 1 ? getMaxHealth() * SECOND : phase() == 2 ? getMaxHealth() * THIRD : 0;
    }

    @Override
    public boolean addEffect(MobEffectInstance effect, @Nullable net.minecraft.world.entity.Entity from) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    // ---- the tick ----

    private static boolean prey(Player player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    private List<ServerPlayer> foes(double reach) {
        if (!(level() instanceof ServerLevel level)) return List.of();
        return level.players().stream().filter(p -> prey(p) && p.distanceToSqr(this) < reach * reach).toList();
    }

    @Override
    protected void customServerAiStep() {
        ServerLevel level = (ServerLevel) level();
        if (seat == Vec3.ZERO) seat = position();
        MirrorSanctuaryReset land = MirrorSanctuaryReset.of(level);
        if (level.dimension() == BrightColdDimension.LEVEL && tickCount % 40 == 20 && !land.keeps(this)) {
            // another was seated while this one slept in an unloaded chunk
            discard();
            return;
        }
        if (seated()) {
            watch(level);
            return;
        }
        spells.removeIf(spell -> !spell.tick());
        land.work(level, this);
        if (tickCount % 10 == 0) broadcast(level, true);
        updateBar(level);
        if (transition > 0) {
            transitionStep(level);
            return;
        }
        if (phase() < 3 && getHealth() <= floor() + 0.01f) {
            nextPhase();
            return;
        }
        LivingEntity target = mark();
        if (target == null) {
            goal = null;
            setDeltaMovement(getDeltaMovement().scale(0.8));
            if (++lonely > 160) reset();
            return;
        }
        lonely = 0;
        if (phase() == 1 && tickCount % 5 == 0) catchFallers();
        fight(target);
    }

    /** Waits. A foot on the mirror is warned; a foot in the pavilion wakes him. */
    private void watch(ServerLevel level) {
        sit();
        if (tickCount % 5 != 0) return;
        double isle = level.dimension() == BrightColdDimension.LEVEL ? MirrorSanctuaryReset.home().radius() : 16;
        for (ServerPlayer player : foes(isle + 6)) {
            double away = Math.hypot(player.getX() - getX(), player.getZ() - getZ());
            if (Math.abs(player.getY() - getY()) > 12) continue;
            if (away < 5.5) {
                rise(player);
                return;
            }
            if (away < isle && warned.add(player.getUUID())) {
                player.displayClientMessage(Component.translatable("qing.immortalpath.trespass").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC), false);
            }
        }
    }

    @Nullable
    private LivingEntity mark() {
        LivingEntity target = getTarget();
        if (target != null && target.isAlive() && target.level() == level() && target.distanceToSqr(this) < SEEN * SEEN
                && (!(target instanceof Player player) || prey(player)) && tickCount % 200 != 0) return target;
        LivingEntity best = null;
        for (ServerPlayer foe : foes(SEEN)) if (best == null || foe.distanceToSqr(this) < best.distanceToSqr(this)) best = foe;
        if (best == null && target != null && !(target instanceof Player) && target.isAlive()) best = target;
        setTarget(best);
        return best;
    }

    /** Over the sanctuary nobody falls out of the fight: the mirror throws them back up, hurt. */
    private void catchFallers() {
        for (ServerPlayer foe : foes(200)) {
            if (foe.getY() > seat.y - 22 || foe.onGround()) continue;
            double a = random.nextDouble() * Math.PI * 2;
            foe.teleportTo(seat.x + Math.cos(a) * 8, seat.y + 0.5, seat.z + Math.sin(a) * 8);
            foe.setDeltaMovement(Vec3.ZERO);
            foe.hurtMarked = true;
            foe.fallDistance = 0;
            foe.hurt(damageSources().magic(), 6);
            foe.displayClientMessage(Component.translatable("qing.immortalpath.returned").withStyle(ChatFormatting.AQUA), true);
        }
    }

    private void fight(LivingEntity target) {
        face(target);
        if (opening > 0) {
            // the madness comes up in him: he sinks to within reach, holding his head
            opening--;
            Vec3 beside = target.position().add(position().subtract(target.position()).multiply(1, 0, 1).normalize().scale(2.6));
            glide(within(beside.add(0, 0.3, 0)), 1.1);
            return;
        }
        if (busy > 0) {
            busy--;
            if (goal != null) glide(goal, 1.5);
            else hover(target);
            if (busy == 0) finished();
            return;
        }
        hover(target);
        if (rest > 0) {
            rest--;
            return;
        }
        double far = distanceTo(target);
        // whoever runs is run down
        if (phase() > 1 && far > 60) begin(Spell.PURSUIT, target);
        else begin(next(target), target);
    }

    private Spell last = Spell.SLASH;

    private void finished() {
        goal = null;
        if (!last.major()) {
            rest = phase() == 3 ? 6 : 14;
        } else if (last == Spell.CLEAR_SKIES) {
            rest = 2;
        } else {
            opening = phase() == 3 ? 44 : 56;
            pose("qing_madness", false, opening);
            say("madness_" + random.nextInt(3));
        }
    }

    private Spell next(LivingEntity target) {
        // between two great arts, the sword
        if (light > 0) {
            light--;
            return phase() > 1 && random.nextInt(3) == 0 ? Spell.PURSUIT : Spell.SLASH;
        }
        light = phase() == 3 ? 1 : 2;
        if (deck.isEmpty()) {
            List<Spell> cards = new ArrayList<>(switch (phase()) {
                case 1 -> List.of(Spell.WIND, Spell.RAIN, Spell.ARSENAL);
                case 2 -> List.of(Spell.COLLAPSE, Spell.MOON, Spell.CONFINEMENT, Spell.MONOLITHS);
                default -> List.of(Spell.NETHER, Spell.ICE_SEAL, Spell.EXTINCTION, Spell.MONOLITHS);
            });
            Collections.shuffle(cards, new java.util.Random(random.nextLong()));
            deck.addAll(cards);
        }
        Spell spell = deck.poll();
        // there has to be land to bring down
        if (spell == Spell.COLLAPSE && MirrorSanctuaryReset.ground((ServerLevel) level(), target.position(), 40) == null) spell = Spell.MONOLITHS;
        return spell;
    }

    /** Begins a spell at this foe, with its warning. */
    public CelestialSpells.Working begin(Spell spell, LivingEntity target) {
        ServerLevel level = (ServerLevel) level();
        Vec3 there = target.position(), way = there.subtract(position()).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : way.normalize();
        Vec3 at = position();
        float size = 1;
        goal = null;
        switch (spell) {
            case WIND -> {
                at = phase() == 1 ? new Vec3(seat.x, there.y, seat.z) : there;
                size = 80;
                busy = 90;
            }
            case RAIN -> {
                at = there;
                size = 60;
                busy = 90;
            }
            case ARSENAL -> {
                at = there;
                size = 45;
                busy = 150;
            }
            case COLLAPSE -> {
                BlockPos ground = MirrorSanctuaryReset.ground(level, there, 40);
                at = ground == null ? there : Vec3.atBottomCenterOf(ground.above());
                goal = at;
                busy = 84;
            }
            case MOON -> {
                at = there;
                size = 75;
                busy = 100;
            }
            case CONFINEMENT -> busy = 74;
            case MONOLITHS -> {
                size = 3 + random.nextInt(3);
                busy = spell.wind + 20 + (int) size * CelestialSpells.THROW_EVERY;
            }
            case CLEAR_SKIES -> {
                goal = within(position().add(0, 14, 0));
                busy = 60;
            }
            case NETHER -> {
                at = there.add(way.scale(18));
                goal = within(at.add(way.scale(CelestialSpells.RIVER + 8)).add(0, 8, 0));
                busy = 120;
            }
            case ICE_SEAL -> {
                at = within(there.subtract(way.scale(14)));
                goal = at;
                size = 80;
                busy = 116;
            }
            case EXTINCTION -> {
                at = there;
                size = 25;
                goal = within(there.add(0, 70, 0));
                busy = 96;
            }
            case SLASH -> busy = 54;
            case PURSUIT -> busy = 40;
        }
        last = spell;
        var working = new CelestialSpells.Working(level, this, new Cast(getId(), spell.ordinal(), at, way, size, random.nextInt(1 << 20)), false, anywhere);
        spells.add(working);
        String name = "qing_" + spell.name().toLowerCase(java.util.Locale.ROOT);
        pose(name, false, spell.wind);
        striking = level.getGameTime() + spell.wind;
        strikes = name;
        if (spell.major() && spell != Spell.CLEAR_SKIES || spell == Spell.CLEAR_SKIES && phase() == 3) say(spell.name().toLowerCase(java.util.Locale.ROOT));
        if (spell != Spell.CLEAR_SKIES) Intent.warn(this, target, false, 16);
        if (spell == Spell.PURSUIT) dash = within(target.position().add(way.scale(20)));
        return working;
    }

    private long striking = -1;
    private String strikes = "";
    @Nullable
    private Vec3 dash;

    private void hover(LivingEntity target) {
        if (dash != null && last == Spell.PURSUIT && busy > 0) {
            // carried along the line he has drawn
            if (busy <= 40 - Spell.PURSUIT.wind) glide(dash, 7);
            else setDeltaMovement(getDeltaMovement().scale(0.6));
            return;
        }
        dash = null;
        around += 0.012;
        boolean low = phase() == 1;
        double far = low ? 10 : 22;
        Vec3 to = target.position().add(Math.cos(around) * far, low ? 2 + Math.sin(around * 5) : 9, Math.sin(around) * far);
        double distance = distanceTo(target);
        glide(within(to), distance > 60 ? 2.6 : low ? 0.45 : 0.8);
    }

    /** Where he may be: near the sanctuary at first, afterwards anywhere in the high sky, but never out of the storm's reach. */
    Vec3 within(Vec3 to) {
        Vec3 out = to.subtract(seat).multiply(1, 0, 1);
        double most = phase() == 1 ? 30 : TETHER;
        if (out.length() > most) out = out.normalize().scale(most);
        double y = phase() == 1 ? Mth.clamp(to.y, seat.y + 0.6, seat.y + 24) : altitude(to.y);
        return new Vec3(seat.x + out.x, y, seat.z + out.z);
    }

    static double altitude(double y) {
        return Mth.clamp(y, LOW, HIGH);
    }

    private void glide(Vec3 to, double speed) {
        noPhysics = true;
        Vec3 way = to.subtract(position());
        double length = way.length();
        Vec3 wanted = length < 0.05 ? Vec3.ZERO : way.scale(Math.min(speed, length * 0.35) / length);
        setDeltaMovement(getDeltaMovement().lerp(wanted, speed > 3 ? 0.7 : 0.25));
    }

    /** He is not walked by the ground or slowed by the air: he goes where he means to. */
    @Override
    public void travel(Vec3 input) {
        if (isControlledByLocalInstance()) {
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            fallDistance = 0;
        }
        calculateEntityAnimation(false);
    }

    private void face(LivingEntity target) {
        Vec3 to = target.getEyePosition().subtract(getEyePosition());
        if (to.horizontalDistanceSqr() < 0.01) return;
        turn((float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90));
        setXRot((float) Mth.clamp(-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -60, 60));
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && striking >= 0 && level().getGameTime() >= striking) {
            striking = -1;
            pose(strikes, true, 24);
        }
    }

    // ---- from one life to the next ----

    /** The seals of this phase are spent. */
    public void nextPhase() {
        quiet();
        int next = phase() + 1;
        entityData.set(PHASE, next);
        transition = next == 2 ? ASCENT : MADNESS;
        opening = busy = rest = 0;
        deck.clear();
        say("phase_" + next);
        pose(next == 2 ? "qing_ascend" : "qing_unsealed", false, transition);
        ImmortalSounds.QING_SEALS.play(this);
        if (level() instanceof ServerLevel level) broadcast(level, true);
    }

    private void transitionStep(ServerLevel level) {
        transition--;
        LivingEntity target = mark();
        if (target != null) face(target);
        if (phase() == 1) {
            // off the floor, a hand's breadth at a time
            glide(seat.add(0, 1.8 * (1 - transition / (double) WAKING), 0), 0.12);
            if (transition == 45) {
                ImmortalSounds.QING_SEALS.play(this);
                say("wake_2");
            }
        } else {
            glide(within(new Vec3(getX(), Math.max(getY(), LOW + 6) + 2, getZ())), 0.9);
        }
        if (transition > 0) return;
        rest = 8;
        light = 0;
        if (phase() == 3 && target != null) {
            begin(Spell.CLEAR_SKIES, target);
        }
    }

    /** Everything he had in the air stops. */
    private void quiet() {
        ImmortalSounds.hush(this);
        spells.clear();
        striking = -1;
        dash = null;
        if (!(level() instanceof ServerLevel level)) return;
        CelestialSpells.send(level, position(), new CelestialSpells.Quiet(getId()));
        for (ServerPlayer player : level.players()) CelestialSpells.free(player);
    }

    /** Nobody is left to fight: he goes back to his seat, and the land is put back round him. */
    void reset() {
        quiet();
        awake = false;
        transition = opening = busy = rest = lonely = 0;
        deck.clear();
        warned.clear();
        setTarget(null);
        Choreo.send(this, Choreo.END, 1);
        entityData.set(PHASE, 1);
        super.setHealth(getMaxHealth());
        bar.removeAllPlayers();
        if (level() instanceof ServerLevel level) {
            broadcast(level, false);
            MirrorSanctuaryReset.of(level).mend();
        }
        enthrone(seat);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level && !dead) {
            quiet();
            say("defeat");
            pose("qing_fall", false, FALL);
            bar.removeAllPlayers();
            broadcast(level, false);
            MirrorSanctuaryReset land = MirrorSanctuaryReset.of(level);
            if (level.dimension() == BrightColdDimension.LEVEL) land.beaten(level);
            else land.mend();
        }
        super.die(source);
    }

    /** The seals close over him one last time, and he goes out like a lamp. */
    @Override
    protected void tickDeath() {
        deathTime++;
        setDeltaMovement(0, 0.02, 0);
        if (deathTime >= FALL && !level().isClientSide && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        List<ServerPlayer> victors = new ArrayList<>(foes(SEEN));
        if (victors.isEmpty() && source.getEntity() instanceof ServerPlayer player) victors.add(player);
        for (int i = 0; i < victors.size(); i++) {
            ServerPlayer victor = victors.get(i);
            // there may be nothing under any of them: it comes to their hands and hangs there
            leave(level, victor, new ItemStack(SCROLL.get()));
            leave(level, victor, new ItemStack(LoreSites.REMNANTS.get(StoryArc.Entry.CELESTIAL_MADNESS).get()));
            if (i == 0) leave(level, victor, new ItemStack(Arsenal.GLACIAL_SWORD.get()));
            Cultivation.addTraining(victor, 3000);
            Progression.insight(victor, 60);
            victor.displayClientMessage(Component.translatable("qing.immortalpath.enlightened").withStyle(ChatFormatting.GOLD), false);
        }
    }

    private static void leave(ServerLevel level, Player player, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, player.getX(), player.getY() + 0.8, player.getZ(), stack);
        item.setDeltaMovement(Vec3.ZERO);
        item.setNoGravity(true);
        item.setUnlimitedLifetime();
        item.setGlowingTag(true);
        level.addFreshEntity(item);
    }

    // ---- telling the players ----

    private void say(String line) {
        if (!(level() instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) < SEEN * SEEN && player.connection != null && player.connection.hasChannel(State.TYPE)) {
                player.displayClientMessage(Component.translatable("qing.immortalpath." + line), false);
            }
        }
    }

    private void updateBar(ServerLevel level) {
        if (tickCount % 5 != 0) return;
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        for (ServerPlayer player : level.players()) {
            if (awake && isAlive() && player.distanceToSqr(this) < SEEN * SEEN) bar.addPlayer(player);
            else bar.removePlayer(player);
        }
    }

    private void broadcast(ServerLevel level, boolean fighting) {
        CelestialSpells.send(level, position(), new State(getId(), phase(), seals(), transition, fighting, opening > 0, position()));
    }

    private void pose(String move, boolean strike, int ticks) {
        Choreo.send(this, new Choreo.Cue(getId(), strike ? Choreo.POSE : Choreo.GATHER, move, 0, ticks, (byte) 0, 0, 0, 0,
                false, position(), getLookAngle(), List.of()));
    }

    /** How he stands. Said again every half second, so that whoever comes late sees it too. */
    public record State(int boss, int phase, int seals, int transition, boolean fighting, boolean open, Vec3 at) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "qing_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeVarInt(s.boss);
            buf.writeByte(s.phase);
            buf.writeByte(s.seals);
            buf.writeVarInt(s.transition);
            buf.writeBoolean(s.fighting);
            buf.writeBoolean(s.open);
            buf.writeVec3(s.at);
        }, buf -> new State(buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(), buf.readVec3()));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(State.TYPE, State.CODEC, (payload, context) -> NirvanaBossClient.accept(payload));
    }

    // ---- saving ----

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("seat_x", seat.x);
        tag.putDouble("seat_y", seat.y);
        tag.putDouble("seat_z", seat.z);
    }

    /** A fight does not outlast the world being closed: he is found sitting again. */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("seat_x")) enthrone(new Vec3(tag.getDouble("seat_x"), tag.getDouble("seat_y"), tag.getDouble("seat_z")));
        awake = false;
        super.setHealth(getMaxHealth());
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel level && awake && !isRemoved()) {
            quiet();
            broadcast(level, false);
            MirrorSanctuaryReset.of(level).mend();
        }
        bar.removeAllPlayers();
        super.remove(reason);
    }
}

package com.immortalpath;

import com.immortalpath.BrightColdFactions.Tribe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * The people of the three tribes. One body serves all of them: its race gives its shape and its tribe, its role what it
 * does. The Four-Axis Inspectors and the alliance champion are entity types of their own so that they can carry move
 * sets. None of them is saved; {@link BrightColdOutposts} brings them back to their posts.
 */
public class BrightColdFolk extends PathfinderMob implements Merchant {
    public enum Race {
        TALL_TREE(Tribe.HEAVEN, 1.3f), PAIRED_WINGS(Tribe.HEAVEN, 1f), HUMAN(Tribe.HEAVEN, 1f), ASURA(Tribe.HEAVEN, 1.15f),
        ROTTING_OWL(Tribe.HEAVEN, 1f), FUNGAL_BONE(Tribe.HEAVEN, 0.95f),
        DRAGON(Tribe.EARTH, 1.15f), PENG(Tribe.EARTH, 1.1f), PEACOCK(Tribe.EARTH, 1f), BLOOD_SHARK(Tribe.EARTH, 1.15f), INSECT(Tribe.EARTH, 0.85f),
        HEART(Tribe.HEART, 1f);

        public final Tribe tribe;
        public final float size;

        Race(Tribe tribe, float size) {
            this.tribe = tribe;
            this.size = size;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Role {
        GUARD, ELDER, SCOUT, RAIDER, INSPECTOR, CHAMPION, GUARDIAN, REFUGEE;

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Patrols out to fight the other bloc. */
        boolean patrols() {
            return this == SCOUT || this == RAIDER;
        }

        /** Never draws a blade. */
        boolean peaceable() {
            return this == REFUGEE || this == GUARDIAN;
        }
    }

    /** Formation establishment is the floor here: a common guard already stands there. */
    private static final Threat.Entry COMMON = new Threat.Entry(RealmTier.FOUNDATION_ESTABLISHMENT, Threat.Rank.COMMON, 1.8, 1.6),
            ELDER = new Threat.Entry(RealmTier.CORE_FORMATION, Threat.Rank.COMMON, 4, 1.8),
            INSPECTOR = new Threat.Entry(RealmTier.CORE_FORMATION, Threat.Rank.MINI_BOSS, 3, 1.7),
            CHAMPION = new Threat.Entry(RealmTier.CORE_FORMATION, Threat.Rank.MINI_BOSS, 4.5, 1.8),
            GUARDIAN = new Threat.Entry(RealmTier.ASCENDANT, Threat.Rank.COMMON, 10, 4);

    private static DeferredHolder<EntityType<?>, EntityType<BrightColdFolk>> type(String name) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.<BrightColdFolk>of(BrightColdFolk::new, MobCategory.CREATURE)
                .sized(0.6f, 1.95f).clientTrackingRange(10).noSave().build(name));
    }

    public static final DeferredHolder<EntityType<?>, EntityType<BrightColdFolk>> FOLK = type("bright_cold_folk"),
            INSPECTOR_TYPE = type("four_axis_inspector"), CHAMPION_TYPE = type("alliance_champion");

    private static final EntityDataAccessor<Integer> RACE = SynchedEntityData.defineId(BrightColdFolk.class, EntityDataSerializers.INT),
            ROLE = SynchedEntityData.defineId(BrightColdFolk.class, EntityDataSerializers.INT);

    @Nullable
    private Player customer;
    private MerchantOffers offers = new MerchantOffers();
    private boolean fed;
    /** Ticks left before a roving pair goes home; 0 for those with a post. */
    int roving;
    /** The post this one was raised at, or -1. */
    int site = -1;

    public BrightColdFolk(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            for (var type : List.of(FOLK, INSPECTOR_TYPE, CHAMPION_TYPE)) {
                event.put(type.get(), Mob.createMobAttributes()
                        .add(Attributes.MAX_HEALTH, 40).add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.ARMOR, 6)
                        .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 28).build());
            }
        });
    }

    /** Puts one of a tribe into the world; the type follows from the role. */
    @Nullable
    static BrightColdFolk spawn(ServerLevel level, BlockPos at, Race race, Role role) {
        var type = role == Role.INSPECTOR ? INSPECTOR_TYPE : role == Role.CHAMPION ? CHAMPION_TYPE : FOLK;
        BrightColdFolk folk = type.get().create(level);
        if (folk == null) return null;
        // the race and role must be set before it joins, for the threat table reads them then
        folk.become(race, role);
        folk.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        if (!role.patrols()) folk.restrictTo(at, role == Role.INSPECTOR ? 40 : 10);
        level.addFreshEntity(folk);
        return folk;
    }

    void become(Race race, Role role) {
        entityData.set(RACE, race.ordinal());
        entityData.set(ROLE, role.ordinal());
    }

    public Race race() {
        return Race.values()[Math.floorMod(entityData.get(RACE), Race.values().length)];
    }

    public Role role() {
        return Role.values()[Math.floorMod(entityData.get(ROLE), Role.values().length)];
    }

    public Tribe tribe() {
        return role() == Role.REFUGEE ? Tribe.HEART : race().tribe;
    }

    @Nullable
    Threat.Entry threat() {
        return switch (role()) {
            case GUARD, SCOUT, RAIDER -> COMMON;
            case ELDER -> ELDER;
            case INSPECTOR -> INSPECTOR;
            case CHAMPION -> CHAMPION;
            case GUARDIAN -> GUARDIAN;
            case REFUGEE -> null;
        };
    }

    @Override
    protected Component getTypeName() {
        if (role() == Role.GUARDIAN) return Component.translatable("entity.immortalpath.bright_cold_guardian");
        return Component.translatable("entity.immortalpath.tribe_title", Component.translatable("race.immortalpath." + race().key()),
                Component.translatable("tribe_role.immortalpath." + role().key()));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RACE, Race.HUMAN.ordinal());
        builder.define(ROLE, Role.GUARD.ordinal());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, false) {
            @Override
            public boolean canUse() {
                return !role().peaceable() && super.canUse();
            }
        });
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(5, new RoundsGoal());
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.5) {
            @Override
            public boolean canUse() {
                return (role() == Role.GUARD || role() == Role.REFUGEE || role().patrols()) && super.canUse();
            }
        });
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return !role().peaceable() && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                target -> target instanceof Player player && hates(player)));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, BrightColdFolk.class, 10, true, false,
                target -> target instanceof BrightColdFolk other && role().patrols() && other.role().patrols() && other.tribe() != tribe()));
    }

    /** Whether this one draws on the player unprovoked. */
    boolean hates(Player player) {
        return !role().peaceable() && role() != Role.CHAMPION && BrightColdFactions.hostile(player, tribe());
    }

    /** The inspectors walk the outer rim of the court, from one of the four axes to the next. */
    private class RoundsGoal extends Goal {
        private int axis = random.nextInt(4);

        RoundsGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return role() == Role.INSPECTOR && getTarget() == null && getNavigation().isDone() && random.nextInt(30) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return getTarget() == null && !getNavigation().isDone();
        }

        @Override
        public void start() {
            axis = (axis + 1) % 4;
            BlockPos at = BrightColdOutposts.axis(axis);
            getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.6);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        if (customer != null && customer.distanceToSqr(this) > 64) {
            Player buyer = customer;
            customer = null;
            buyer.closeContainer();
        }
        // a toll paid or a border crossed ends the chase, unless blows have been traded
        if (tickCount % 20 == 0 && role() != Role.CHAMPION && getTarget() instanceof Player player && getLastHurtByMob() != player && !hates(player)) {
            setTarget(null);
        }
        if (roving > 0 && --roving == 0) discard();
        if (role() == Role.GUARDIAN && level() instanceof ServerLevel server && tickCount % 5 == 0) {
            // Illusory Yin turning to Corporeal Yang: a dark and a light that circle one another
            double a = tickCount * 0.08;
            server.sendParticles(ParticleTypes.END_ROD, getX() + Math.cos(a) * 1.3, getY() + 1.2, getZ() + Math.sin(a) * 1.3, 1, 0, 0, 0, 0);
            server.sendParticles(ParticleTypes.SQUID_INK, getX() - Math.cos(a) * 1.3, getY() + 1.2, getZ() - Math.sin(a) * 1.3, 1, 0, 0, 0, 0);
        }
    }

    /** The guardian of the realm is beyond anything that can be brought against them here. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (role() == Role.GUARDIAN && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() instanceof Player player && !level().isClientSide) {
                say(player, "guardian_warns");
                player.knockback(1.6, getX() - player.getX(), getZ() - player.getZ());
                player.hurtMarked = true;
            }
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        BrightColdOutposts.fell(this);
        if (!(source.getEntity() instanceof Player player)) return;
        switch (role()) {
            case CHAMPION -> {
                Cultivation.of(player).tribes.champion = true;
                BrightColdFactions.change(player, Tribe.EARTH, 250);
                say(player, "champion_falls");
            }
            case REFUGEE -> {
                BrightColdFactions.change(player, Tribe.HEART, -150);
                Karma.shift(player, -100);
            }
            default -> BrightColdFactions.slew(player, tribe());
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (role() == Role.REFUGEE) return;
        boolean great = role() == Role.INSPECTOR || role() == Role.CHAMPION || role() == Role.ELDER;
        // what falls in a skirmish can be picked off the field, whoever struck
        if (great || random.nextFloat() < 0.5f) {
            var prize = switch (tribe()) {
                case HEAVEN -> BrightColdFactions.CELESTIAL_JADE.get();
                case EARTH -> BrightColdFactions.TRUE_DRAGON_BLOOD.get();
                case HEART -> BrightColdFactions.HEART_GLASS.get();
            };
            spawnAtLocation(new ItemStack(prize, role() == Role.CHAMPION ? 4 : great ? 2 : 1));
        }
        if (great && recentlyHit) spawnAtLocation(new ItemStack(SectReputation.SPIRIT_STONE.get(), 6 + random.nextInt(5)));
    }

    // ---- talking ----

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive()) return InteractionResult.PASS;
        // an inspector will take the toll even with a blade drawn
        if (getTarget() == player && role() != Role.INSPECTOR) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        ItemStack held = player.getItemInHand(hand);
        switch (role()) {
            case GUARDIAN -> say(player, "guardian_speaks");
            case INSPECTOR -> inspector(player);
            case ELDER -> elder(player, held);
            case CHAMPION -> {
                say(player, "champion_accepts");
                if (!player.isCreative()) setTarget(player);
            }
            case REFUGEE -> refugee(player, held);
            case GUARD, SCOUT, RAIDER -> say(player, "greet_" + tribe().name().toLowerCase(Locale.ROOT));
        }
        return InteractionResult.CONSUME;
    }

    private void inspector(Player player) {
        var state = Cultivation.of(player).tribes;
        if (state.inspection == BrightColdFactions.WARNED || state.inspection == BrightColdFactions.HUNTED) {
            if (BrightColdFactions.payToll(player)) setTarget(null);
            return;
        }
        if (state.inspection == BrightColdFactions.PASSED) say(player, "inspector_passed");
        else BrightColdFactions.inspect(player);
    }

    private void elder(Player player, ItemStack held) {
        Tribe tribe = tribe();
        Cultivation c = Cultivation.of(player);
        if (BrightColdFactions.hostile(player, tribe)) {
            say(player, "elder_refuses_tribe");
            return;
        }
        if (held.is(BrightColdFactions.tribute(tribe))) {
            held.consume(1, player);
            BrightColdFactions.change(player, tribe, 25);
            say(player, "tribute_" + tribe.name().toLowerCase(Locale.ROOT));
            return;
        }
        if (tribe == Tribe.HEART) say(player, reading(c));
        if (tribe == Tribe.EARTH) {
            if (!BrightColdFactions.respected(c)) {
                say(player, "earth_mocks");
                return;
            }
            if (player.isShiftKeyDown() && BrightColdFactions.reforge(player, held)) {
                say(player, "vein_forged");
                playSound(SoundEvents.ANVIL_USE);
                return;
            }
        }
        trade(player);
    }

    /** What a Heart elder reads in the colours about a visitor: intent first, titles never. */
    static String reading(Cultivation c) {
        if (c.banner.demon >= 50) return "read_shadow";
        if (Karma.demonic(c)) return "read_blood";
        if (Karma.righteous(c)) return "read_white";
        var path = DaoPath.of(c);
        return path == null ? "read_plain" : "read_" + path.name().toLowerCase(Locale.ROOT);
    }

    private void refugee(Player player, ItemStack held) {
        if (!fed && held.has(DataComponents.FOOD)) {
            held.consume(1, player);
            fed = true;
            BrightColdFactions.change(player, Tribe.HEART, 15);
            say(player, "refugee_thanks");
        } else {
            say(player, fed ? "refugee_rests" : "refugee_asks");
        }
    }

    private void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("msg.immortalpath." + key), false);
    }

    private void trade(Player player) {
        if (customer != null && customer != player && customer.containerMenu != customer.inventoryMenu) return;
        offers = BrightColdFactions.offers(player, tribe());
        if (offers.isEmpty() || !(player instanceof ServerPlayer)) return;
        setTradingPlayer(player);
        openTradingScreen(player, getDisplayName(), 1);
    }

    // ---- merchant ----

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        customer = player;
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return customer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers list) {
        offers = list;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return roving > 0 && distance > 128 * 128;
    }
}

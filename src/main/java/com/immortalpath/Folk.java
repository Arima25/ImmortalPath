package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Optional;

/**
 * The people one can talk to: a compound's elder, and the wanderers of the road. All of them trade in spirit stones.
 * Right-click trades; sneaking asks for or reports an errand.
 */
public class Folk extends PathfinderMob implements Merchant {
    public enum Role { ELDER, ROGUE, INJURED, SCOUT }

    /** A wanderer stays this long, then moves on. */
    private static final int STAY = 20 * 60 * 15;

    private static final EntityDataAccessor<Integer> ROLE =
            SynchedEntityData.defineId(Folk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> SECT =
            SynchedEntityData.defineId(Folk.class, EntityDataSerializers.STRING);

    @Nullable
    private Player customer;
    private MerchantOffers offers = new MerchantOffers();

    public Folk(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    static Folk spawn(ServerLevel level, BlockPos at, Role role, String sect) {
        Folk folk = Wanderers.FOLK.get().create(level);
        if (folk == null) return null;
        folk.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        folk.become(role, sect);
        level.addFreshEntity(folk);
        return folk;
    }

    void become(Role role, String sect) {
        entityData.set(ROLE, role.ordinal());
        entityData.set(SECT, sect);
        Component name = role == Role.ELDER
                ? Component.translatable("entity.immortalpath.folk_elder", SectReputation.name(sect))
                : role == Role.INJURED ? Component.translatable("entity.immortalpath.folk_injured", SectReputation.name(sect))
                : Component.translatable("entity.immortalpath.folk_" + role.name().toLowerCase(Locale.ROOT));
        setCustomName(name);
        if (role == Role.INJURED) setHealth(6);
    }

    public Role role() {
        return Role.values()[Math.floorMod(entityData.get(ROLE), Role.values().length)];
    }

    public String sect() {
        return entityData.get(SECT);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE, 0);
        builder.define(SECT, "cinder");
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, false));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.5) {
            @Override
            public boolean canUse() {
                return role() != Role.INJURED && customer == null && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return role() != Role.INJURED && super.canUse();
            }
        });
        // the demonic know a righteous face, and do not wait to be struck
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                target -> role() == Role.SCOUT && target instanceof Player p && Karma.righteous(Cultivation.of(p))));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // the trade window has no reach of its own here, so it is shut when the buyer walks off
        if (!level().isClientSide && customer != null && customer.distanceToSqr(this) > 64) {
            Player buyer = customer;
            customer = null;
            buyer.closeContainer();
        }
        if (role() != Role.INJURED) return;
        getNavigation().stop();
        if (level() instanceof ServerLevel server && tickCount % 4 == 0) {
            // the little fire they could manage
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,
                    getX() + 1.2, getY() + 0.1, getZ(), 2, 0.1, 0.05, 0.1, 0);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    getX() + 1.2, getY() + 0.4, getZ(), 0, 0, 1, 0, 0.04);
        }
    }

    // ---- talking ----

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive() || getTarget() == player) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        ItemStack held = player.getItemInHand(hand);
        switch (role()) {
            case ELDER -> elder(player, held);
            case INJURED -> Wanderers.tend(player, this, held);
            case ROGUE -> {
                if (player.isShiftKeyDown()) Wanderers.errand(player, "");
                else trade(player);
            }
            case SCOUT -> {
                if (Karma.righteous(Cultivation.of(player))) say(player, "scout_refuses");
                else trade(player);
            }
        }
        return InteractionResult.CONSUME;
    }

    private void elder(Player player, ItemStack held) {
        Cultivation c = Cultivation.of(player);
        if (SectReputation.hostile(player, sect())) {
            say(player, "elder_refuses");
        } else if (held.is(SectReputation.SECT_TOKEN.get())) {
            if (player.isShiftKeyDown() && c.social.sect.equals(sect())) SectReputation.askToRenounce(player);
            else if (SectReputation.pledge(player, sect())) held.consume(1, player);
        } else if (player.isShiftKeyDown()) {
            Wanderers.errand(player, sect());
        } else {
            trade(player);
        }
    }

    private void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("msg.immortalpath." + key), false);
    }

    private void trade(Player player) {
        if (customer != null && customer != player && customer.containerMenu != customer.inventoryMenu) return;
        offers = offers(player);
        if (!(player instanceof ServerPlayer)) return;
        setTradingPlayer(player);
        openTradingScreen(player, getDisplayName(), 1);
    }

    private static void sell(MerchantOffers list, int stones, ItemLike item, int count) {
        list.add(new MerchantOffer(new ItemCost(SectReputation.SPIRIT_STONE.get(), stones), new ItemStack(item, count), 16, 0, 0));
    }

    private static void buy(MerchantOffers list, ItemLike item, int count, int stones) {
        list.add(new MerchantOffer(new ItemCost(item, count),
                new ItemStack(SectReputation.SPIRIT_STONE.get(), stones), 16, 0, 0));
    }

    /** What this one will trade with this customer. */
    MerchantOffers offers(Player player) {
        Cultivation c = Cultivation.of(player);
        MerchantOffers list = new MerchantOffers();
        switch (role()) {
            case ELDER -> {
                String sect = sect();
                SectReputation.Rank rank = SectReputation.rank(c, sect);
                int alignment = SectReputation.alignment(sect);
                // a sect trusts its own kind of heart
                boolean kindred = alignment > 0 && Karma.righteous(c) || alignment < 0 && Karma.demonic(c);
                int price = kindred ? 5 : alignment > 0 && Karma.demonic(c) ? 12 : 8;
                sell(list, price, SectReputation.SECT_TOKEN.get(), 1);
                // the other way in: bring herbs
                list.add(new MerchantOffer(new ItemCost(Wild.DEW_GRASS.get(), kindred ? 2 : 3),
                        new ItemStack(SectReputation.SECT_TOKEN.get()), 1, 0, 0));
                sell(list, 1, Wild.DEW_GRASS.get(), 1);
                sell(list, 2, Wild.VENOM_LILY.get(), 1);
                sell(list, 4, Wild.MENDING_PILL.get(), 1);
                sell(list, 4, Wild.ANTIDOTE_PILL.get(), 1);
                sell(list, 6, Wild.QI_PILL.get(), 1);
                sell(list, 12, HeartDemon.CLEAR_HEART_PILL.get(), 1);
                if (rank.ordinal() >= SectReputation.Rank.OUTER.ordinal()) {
                    sell(list, 10, SectContent.manual(Skills.Skill.REED_STEP), 1);
                    sell(list, 14, SectContent.manual(Skills.Skill.QUARRY_PALM), 1);
                    sell(list, 14, SectContent.manual(Skills.Skill.OXHIDE_BREATH), 1);
                }
                if (rank.ordinal() >= SectReputation.Rank.INNER.ordinal() && c.social.sect.equals(sect)) {
                    for (SectCourt.Kind kind : SectCourt.Kind.values()) {
                        if (kind.sect.equals(sect)) sell(list, 24, kind.invitation(), 1);
                    }
                }
                buy(list, Wild.DEW_GRASS.get(), 3, 1);
                buy(list, Wild.BEAST_CORE.get(), 1, 3);
            }
            case ROGUE -> {
                sell(list, 1, Wild.DEW_GRASS.get(), 1);
                sell(list, 2, Wanderers.BANDAGE.get(), 2);
                sell(list, 3, Wanderers.STAMINA_PILL.get(), 1);
                sell(list, 5, Wanderers.RUMOR_SCROLL.get(), 1);
                buy(list, Wild.DEW_GRASS.get(), 3, 1);
                buy(list, Wild.BEAST_CORE.get(), 1, 3);
                buy(list, net.minecraft.world.item.Items.IRON_INGOT, 3, 2);
            }
            case SCOUT -> {
                sell(list, 2, Wild.VENOM_LILY.get(), 1);
                sell(list, 3, Wild.VENOM_SAC.get(), 1);
                sell(list, 8, Wanderers.BLOOD_PILL.get(), 1);
                sell(list, 5, Wanderers.RUMOR_SCROLL.get(), 1);
                buy(list, Wild.VENOM_SAC.get(), 1, 2);
            }
            case INJURED -> {}
        }
        return list;
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        customer = player;
    }

    @Override
    @Nullable
    public Player getTradingPlayer() {
        return customer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers shown) {
        offers = shown;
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

    // ---- coming and going ----

    @Override
    public boolean removeWhenFarAway(double distance) {
        return role() != Role.ELDER && distance > 96 * 96;
    }

    @Override
    public void checkDespawn() {
        if (role() != Role.ELDER && tickCount > STAY && level().getNearestPlayer(this, 48) == null) discard();
        else super.checkDespawn();
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (role() != Role.SCOUT) return;
        spawnAtLocation(new ItemStack(SectReputation.SPIRIT_STONE.get(), 3 + random.nextInt(4)));
        spawnAtLocation(new ItemStack(Wild.VENOM_SAC.get()));
        if (random.nextFloat() < 0.4f) spawnAtLocation(new ItemStack(Wanderers.BLOOD_PILL.get()));
        if (random.nextFloat() < 0.1f) spawnAtLocation(new ItemStack(HollowEdge.SHARD.get()));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("role", role().ordinal());
        tag.putString("sect", sect());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(ROLE, tag.getInt("role"));
        entityData.set(SECT, tag.getString("sect"));
    }
}

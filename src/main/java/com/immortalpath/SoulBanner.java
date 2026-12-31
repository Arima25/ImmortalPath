package com.immortalpath;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import java.util.List;
import java.util.UUID;

/**
 * The soul banner keeps the souls of what its bearer kills and sends them out again as allies.
 * Every soul taken and spent feeds a heart demon, which in the end walks out to claim its owner.
 */
public class SoulBanner {
    public static final int MAX_SOULS = 20;
    public static final int MAX_SHADES = 3;
    public static final int DEMON_LIMIT = 100;
    private static final int SHADE_LIFE = 20 * 60;

    public static final DeferredItem<BannerItem> BANNER = SectContent.ITEMS.register("soul_banner", BannerItem::new);
    /** What the banner is woven around; taken from someone who did the taker no wrong. */
    public static final DeferredItem<Item> SOUL = SectContent.ITEMS.registerSimpleItem("innocent_soul");
    /** Who carries such a soul; a tag, so that datapacks and other mods can add to it. */
    public static final TagKey<EntityType<?>> INNOCENTS = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "innocents"));
    public static final DeferredHolder<EntityType<?>, EntityType<Shade>> SOUL_SHADE = shade("soul_shade");
    public static final DeferredHolder<EntityType<?>, EntityType<Shade>> HEART_DEMON = shade("heart_demon");

    private static DeferredHolder<EntityType<?>, EntityType<Shade>> shade(String name) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(Shade::new, MobCategory.MISC)
                .sized(0.6f, 1.95f).clientTrackingRange(8).build(name));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            for (var type : List.of(SOUL_SHADE, HEART_DEMON)) {
                event.put(type.get(), PathfinderMob.createMobAttributes()
                        .add(Attributes.MAX_HEALTH, 20)
                        .add(Attributes.ATTACK_DAMAGE, 4)
                        .add(Attributes.MOVEMENT_SPEED, 0.32)
                        .add(Attributes.FOLLOW_RANGE, 32)
                        .build());
            }
        });
    }

    private static boolean carriesBanner(Player player) {
        return player.getInventory().contains(stack -> stack.is(BANNER.get()));
    }

    /** An innocent a player kills leaves its soul behind; children never do. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(event.getSource().getEntity() instanceof Player) || dead.isBaby() || !dead.getType().is(INNOCENTS)) return;
        event.getDrops().add(new ItemEntity(dead.level(), dead.getX(), dead.getY() + 0.5, dead.getZ(),
                new ItemStack(SOUL.get())));
    }

    /** A kill by a banner bearer yields a soul; great creatures yield more. */
    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        LivingEntity dead = event.getEntity();
        if (dead instanceof Player || dead instanceof Shade || !carriesBanner(player)) return;
        Cultivation c = Cultivation.of(player);
        if (c.banner.souls >= MAX_SOULS) return;
        c.banner.souls = Math.min(MAX_SOULS, c.banner.souls + 1 + (int) dead.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH) / 40);
        feed(player, 2);
        Karma.shift(player, -4);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SCULK_SOUL, dead.getX(), dead.getY() + 1, dead.getZ(), 8, 0.2, 0.3, 0.2, 0.03);
        }
    }

    /** Raises the heart demon's hold, warns its owner, and lets it loose when full. */
    static void feed(Player player, int amount) {
        Cultivation c = Cultivation.of(player);
        int before = c.banner.demon;
        if (Karma.demonic(c)) amount = amount * 3 / 2; // a dark heart feeds it faster
        c.banner.demon = Math.min(DEMON_LIMIT, before + amount);
        if (c.banner.demon >= DEMON_LIMIT) {
            manifest(player);
        } else if (before < 75 && c.banner.demon >= 75) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.demon_close"), false);
        } else if (before < 50 && c.banner.demon >= 50) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.demon_stirs"), false);
        }
        Network.sync(player);
    }

    /** Meditation quiets the heart demon quickly; time alone does so very slowly. */
    static void calm(Player player, boolean meditating) {
        if (!meditating && player.level().dimension() == GhostBloodDimension.LEVEL) return;
        Cultivation c = Cultivation.of(player);
        int fade = meditating ? 2 : player.tickCount % 200 == 0 ? 1 : 0;
        c.banner.demon = Math.max(0, c.banner.demon - fade);
    }

    private static void manifest(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Shade demon = HEART_DEMON.get().spawn(level, player.blockPosition(), MobSpawnType.MOB_SUMMONED);
        if (demon == null) return;
        Cultivation c = Cultivation.of(player);
        demon.bind(player, 30 + c.rank() * 15, 4 + c.rank() * 2);
        demon.setCustomName(Component.translatable("entity.immortalpath.heart_demon"));
        demon.setTarget(player);
        c.banner.demon = DEMON_LIMIT / 2;
        player.displayClientMessage(Component.translatable("msg.immortalpath.demon_manifests"), false);
        level.playSound(null, demon.blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1f, 1.4f);
    }

    private static List<Shade> shadesOf(Player player) {
        return player.level().getEntitiesOfClass(Shade.class, player.getBoundingBox().inflate(64),
                s -> s.isAlive() && !s.isDemon() && player.getUUID().equals(s.owner));
    }

    /** Sends one soul out to fight. Returns null if none could be released. */
    public static Shade release(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        Cultivation c = Cultivation.of(player);
        String problem = c.banner.souls <= 0 ? "no_souls" : shadesOf(player).size() >= MAX_SHADES ? "too_many_shades" : null;
        if (problem != null) {
            player.displayClientMessage(Component.translatable("msg.immortalpath." + problem), true);
            return null;
        }
        Shade shade = SOUL_SHADE.get().spawn(level, player.blockPosition(), MobSpawnType.MOB_SUMMONED);
        if (shade == null) return null;
        shade.bind(player, 20 + c.rank() * 6, 4 + c.rank() * 1.5);
        c.banner.souls--;
        level.playSound(null, shade.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2f, 1.2f);
        feed(player, 5);
        return shade;
    }

    /** Right-click releases a soul; sneak and right-click calls them all back. */
    public static class BannerItem extends Item {
        public BannerItem() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                if (player.isShiftKeyDown()) {
                    recall(player);
                } else {
                    release(player);
                }
                player.getCooldowns().addCooldown(this, 20);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        /** Shades still standing return to the banner unspent. */
        public static void recall(Player player) {
            Cultivation c = Cultivation.of(player);
            for (Shade shade : shadesOf(player)) {
                c.banner.souls = Math.min(MAX_SOULS, c.banner.souls + 1);
                shade.discard();
            }
            Network.sync(player);
        }
    }

    /** A spirit bound to one player: a soul shade fights for them, a heart demon against them. */
    public static class Shade extends PathfinderMob {
        UUID owner;

        public Shade(EntityType<? extends PathfinderMob> type, Level level) {
            super(type, level);
        }

        boolean isDemon() {
            return getType() == HEART_DEMON.get();
        }

        void bind(Player player, double health, double damage) {
            owner = player.getUUID();
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
            getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
            setHealth((float) health);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        }

        @Override
        public void aiStep() {
            super.aiStep();
            if (level().isClientSide || tickCount % 10 != 0) return;
            Player master = owner == null ? null : level().getPlayerByUUID(owner);
            if (master == null || !master.isAlive() || !isDemon() && tickCount > SHADE_LIFE) {
                discard();
                return;
            }
            if (isDemon()) {
                setTarget(master);
                return;
            }
            if (distanceToSqr(master) > 24 * 24) teleportTo(master.getX(), master.getY(), master.getZ());
            if (getTarget() == null || !getTarget().isAlive()) setTarget(findFoe(master));
            if (getTarget() == null && distanceToSqr(master) > 16) getNavigation().moveTo(master, 1.1);
        }

        /** Whatever its master is fighting, or else the nearest monster. */
        private LivingEntity findFoe(Player master) {
            for (LivingEntity foe : new LivingEntity[]{master.getLastHurtMob(), master.getLastHurtByMob()}) {
                if (foe != null && foe.isAlive() && isFoe(master, foe) && foe.distanceToSqr(master) < 20 * 20) return foe;
            }
            return level().getEntitiesOfClass(LivingEntity.class, new AABB(master.blockPosition()).inflate(10),
                            e -> e instanceof Enemy && e.isAlive() && isFoe(master, e)
                                    // a court's household is no prey unless it is already an enemy
                                    && !(e instanceof SectContent.SectFighter f && SectReputation.resident(f)
                                            && !SectReputation.hostile(master, f.sect()))).stream()
                    .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        }

        private static boolean isFoe(Player master, LivingEntity other) {
            if (other instanceof Player || other instanceof Artifact.RemnantSpirit) return false;
            return !(other instanceof Shade shade) || shade.isDemon() || !master.getUUID().equals(shade.owner);
        }

        /** A shade cannot be harmed by its own master; a heart demon can. */
        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (!isDemon() && source.getEntity() instanceof Player player && player.getUUID().equals(owner)) return false;
            return super.hurt(source, amount);
        }

        @Override
        public void die(DamageSource source) {
            super.die(source);
            if (isDemon() && !level().isClientSide && source.getEntity() instanceof Player player
                    && player.getUUID().equals(owner)) {
                Cultivation.of(player).banner.demon = 0;
                Cultivation.addTraining(player, 50);
                player.displayClientMessage(Component.translatable("msg.immortalpath.demon_slain"), false);
                Network.sync(player);
            }
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        protected boolean shouldDropLoot() {
            return false;
        }

        @Override
        public boolean shouldDropExperience() {
            return false;
        }
    }
}

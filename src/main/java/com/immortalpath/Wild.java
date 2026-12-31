package com.immortalpath;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.function.Consumer;

/** The mortal world: spirit herbs, pills, poison, the spear and the beasts of the wilds. */
public class Wild {
    /** A dose that brings pill toxicity to this value backfires. */
    public static final int TOXICITY_LIMIT = 100;
    public static final int VENOM_STRIKES = 10;

    public static final DeferredBlock<FlowerBlock> DEW_GRASS = herb("dew_grass", MobEffects.REGENERATION);
    public static final DeferredBlock<FlowerBlock> VENOM_LILY = herb("venom_lily", MobEffects.POISON);

    public static final DeferredItem<Item> BEAST_CORE = SectContent.ITEMS.registerSimpleItem("beast_core");
    public static final DeferredItem<Item> VENOM_SAC = SectContent.ITEMS.registerSimpleItem("venom_sac");
    public static final DeferredItem<VenomItem> VENOM_PASTE = SectContent.ITEMS.register("venom_paste", VenomItem::new);
    public static final DeferredItem<SpearItem> IRON_SPEAR = SectContent.ITEMS.register("iron_spear", SpearItem::new);

    public static final DeferredItem<PillItem> QI_PILL = pill("qi_gathering_pill", 15,
            player -> {
                Cultivation c = Cultivation.of(player);
                c.energy = Math.min(c.maxEnergy(), c.energy + 60);
            });
    public static final DeferredItem<PillItem> MARROW_PILL = pill("marrow_washing_pill", 45,
            player -> {
                Cultivation.addTraining(player, 100);
                QiCondensation.clean(player, 25);
            });
    public static final DeferredItem<PillItem> MENDING_PILL = pill("mending_pill", 20, player -> player.heal(10));
    public static final DeferredItem<PillItem> ANTIDOTE_PILL = pill("antidote_pill", -50,
            player -> {
                player.removeEffect(MobEffects.POISON);
                QiCondensation.clean(player, 10);
            });

    public static final DeferredHolder<EntityType<?>, EntityType<Beast>> CINDER_BOAR = beast("cinder_boar", 1.1f, 1.1f);
    public static final DeferredHolder<EntityType<?>, EntityType<Beast>> MIRE_WIDOW = beast("mire_widow", 1.3f, 0.8f);
    public static final DeferredHolder<EntityType<?>, EntityType<Beast>> CRAG_APE = beast("crag_ape", 0.9f, 2.0f);

    static {
        SectContent.ITEMS.registerSimpleBlockItem(DEW_GRASS);
        SectContent.ITEMS.registerSimpleBlockItem(VENOM_LILY);
    }

    private static DeferredBlock<FlowerBlock> herb(String name, Holder<MobEffect> stewEffect) {
        return SectContent.BLOCKS.registerBlock(name, p -> new SpiritHerb(name, stewEffect, p),
                BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.GRASS)
                        .randomTicks().offsetType(BlockBehaviour.OffsetType.XZ).lightLevel(s -> 5));
    }

    private static DeferredItem<PillItem> pill(String name, int toxicity, Consumer<Player> effect) {
        return SectContent.ITEMS.register(name, () -> new PillItem(toxicity, effect));
    }

    private static DeferredHolder<EntityType<?>, EntityType<Beast>> beast(String name, float width, float height) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.of(Beast::new, MobCategory.MONSTER)
                .sized(width, height).clientTrackingRange(8).build(name));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            beastAttributes(event, CINDER_BOAR.get(), 30, 5, 0.3);
            beastAttributes(event, MIRE_WIDOW.get(), 18, 3, 0.32);
            beastAttributes(event, CRAG_APE.get(), 60, 8, 0.27);
        });
        modBus.addListener((RegisterSpawnPlacementsEvent event) -> {
            placement(event, CINDER_BOAR.get());
            placement(event, MIRE_WIDOW.get());
            placement(event, CRAG_APE.get());
        });
    }

    private static void beastAttributes(EntityAttributeCreationEvent event, EntityType<Beast> type,
                                        double health, double damage, double speed) {
        event.put(type, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.FOLLOW_RANGE, 20)
                .build());
    }

    private static void placement(RegisterSpawnPlacementsEvent event, EntityType<Beast> type) {
        event.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Monster::checkMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    /** One class for all three beasts; the entity type decides how it sounds and bites. */
    public static class Beast extends Monster {
        public Beast(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(3, new LeapAtTargetGoal(this, 0.35f));
            goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.1, false));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }

        @Override
        public boolean doHurtTarget(Entity target) {
            boolean hit = super.doHurtTarget(target);
            if (hit && getType() == MIRE_WIDOW.get() && target instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.POISON, 100), this);
            }
            return hit;
        }

        @Override
        protected SoundEvent getAmbientSound() {
            if (getType() == CINDER_BOAR.get()) return SoundEvents.PIG_AMBIENT;
            if (getType() == MIRE_WIDOW.get()) return SoundEvents.SPIDER_AMBIENT;
            return SoundEvents.RAVAGER_AMBIENT;
        }

        @Override
        protected SoundEvent getHurtSound(DamageSource source) {
            if (getType() == CINDER_BOAR.get()) return SoundEvents.PIG_HURT;
            if (getType() == MIRE_WIDOW.get()) return SoundEvents.SPIDER_HURT;
            return SoundEvents.RAVAGER_HURT;
        }
    }

    /** Longer reach than a sword, slower swing, no sweep. */
    public static class SpearItem extends SwordItem {
        public SpearItem() {
            super(Tiers.IRON, new Item.Properties().attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2.9f)
                    .withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE,
                            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "spear_reach"),
                                    1.5, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)));
        }

        @Override
        public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
            return ability == ItemAbilities.SWORD_DIG;
        }
    }

    /** Swallowed with a right click. Every pill leaves toxicity behind, except the antidote, which clears it. */
    public static class PillItem extends Item {
        private final int toxicity;
        private final Consumer<Player> effect;

        public PillItem(int toxicity, Consumer<Player> effect) {
            super(new Item.Properties().stacksTo(16));
            this.toxicity = toxicity;
            this.effect = effect;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                swallow(player, PillFurnace.pure(stack));
                stack.consume(1, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        /** Returns false if the dose backfired. */
        public boolean swallow(Player player) {
            return swallow(player, false);
        }

        /** A pure grade does its work twice over and its lasting gifts last half again, for one dose of toxin. */
        boolean swallow(Player player, boolean pure) {
            Cultivation c = Cultivation.of(player);
            boolean backfired = toxicity > 0 && c.toxicity + toxicity >= TOXICITY_LIMIT;
            c.toxicity = Math.max(0, Math.min(TOXICITY_LIMIT, c.toxicity + toxicity));
            if (backfired) {
                player.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 1));
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200));
                player.displayClientMessage(Component.translatable("msg.immortalpath.toxic"), false);
            } else if (pure) {
                var before = new java.util.HashMap<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, Integer>();
                player.getActiveEffects().forEach(e -> before.put(e.getEffect(), e.getDuration()));
                effect.accept(player);
                effect.accept(player);
                for (MobEffectInstance e : java.util.List.copyOf(player.getActiveEffects())) {
                    if (e.getDuration() > before.getOrDefault(e.getEffect(), 0)) {
                        player.addEffect(new MobEffectInstance(e.getEffect(), e.getDuration() * 3 / 2, e.getAmplifier(),
                                e.isAmbient(), e.isVisible(), e.showIcon()));
                    }
                }
            } else {
                effect.accept(player);
            }
            Network.sync(player);
            return !backfired;
        }
    }

    /** Coats your weapon and arrows: the next hits poison their target. */
    public static class VenomItem extends Item {
        public VenomItem() {
            super(new Item.Properties().stacksTo(16));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                Cultivation.of(player).venom = VENOM_STRIKES;
                player.displayClientMessage(Component.translatable("msg.immortalpath.venom_applied", VENOM_STRIKES), true);
                stack.consume(1, player);
                Network.sync(player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }
}

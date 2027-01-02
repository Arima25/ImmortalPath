package com.immortalpath;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Mortal herbs, the pills made of them, weapon oils and talismans. */
public class MortalWares {
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, ImmortalPath.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> BONE_REFINED = EFFECTS.register("bone_refined",
            () -> new Buff(0xC9B38C).addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE,
                    id("bone_refined"), 0.6, AttributeModifier.Operation.ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> EMBER_VEIN = EFFECTS.register("ember_vein",
            () -> new Buff(0xD2502C).addAttributeModifier(Attributes.ATTACK_DAMAGE,
                    id("ember_vein"), 1.5, AttributeModifier.Operation.ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> SWIFT_BREATH = EFFECTS.register("swift_breath",
            () -> new Buff(0x8FE0C0));
    public static final DeferredHolder<MobEffect, MobEffect> STEADY_HAND = EFFECTS.register("steady_hand",
            () -> new Buff(0x8A93A6));
    public static final DeferredHolder<MobEffect, MobEffect> LIGHTNING_WARD = EFFECTS.register("lightning_ward",
            () -> new Buff(0x9B7BE8));
    /** Given by the Concealment Talisman; see {@link Talismans}. */
    public static final DeferredHolder<MobEffect, MobEffect> CONCEALED = EFFECTS.register("concealed",
            () -> new Buff(0xE8F0F0));

    /** Wears down the posture of the bosses that have one. */
    static void strain(net.minecraft.world.entity.LivingEntity struck, float posture) {
        if (struck instanceof MuspelheimEntities.Fireborn kin) kin.strain(posture);
        else if (struck instanceof BeastStarEntities.Beast beast) beast.strain(posture);
        else if (struck instanceof AzureTiger tiger) tiger.strain(posture);
        else if (struck instanceof GhostDevil devil) devil.strain(posture);
        else if (struck instanceof Suruhtra giant) giant.strain(posture);
    }

    private static class Buff extends MobEffect {
        Buff(int color) {
            super(MobEffectCategory.BENEFICIAL, color);
        }
    }

    public static final DeferredBlock<FlowerBlock> IRON_ROOT = herb("iron_root");
    public static final DeferredBlock<FlowerBlock> MOON_LOTUS = herb("moon_lotus");
    public static final DeferredBlock<FlowerBlock> GALE_MINT = herb("gale_mint");
    public static final DeferredBlock<FlowerBlock> EMBER_GINSENG = herb("ember_ginseng");

    public static final DeferredItem<Item> BEAST_MARROW = SectContent.ITEMS.registerSimpleItem("beast_marrow");
    public static final DeferredItem<Item> SPIRIT_INK = SectContent.ITEMS.registerSimpleItem("spirit_ink");

    public static final DeferredItem<Wild.PillItem> BONE_PILL = pill("bone_refining_pill", 20,
            player -> buff(player, BONE_REFINED, 180));
    public static final DeferredItem<Wild.PillItem> SWIFT_PILL = pill("swift_breath_pill", 15,
            player -> buff(player, SWIFT_BREATH, 120));
    public static final DeferredItem<Wild.PillItem> EMBER_PILL = pill("ember_vein_pill", 25, player -> {
        buff(player, EMBER_VEIN, 120);
        buff(player, MobEffects.FIRE_RESISTANCE, 120);
    });
    public static final DeferredItem<Wild.PillItem> LOTUS_DEW = pill("lotus_dew", 0, player -> {
        Cultivation c = Cultivation.of(player);
        c.energy = Math.min(c.maxEnergy(), c.energy + 40);
    });

    public static final DeferredItem<HoneItem> WHETSTONE = SectContent.ITEMS.register("whetstone", () -> new HoneItem(1));
    public static final DeferredItem<HoneItem> SHARPENING_OIL =
            SectContent.ITEMS.register("sharpening_oil", () -> new HoneItem(2));
    public static final DeferredItem<TalismanItem> STEADY_TALISMAN = SectContent.ITEMS.register(
            "steady_hand_talisman", () -> new TalismanItem(STEADY_HAND));
    public static final DeferredItem<TalismanItem> WARD_TALISMAN = SectContent.ITEMS.register(
            "lightning_ward_talisman", () -> new TalismanItem(LIGHTNING_WARD));

    static {
        for (var herb : java.util.List.of(IRON_ROOT, MOON_LOTUS, GALE_MINT, EMBER_GINSENG)) {
            SectContent.ITEMS.registerSimpleBlockItem(herb);
        }
    }

    static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name);
    }

    private static DeferredBlock<FlowerBlock> herb(String name) {
        return SectContent.BLOCKS.registerBlock(name, p -> new SpiritHerb(name, MobEffects.REGENERATION, p),
                BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.GRASS)
                        .randomTicks().offsetType(BlockBehaviour.OffsetType.XZ).lightLevel(s -> 4));
    }

    private static DeferredItem<Wild.PillItem> pill(String name, int toxicity, java.util.function.Consumer<Player> effect) {
        return SectContent.ITEMS.register(name, () -> new Wild.PillItem(toxicity, effect));
    }

    /** Buffs show on the inventory screen only; the game screen stays empty. */
    private static void buff(Player player, Holder<MobEffect> effect, int seconds) {
        player.addEffect(new MobEffectInstance(effect, seconds * 20, 0, false, false, false));
    }

    public static class TalismanItem extends Item {
        private final Holder<MobEffect> effect;

        TalismanItem(Holder<MobEffect> effect) {
            super(new Item.Properties().stacksTo(16));
            this.effect = effect;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                buff(player, effect, 90);
                stack.consume(1, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    // ---- honed weapons ----

    private static final String HONE = "ip_hone", HITS = "ip_hone_hits", UNTIL = "ip_hone_until";
    static final int HONED_HITS = 40, HONED_TICKS = 6000;

    /** Held in one hand with a melee weapon in the other. */
    public static class HoneItem extends Item {
        private final int kind;

        HoneItem(int kind) {
            super(new Item.Properties().stacksTo(16));
            this.kind = kind;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            ItemStack weapon = player.getItemInHand(
                    hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (!Guard.canParry(weapon)) {
                if (!level.isClientSide) Progression.tell(player, "hone_no_blade");
                return InteractionResultHolder.fail(stack);
            }
            if (!level.isClientSide) {
                hone(weapon, kind, level.getGameTime());
                stack.consume(1, player);
                Progression.tell(player, "honed");
                level.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.7f, 1.3f);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    static void hone(ItemStack weapon, int kind, long now) {
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, tag -> {
            tag.putInt(HONE, kind);
            tag.putInt(HITS, HONED_HITS);
            tag.putLong(UNTIL, now + HONED_TICKS);
        });
    }

    static int honedHits(ItemStack weapon) {
        return weapon.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(HITS);
    }

    static long honedUntil(ItemStack weapon) {
        return weapon.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getLong(UNTIL);
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        LivingEntity struck = event.getEntity();
        if (struck.level().isClientSide) return;
        if (struck.hasEffect(BONE_REFINED) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !event.getSource().is(AzureTiger.SEVERING)) {
            event.setAmount(event.getAmount() * 0.9f);
        }
        if (!(event.getSource().getDirectEntity() instanceof Player player)) return;
        ItemStack weapon = player.getMainHandItem();
        CompoundTag tag = weapon.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.getInt(HITS) <= 0 || struck.level().getGameTime() >= tag.getLong(UNTIL)) return;
        boolean oil = tag.getInt(HONE) == 2;
        event.setAmount(event.getAmount() * (oil ? 1.1f : 1.15f));
        float posture = oil ? 10 : 4;
        strain(struck, posture);
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> t.putInt(HITS, t.getInt(HITS) - 1));
    }
}

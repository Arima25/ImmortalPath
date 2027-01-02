package com.immortalpath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The three great tribes of the Bright Cold Realm and where a soul stands with each: the Heaven Tribe's order, the Earth
 * Tribe's strength and the Heart Tribe's sight. Each is counted on its own, beside karma and the mortal sects.
 */
public class BrightColdFactions {
    public enum Tribe {
        HEAVEN, EARTH, HEART;

        public Component title() {
            return Component.translatable("tribe.immortalpath." + name().toLowerCase(Locale.ROOT));
        }
    }

    public static final int LIMIT = 1000, ENEMY = -200, GUEST = 100, TRUSTED = 350, HONORED = 700;
    /** What makes the Earth Tribe take one seriously without a duel; see {@link #might}. */
    static final int WORTHY = 7;
    private static final int WARNED_SURTR = 1200, WARNED_TAINTED = 400;

    /** Inspection at the Heaven-Earth Palace: not yet looked at, warned, hunted, or passed. */
    public static final int UNSEEN = 0, WARNED = 1, HUNTED = 2, PASSED = 3;

    /** Saved inside {@link Cultivation}; all of it is a life's own, and regression loses it. */
    public static class State {
        private final int[] standing = new int[Tribe.values().length];
        public int inspection;
        /** Game time by which a warned ascender must have answered. */
        public long deadline;
        /** Set once the Earth Tribe's champion has been beaten. */
        public boolean champion;
        public boolean emotionSight;

        public int standing(Tribe tribe) {
            return standing[tribe.ordinal()];
        }

        void set(Tribe tribe, int to) {
            standing[tribe.ordinal()] = Math.max(-LIMIT, Math.min(LIMIT, to));
        }

        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("heaven", 0).forGetter(s -> s.standing(Tribe.HEAVEN)),
                Codec.INT.optionalFieldOf("earth", 0).forGetter(s -> s.standing(Tribe.EARTH)),
                Codec.INT.optionalFieldOf("heart", 0).forGetter(s -> s.standing(Tribe.HEART)),
                Codec.INT.optionalFieldOf("inspection", 0).forGetter(s -> s.inspection),
                Codec.LONG.optionalFieldOf("deadline", 0L).forGetter(s -> s.deadline),
                Codec.BOOL.optionalFieldOf("champion", false).forGetter(s -> s.champion),
                Codec.BOOL.optionalFieldOf("emotion_sight", false).forGetter(s -> s.emotionSight)
        ).apply(i, (heaven, earth, heart, inspection, deadline, champion, sight) -> {
            State s = new State();
            s.set(Tribe.HEAVEN, heaven);
            s.set(Tribe.EARTH, earth);
            s.set(Tribe.HEART, heart);
            s.inspection = inspection;
            s.deadline = deadline;
            s.champion = champion;
            s.emotionSight = sight;
            return s;
        }));
    }

    public static String rank(int standing) {
        return standing <= ENEMY ? "enemy" : standing >= HONORED ? "honored" : standing >= TRUSTED ? "trusted" : standing >= GUEST ? "guest" : "stranger";
    }

    public static void change(Player player, Tribe tribe, int amount) {
        if (amount == 0 || player.level().isClientSide) return;
        State s = Cultivation.of(player).tribes;
        String before = rank(s.standing(tribe));
        s.set(tribe, s.standing(tribe) + amount);
        String now = rank(s.standing(tribe));
        if (!before.equals(now)) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.tribe_rank", tribe.title(),
                    Component.translatable("tribe_rank.immortalpath." + now)), false);
        }
        Network.sync(player);
    }

    /** A life taken from one tribe: they remember, and the other great bloc does not mind. */
    static void slew(Player player, Tribe tribe) {
        change(player, tribe, -60);
        if (tribe == Tribe.HEAVEN) change(player, Tribe.EARTH, 20);
        if (tribe == Tribe.EARTH) change(player, Tribe.HEAVEN, 20);
    }

    // ---- the Ascender Inspection ----

    public enum Verdict {
        /** Nothing to answer, or orthodox merit enough to outweigh it. */
        CLEAR,
        /** Marked by Surtr's chase. */
        SURTR,
        /** A demonic road, or a relic of the Void in hand. */
        TAINTED
    }

    /** What the Inspectors' scan makes of this ascender. */
    static Verdict judge(Player player) {
        Cultivation c = Cultivation.of(player);
        if (Karma.demonic(c)) return Verdict.TAINTED;
        if (Karma.righteous(c)) return Verdict.CLEAR;
        if (carriesRelic(player)) return Verdict.TAINTED;
        // the shore chosen at the fork is only ever reached by outrunning the fire giant
        return c.passage.entry > 0 || c.passage.arrived > 0 ? Verdict.SURTR : Verdict.CLEAR;
    }

    /** A thing the Palace counts as Void-touched. */
    private static boolean carriesRelic(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(Shipwright.CORE.get()) || stack.is(SoulBanner.BANNER.get()) || stack.is(SoulBanner.SOUL.get())) return true;
        }
        return false;
    }

    /** The meeting. A suspect is given a while to pay, show merit or leave Heaven's vein. */
    static void inspect(Player player) {
        State s = Cultivation.of(player).tribes;
        if (s.inspection == PASSED) return;
        Verdict verdict = judge(player);
        if (verdict == Verdict.CLEAR) {
            s.inspection = PASSED;
            say(player, "inspect_clear");
        } else if (s.inspection == UNSEEN) {
            s.inspection = WARNED;
            s.deadline = player.level().getGameTime() + (verdict == Verdict.TAINTED ? WARNED_TAINTED : WARNED_SURTR);
            player.displayClientMessage(Component.translatable("msg.immortalpath.inspect_" + verdict.name().toLowerCase(Locale.ROOT), toll(verdict)), false);
        } else {
            return;
        }
        Network.sync(player);
    }

    static int toll(Verdict verdict) {
        return verdict == Verdict.TAINTED ? 32 : verdict == Verdict.SURTR ? 12 : 0;
    }

    /** Called once a second in Heaven's vein: patience runs out. */
    static void patience(Player player) {
        State s = Cultivation.of(player).tribes;
        if (s.inspection != WARNED || player.level().getGameTime() < s.deadline) return;
        // merit earned in the meantime counts
        if (judge(player) == Verdict.CLEAR) {
            inspect(player);
            return;
        }
        s.inspection = HUNTED;
        say(player, "inspect_hunted");
        Network.sync(player);
    }

    /** Pays the toll out of the pack. */
    static boolean payToll(Player player) {
        State s = Cultivation.of(player).tribes;
        if (s.inspection != WARNED && s.inspection != HUNTED) return false;
        int owed = toll(judge(player));
        if (owed > 0 && !player.isCreative()) {
            if (player.getInventory().countItem(SectReputation.SPIRIT_STONE.get()) < owed) {
                player.displayClientMessage(Component.translatable("msg.immortalpath.inspect_short", owed), false);
                return false;
            }
            take(player, SectReputation.SPIRIT_STONE.get(), owed);
        }
        s.inspection = PASSED;
        say(player, "inspect_paid");
        Network.sync(player);
        return true;
    }

    private static void take(Player player, Item item, int count) {
        player.getInventory().clearOrCountMatchingItems(x -> x.is(item), count, player.inventoryMenu.getCraftSlots());
    }

    /**
     * Whether this tribe's people draw on the player on sight. Heaven's inspectors hunt within Heaven's vein only, so
     * running past its border is a way out.
     */
    static boolean hostile(Player player, Tribe tribe) {
        State s = Cultivation.of(player).tribes;
        if (s.standing(tribe) <= ENEMY) return true;
        return tribe == Tribe.HEAVEN && s.inspection == HUNTED
                && DragonVeinZone.at(player.getX(), player.getZ()) == DragonVeinZone.Type.CELESTIAL;
    }

    // ---- strength, which is what the Earth Tribe counts ----

    /** Realm, the foundation built, and the Earth path. */
    static int might(Cultivation c) {
        return c.rank() + Foundation.built(c) + (DaoPath.of(c) == DaoPath.Path.EARTH ? 2 : 0);
    }

    static boolean respected(Cultivation c) {
        return c.tribes.champion || might(c) >= WORTHY;
    }

    // ---- trade ----

    private static void sell(MerchantOffers list, int stones, ItemLike item, int count) {
        list.add(new MerchantOffer(new ItemCost(SectReputation.SPIRIT_STONE.get(), stones), new ItemStack(item, count), 16, 0, 0));
    }

    private static void sell(MerchantOffers list, int stones, ItemLike rare, int of, ItemLike item) {
        list.add(new MerchantOffer(new ItemCost(SectReputation.SPIRIT_STONE.get(), stones), Optional.of(new ItemCost(rare, of)),
                new ItemStack(item), 8, 0, 0));
    }

    private static void buy(MerchantOffers list, ItemLike item, int stones) {
        list.add(new MerchantOffer(new ItemCost(item, 1), new ItemStack(SectReputation.SPIRIT_STONE.get(), stones), 64, 0, 0));
    }

    /** What an elder of this tribe will trade with this customer. */
    static MerchantOffers offers(Player player, Tribe tribe) {
        Cultivation c = Cultivation.of(player);
        int standing = c.tribes.standing(tribe);
        MerchantOffers list = new MerchantOffers();
        switch (tribe) {
            case HEAVEN -> {
                sell(list, 2, Talismans.PAPER.get(), 8);
                sell(list, 6, Talismans.BRUSH.get(), 1);
                buy(list, TRUE_DRAGON_BLOOD.get(), 6);
                if (standing >= GUEST) {
                    sell(list, 6, Formations.FLAG.get(), 3);
                    sell(list, 12, Formations.DISKS.get(Formations.Type.GATHERING).get(), 1);
                }
                if (standing >= TRUSTED) {
                    sell(list, 18, Formations.DISKS.get(Formations.Type.SUPPRESSING).get(), 1);
                    sell(list, 8, Talismans.item(Talismans.Kind.SWORD_LIGHT, 2).get(), 1);
                    sell(list, 20, CELESTIAL_JADE.get(), 2, PURE_BREATH_MANUAL.get());
                }
                if (standing >= HONORED) sell(list, 40, CELESTIAL_JADE.get(), 6, Formations.DISKS.get(Formations.Type.KILLING).get());
            }
            case EARTH -> {
                if (!respected(c)) break;
                buy(list, CELESTIAL_JADE.get(), 6);
                sell(list, 5, MortalWares.BEAST_MARROW.get(), 2);
                sell(list, 10, MortalWares.BONE_PILL.get(), 1);
                sell(list, 14, SectContent.manual(Skills.Skill.OXHIDE_BREATH), 1);
                sell(list, 14, SectContent.manual(Skills.Skill.QUARRY_PALM), 1);
                if (standing >= GUEST) sell(list, 8, TRUE_DRAGON_BLOOD.get(), 1);
                if (c.tribes.champion) sell(list, 24, TRUE_DRAGON_BLOOD.get(), 3, DRAGON_VEIN_INGOT.get());
            }
            case HEART -> {
                sell(list, 4, HeartDemon.CLEAR_HEART_PILL.get(), 1);
                sell(list, 6, MortalWares.WARD_TALISMAN.get(), 1);
                if (standing >= GUEST) sell(list, 16, HEART_GLASS.get(), 3, EMOTION_PEARL.get());
                if (standing >= TRUSTED) sell(list, 30, HEART_GLASS.get(), 5, HEART_SCRIPTURE.get());
            }
        }
        return list;
    }

    /** What each elder is glad to be handed: proof against a rival, or a rare thing returned. */
    static Item tribute(Tribe tribe) {
        return switch (tribe) {
            case HEAVEN -> TRUE_DRAGON_BLOOD.get();
            case EARTH -> CELESTIAL_JADE.get();
            case HEART -> HEART_GLASS.get();
        };
    }

    // ---- what is theirs ----

    private static DeferredItem<Item> material(String name, Rarity rarity) {
        return SectContent.ITEMS.registerSimpleItem(name, new Item.Properties().rarity(rarity));
    }

    private static DeferredItem<UseItem> use(String name, Consumer<Player> effect) {
        return SectContent.ITEMS.register(name, () -> new UseItem(effect));
    }

    public static final DeferredItem<Item> CELESTIAL_JADE = material("celestial_jade", Rarity.UNCOMMON);
    public static final DeferredItem<Item> TRUE_DRAGON_BLOOD = material("true_dragon_blood", Rarity.UNCOMMON);
    public static final DeferredItem<Item> HEART_GLASS = material("heart_glass", Rarity.UNCOMMON);
    public static final DeferredItem<Item> DRAGON_VEIN_INGOT = material("dragon_vein_ingot", Rarity.RARE);
    public static final DeferredItem<UseItem> PURE_BREATH_MANUAL = use("pure_breath_manual", player -> {
        QiCondensation.clean(player, 100);
        Cultivation.addTraining(player, 300);
    });
    public static final DeferredItem<UseItem> EMOTION_PEARL = use("emotion_pearl", player -> Cultivation.of(player).tribes.emotionSight = true);
    public static final DeferredItem<UseItem> HEART_SCRIPTURE = use("heart_scripture", player -> {
        Cultivation c = Cultivation.of(player);
        c.banner.demon = 0;
        // an insight against the tribulation: the heart held steady for three days, and a sea of qi as if tempered
        c.social.clearUntil = player.level().getGameTime() + 72000;
        c.social.temper = 1;
    });

    static void register() {}

    /** Read or broken once. */
    public static class UseItem extends Item {
        private final Consumer<Player> effect;

        UseItem(Consumer<Player> effect) {
            super(new Item.Properties().stacksTo(16).rarity(Rarity.RARE));
            this.effect = effect;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                effect.accept(player);
                stack.consume(1, player);
                player.displayClientMessage(Component.translatable("msg.immortalpath.used_" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this).getPath()), false);
                level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1, 1.2f);
                Network.sync(player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    private static final String FORGED = "immortalpath_vein_forged";

    /** Dragon-Vein forging: one ingot works into a weapon for good, once. */
    static boolean reforge(Player player, ItemStack weapon) {
        if (!(weapon.getItem() instanceof TieredItem tiered)) return false;
        CustomData data = weapon.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (data.contains(FORGED) || player.getInventory().countItem(DRAGON_VEIN_INGOT.get()) < 1) return false;
        take(player, DRAGON_VEIN_INGOT.get(), 1);
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, tag -> tag.putBoolean(FORGED, true));
        // an untouched stack keeps its modifiers on the item, so they are carried over before adding to them
        var now = weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        if (now.modifiers().isEmpty()) now = tiered.getDefaultAttributeModifiers(weapon);
        weapon.set(DataComponents.ATTRIBUTE_MODIFIERS, now.withModifierAdded(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "vein_forged"), 3, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND));
        return true;
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("msg.immortalpath." + key), false);
    }
}

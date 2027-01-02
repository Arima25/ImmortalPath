package com.immortalpath;

import com.immortalpath.ElementalRite.Element;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

/** Blends are matched only at the kettle. Append new entries to keep saved discovery bits stable. */
public final class TeaDao {
    enum Tea {
        LEAF, MIST, PLUM, CINDER, GHOST, HARMONY,
        SWORD, EVERGREEN, STILLWATER, SPARK, MOUNTAIN,
        SKY, MIRROR, HEAVENS;

        String key() {
            return "tea.immortalpath." + name().toLowerCase(Locale.ROOT);
        }

        Component title() {
            return Component.translatable(key());
        }

        int bit() {
            return 1 << ordinal();
        }

        boolean dao() {
            return this == SKY || this == MIRROR || this == HEAVENS;
        }
    }

    enum Grade { PURE, BITTER, ASH, CLOUDED, DAO }

    record Pot(Tea tea, Grade grade) {
        Component label() {
            return Component.translatable("tea.immortalpath.grade." + grade.name().toLowerCase(Locale.ROOT), tea.title());
        }

        boolean successful() {
            return grade == Grade.PURE || grade == Grade.DAO;
        }

        int cups() {
            return switch (grade) {
                case DAO -> 4;
                case PURE -> 3;
                default -> 2;
            };
        }
    }

    /** One active infusion per player. Time passes only while playing. Failures never reveal recipes. */
    record State(int known, int tasted, int active, int seconds, boolean serene) {
        static final State EMPTY = new State(0, 0, 0, 0, false);
        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("known").forGetter(State::known),
                Codec.INT.fieldOf("tasted").forGetter(State::tasted),
                Codec.INT.fieldOf("active").forGetter(State::active),
                Codec.INT.fieldOf("seconds").forGetter(State::seconds),
                Codec.BOOL.fieldOf("serene").forGetter(State::serene)
        ).apply(i, State::new));

        boolean knows(Tea tea) {
            return (known & tea.bit()) != 0;
        }

        State nextLife() {
            return new State(known, tasted, 0, 0, false);
        }
    }

    static Element element(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof SpiritHerb herb) return herb.element;
        if (stack.is(MortalFarming.FROST.get())) return Element.WATER;
        if (stack.is(MortalFarming.PETAL.get())) return Element.WOOD;
        return null;
    }

    static Element focus(ItemStack stack) {
        Element herb = element(stack);
        if (herb != null) return herb;
        if (stack.getItem() instanceof BlockItem item) {
            var state = item.getBlock().defaultBlockState();
            if (state.is(net.minecraft.world.level.block.Blocks.PACKED_MUD)
                    || state.is(net.minecraft.world.level.block.Blocks.CLAY)) return Element.EARTH;
            int bits = ElementalRite.elements(state);
            for (Element e : Element.values()) if ((bits & ElementalRite.bit(e)) != 0) return e;
        }
        return null;
    }

    private static boolean pair(ItemStack a, ItemStack b, net.minecraft.world.level.ItemLike first,
                                net.minecraft.world.level.ItemLike second) {
        return a.is(first.asItem()) && b.is(second.asItem()) || b.is(first.asItem()) && a.is(second.asItem());
    }

    static Pot blend(Cultivation c, boolean spring, ItemStack a, ItemStack b) {
        Tea tea;
        if (a.isEmpty() && b.isEmpty()) tea = Tea.LEAF;
        else if (spring && (a.is(MortalFarming.RICE.get()) || a.is(BeastStarBlocks.SAP.get())) && b.isEmpty()) tea = Tea.MIST;
        else if (pair(a,b,MuspelheimBlocks.HERB.get(),MuspelheimBlocks.LOTUS.get())) tea = Tea.SPARK;
        else if (pair(a,b,MuspelheimBlocks.LOTUS.get(),MortalFarming.FROST.get())) tea = Tea.STILLWATER;
        else if (pair(a, b, MortalFarming.PETAL.get(), MortalFarming.FROST.get())) tea = Tea.PLUM;
        else if (pair(a, b, MortalWares.EMBER_GINSENG.get(), MortalFarming.ASH.get())) tea = Tea.CINDER;
        else if (pair(a, b, Wild.VENOM_LILY.get(), Items.BONE_MEAL)) tea = Tea.GHOST;
        else if (pair(a, b, MortalWares.MOON_LOTUS.get(), Items.AMETHYST_SHARD)) tea = Tea.SKY;
        else if (pair(a, b, MortalFarming.PETAL.get(), HeartDemon.CLEAR_HEART_PILL.get())) tea = Tea.MIRROR;
        else if (pair(a, b, MortalWares.LOTUS_DEW.get(), SectReputation.SPIRIT_STONE.get())) tea = Tea.HEAVENS;
        else {
            // Bitter tea itself supplies Wood, leaving both additive slots available.
            Element x = element(a), y = element(b);
            if (x == null || y == null || x == y || x == Element.WOOD || y == Element.WOOD) {
                return new Pot(Tea.LEAF, Grade.BITTER);
            }
            tea = Tea.HARMONY;
        }
        if (!tea.dao()) return new Pot(tea, Grade.PURE);
        boolean ready = switch (tea) {
            case SKY -> c.rank() >= RealmTier.THREE_FLOWERS.ordinal() && Alchemy.level(c) >= 1;
            case MIRROR -> c.rank() >= RealmTier.FIVE_ENERGIES.ordinal() && (c.training >= 100 || c.awakened);
            case HEAVENS -> c.awakened && DaoPath.of(c) == DaoPath.Path.HEAVEN && Alchemy.level(c) >= 5;
            default -> false;
        };
        return new Pot(tea, ready ? Grade.DAO : Grade.CLOUDED);
    }

    static final int COST = 20;

    /** Before awakening a lit rite is a provisional affinity. Afterwards the root decides. */
    static Pot infuse(Cultivation c, Element requested) {
        Element root = c.root > 0 && c.root <= Element.values().length ? Element.values()[c.root - 1] : null;
        Element chosen = requested == null ? root : requested;
        if (chosen == null) {
            for (Element e : Element.values()) if (ElementalRite.lit(c, e)) {
                chosen = e;
                break;
            }
        }
        if (chosen == null || c.energy < COST || c.rank() < RealmTier.THREE_FLOWERS.ordinal()
                || !ElementalRite.lit(c, chosen) || root != null && chosen != root) {
            return new Pot(Tea.LEAF, Grade.ASH);
        }
        c.energy -= COST;
        return new Pot(switch (chosen) {
            case METAL -> Tea.SWORD;
            case WOOD -> Tea.EVERGREEN;
            case WATER -> Tea.STILLWATER;
            case FIRE -> Tea.SPARK;
            case EARTH -> Tea.MOUNTAIN;
        }, Grade.PURE);
    }

    static void discover(Player player, Pot pot) {
        Cultivation c = Cultivation.of(player);
        State s = c.tea;
        if (!pot.successful() || s.knows(pot.tea)) return;
        c.tea = new State(s.known | pot.tea.bit(), s.tasted, s.active, s.seconds, s.serene);
        player.displayClientMessage(Component.translatable("msg.immortalpath.tea_found", pot.tea.title()), false);
        Network.sync(player);
    }

    static boolean has(Cultivation c, Tea tea) {
        return c.tea.seconds > 0 && c.tea.active == tea.bit();
    }

    static boolean has(Player player, Tea tea) {
        return has(Cultivation.of(player), tea);
    }

    static boolean keen(Cultivation c) {
        return has(c, Tea.GHOST) || has(c, Tea.SKY);
    }

    static void drink(Player player, Pot pot, boolean serene) {
        Cultivation c = Cultivation.of(player);
        Tea tea = pot.tea;
        if (pot.grade == Grade.ASH || pot.grade == Grade.CLOUDED) {
            c.energy = Math.max(0, c.energy - 5);
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100));
        } else {
            discover(player, pot);
            QiCondensation.clean(player, pot.grade == Grade.DAO ? 8 : 4);
            State s = c.tea;
            int seconds = pot.grade == Grade.DAO ? 180 : pot.grade == Grade.BITTER ? 45 : 90;
            if (serene) seconds += seconds / 4;
            if (pot.grade == Grade.DAO && (s.tasted & tea.bit()) == 0) {
                Cultivation.addTraining(player, 15);
                Progression.insight(player, 2);
                Progression.tell(player, "tea_spark");
            }
            c.tea = new State(s.known, s.tasted | tea.bit(), tea.bit(), seconds, serene);
            if (tea == Tea.MIST) player.removeEffect(MobEffects.DIG_SLOWDOWN);
            if (tea == Tea.PLUM || tea == Tea.MIRROR) c.banner.demon = Math.max(0, c.banner.demon - 10);
            if (tea == Tea.STILLWATER || tea == Tea.MIRROR) {
                c.social.clearUntil = Math.max(c.social.clearUntil, player.level().getGameTime()) + seconds * 20L;
            }
            if (serene) Progression.tell(player, "tea_serene");
            applyAttributes(player, c);
        }
        Network.sync(player);
    }

    static void share(Folk guest, Pot pot, boolean serene) {
        if (!pot.successful()) return;
        int ticks = (pot.grade == Grade.DAO ? 3600 : 1800) * (serene ? 5 : 4) / 4;
        var effect = switch (pot.tea) {
            case MOUNTAIN, CINDER -> MobEffects.DAMAGE_RESISTANCE;
            case SWORD, SPARK -> MobEffects.DAMAGE_BOOST;
            case SKY, GHOST -> MobEffects.NIGHT_VISION;
            case MIST, LEAF -> MobEffects.MOVEMENT_SPEED;
            default -> MobEffects.REGENERATION;
        };
        guest.addEffect(new MobEffectInstance(effect, ticks, 0, true, false));
    }

    private static final ResourceLocation BUFF = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "tea");

    private static void applyAttributes(Player player, Cultivation c) {
        modifier(player, Attributes.KNOCKBACK_RESISTANCE, has(c, Tea.MOUNTAIN) ? 0.8 : has(c, Tea.CINDER) ? 0.35 : 0);
        modifier(player, Attributes.ATTACK_SPEED, has(c, Tea.SPARK) ? 0.8 : 0);
    }

    private static void modifier(LivingEntity target, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> type,
                                 double amount) {
        var stat = target.getAttribute(type);
        if (stat == null) return;
        var current = stat.getModifier(BUFF);
        if (current != null && current.amount() == amount) return;
        if (current != null) stat.removeModifier(BUFF);
        if (amount > 0) stat.addTransientModifier(new AttributeModifier(BUFF, amount, AttributeModifier.Operation.ADD_VALUE));
    }

    /** Called by the existing one-second cultivation clock. */
    static int tick(Player player, boolean meditating) {
        Cultivation c = Cultivation.of(player);
        State s = c.tea;
        if (s.seconds <= 0) return 0;
        int regen = has(c, Tea.MIST) ? 5 : has(c, Tea.EVERGREEN) ? 3 : has(c, Tea.LEAF) ? 1 : 0;
        if (has(c, Tea.EVERGREEN) && s.seconds % 4 == 0) player.heal(1);
        if (has(c, Tea.CINDER)) player.setTicksFrozen(0);
        if (meditating) {
            if (has(c, Tea.HARMONY)) {
                Cultivation.addTraining(player, 2);
                regen += 2;
            }
            if ((s.serene || has(c, Tea.MIRROR)) && s.seconds % 5 == 0) {
                c.banner.demon = Math.max(0, c.banner.demon - 1);
                regen += 2;
            }
        }
        c.tea = new State(s.known, s.tasted, s.active, s.seconds - 1, s.serene);
        applyAttributes(player, c);
        return regen;
    }
}

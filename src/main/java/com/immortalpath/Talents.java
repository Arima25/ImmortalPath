package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The talent tree: one row for each realm past Mortal, and one choice of three in each row, kept until the next
 * life. {@link Cultivation#talents} holds two bits a row, so entries here are saved by their place in the row.
 */
public class Talents {
    public static final int ROWS = 4, CHOICES = 3;

    /** In row order, three to a row. */
    public enum Talent {
        IRON_SKIN, SWIFT_STEP, DEEP_BREATH,
        RIPOSTE, LIGHT_BODY, CLEAR_BLOOD,
        EXECUTIONER, MOUNTAIN, SECOND_WIND,
        QI_SIPHON, BLOOD_SIPHON, FRUGAL;

        public final String key = name().toLowerCase(java.util.Locale.ROOT);

        public int row() {
            return ordinal() / CHOICES;
        }

        /** The realm that opens this row. */
        public RealmTier realm() {
            return RealmTier.of(row() + 1);
        }

        public Component displayName() {
            return Component.translatable("talent.immortalpath." + key);
        }
    }

    /** The talent taken in a row, or null. */
    public static Talent taken(Cultivation c, int row) {
        int choice = (c.talents >> (row * 2)) & 3;
        return choice == 0 ? null : Talent.values()[row * CHOICES + choice - 1];
    }

    /** Taken, and the realm it needs still held. */
    public static boolean has(Cultivation c, Talent talent) {
        return c.rank() > talent.row() && taken(c, talent.row()) == talent;
    }

    private static boolean has(Player player, Talent talent) {
        return has(Cultivation.of(player), talent);
    }

    /** Whether a row is open and nothing has been taken from it. */
    public static boolean waiting(Cultivation c) {
        for (int row = 0; row < Math.min(ROWS, c.rank()); row++) if (taken(c, row) == null) return true;
        return false;
    }

    public static boolean choose(Player player, Talent talent) {
        Cultivation c = Cultivation.of(player);
        if (c.rank() <= talent.row() || taken(c, talent.row()) != null) return false;
        c.talents |= (talent.ordinal() % CHOICES + 1) << (talent.row() * 2);
        player.displayClientMessage(Component.translatable("msg.immortalpath.talent_taken", talent.displayName()), false);
        Progression.power(player);
        Network.sync(player);
        return true;
    }

    // ---- what they do ----

    private static final ResourceLocation STRIDE = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "swift_step");
    private static final ResourceLocation ROOTED = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "mountain");
    private static final int RIPOSTE_TICKS = 100, SECOND_WIND_EVERY = 6000;
    /** Game time until which a parry's answer is owed; and when a second wind may come again. Not saved. */
    private static final Map<UUID, Long> RIPOSTES = new HashMap<>(), SPENT = new HashMap<>();

    /** A blow was just turned aside. */
    static void parried(Player player) {
        if (has(player, Talent.RIPOSTE)) RIPOSTES.put(player.getUUID(), player.level().getGameTime() + RIPOSTE_TICKS);
    }

    private static void keep(Player player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                             ResourceLocation id, boolean on, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        if (on && !instance.hasModifier(id)) instance.addTransientModifier(new AttributeModifier(id, amount, operation));
        else if (!on) instance.removeModifier(id);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) return;
        keep(player, Attributes.MOVEMENT_SPEED, STRIDE, has(player, Talent.SWIFT_STEP), 0.1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        keep(player, Attributes.KNOCKBACK_RESISTANCE, ROOTED, has(player, Talent.MOUNTAIN), 0.6,
                AttributeModifier.Operation.ADD_VALUE);
    }

    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof Player player) {
            if (event.getSource().is(DamageTypeTags.IS_FALL) && has(player, Talent.LIGHT_BODY)) event.setCanceled(true);
            else if (event.getSource().is(DamageTypeTags.IS_FIRE) && has(player, Talent.CLEAR_BLOOD)) {
                event.setAmount(event.getAmount() * 0.5f);
            }
        }
        if (!(event.getSource().getEntity() instanceof Player attacker)) return;
        LivingEntity target = event.getEntity();
        if (has(attacker, Talent.EXECUTIONER) && target.getHealth() < target.getMaxHealth() * 0.3f) {
            event.setAmount(event.getAmount() * 1.2f);
        }
        if (event.getSource().getDirectEntity() == attacker) {
            Long owed = RIPOSTES.remove(attacker.getUUID());
            if (owed != null && owed >= attacker.level().getGameTime()) event.setAmount(event.getAmount() * 2);
        }
    }

    @SubscribeEvent
    public static void onDealt(LivingDamageEvent.Post event) {
        if (!(event.getSource().getDirectEntity() instanceof Player player) || player.level().isClientSide
                || event.getEntity() == player || SparringPost.isPost(event.getEntity())) return;
        if (has(player, Talent.BLOOD_SIPHON)) player.heal(event.getNewDamage() * 0.08f);
        if (has(player, Talent.QI_SIPHON)) {
            Cultivation c = Cultivation.of(player);
            c.energy = Math.min(c.maxEnergy(), c.energy + 5);
            Network.sync(player);
        }
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && event.getEffectInstance() != null
                && event.getEffectInstance().is(MobEffects.POISON) && has(player, Talent.CLEAR_BLOOD)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    /** Ahead of the grave and everything else that answers a death. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !has(player, Talent.SECOND_WIND)) return;
        long now = player.level().getGameTime();
        Long last = SPENT.get(player.getUUID());
        if (last != null && now - last < SECOND_WIND_EVERY) return;
        SPENT.put(player.getUUID(), now);
        event.setCanceled(true);
        player.setHealth(player.getMaxHealth() * 0.3f);
        player.displayClientMessage(Component.translatable("msg.immortalpath.second_wind"), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.TOTEM_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        RIPOSTES.clear();
        SPENT.clear();
    }

    /** Client to server: I take this one. */
    public record Pick(int talent) implements CustomPacketPayload {
        public static final Type<Pick> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "pick_talent"));
        public static final StreamCodec<ByteBuf, Pick> CODEC = ByteBufCodecs.VAR_INT.map(Pick::new, Pick::talent);

        @Override
        public Type<Pick> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToServer(Pick.TYPE, Pick.CODEC, (payload, context) -> {
            if (payload.talent() >= 0 && payload.talent() < Talent.values().length) {
                choose(context.player(), Talent.values()[payload.talent()]);
            }
        });
    }
}

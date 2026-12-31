package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The fork taken on reaching Qi Condensation: Heaven, Earth or Heart. One choice a life; regression forgets it
 * along with everything else social.
 */
public class DaoPath {
    public enum Path {
        HEAVEN, EARTH, HEART;

        private String key() {
            return "dao.immortalpath." + name().toLowerCase(java.util.Locale.ROOT);
        }

        public Component title() {
            return Component.translatable(key());
        }

        public Component text() {
            return Component.translatable(key() + ".desc");
        }
    }

    /** The chosen path, or null. */
    public static Path of(Cultivation c) {
        int dao = c.social.way.dao;
        return dao > 0 && dao <= Path.values().length ? Path.values()[dao - 1] : null;
    }

    public static boolean owed(Cultivation c) {
        return c.awakened && of(c) == null;
    }

    public static boolean choose(Player player, Path path) {
        Cultivation c = Cultivation.of(player);
        if (path == null || !owed(c)) return false;
        c.social.way.dao = path.ordinal() + 1;
        attributes(player);
        player.displayClientMessage(Component.translatable("msg.immortalpath.dao_chosen", path.title()), false);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 1f, 0.8f);
        Network.sync(player);
        return true;
    }

    /** Formation reach and duration, and the strength of talismans. */
    public static float potency(Cultivation c) {
        return of(c) == Path.HEAVEN ? 1.3f : 1;
    }

    /** Extra blocks of Spiritual Sense. */
    public static int senseBonus(Cultivation c) {
        return of(c) == Path.HEAVEN ? 8 : 0;
    }

    /** Extra ticks of parry window. */
    public static int parryBonus(Cultivation c) {
        return of(c) == Path.HEART ? 2 : 0;
    }

    /** Multiplies the Eclipse's shockwave. */
    public static float shockwave(Cultivation c) {
        return of(c) == Path.EARTH ? 1.2f : 1;
    }

    public static int stepRecharge(Cultivation c, int ticks) {
        return of(c) == Path.EARTH ? ticks * 11 / 10 : ticks;
    }

    // ---- weapon arts ----

    private static boolean striking;

    /** Runs a weapon art or technique, so that its blows can be told from plain swings. */
    static boolean striking() {
        return striking;
    }

    static void art(Runnable strike) {
        boolean before = striking;
        striking = true;
        try {
            strike.run();
        } finally {
            striking = before;
        }
    }

    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        if (!striking || event.getEntity().level().isClientSide
                || !(event.getSource().getEntity() instanceof Player player) || player == event.getEntity()) return;
        if (TeaDao.has(player, TeaDao.Tea.SWORD)) event.setAmount(event.getAmount() * 1.1f);
        if (of(Cultivation.of(player)) == Path.HEART) event.setAmount(event.getAmount() * 1.15f);
    }

    /** A heart that leans in feels each death, and most of all the ones won from the edge. */
    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        LivingEntity fallen = event.getEntity();
        if (fallen.level().isClientSide || !(event.getSource().getEntity() instanceof Player player) || player == fallen
                || !(fallen instanceof Enemy || fallen instanceof Player || Threat.of(fallen) != null)) return;
        Cultivation c = Cultivation.of(player);
        if (of(c) != Path.HEART) return;
        int weight = player.getHealth() < player.getMaxHealth() * 0.3f ? 4 : 1;
        c.banner.demon = Math.min(SoulBanner.DEMON_LIMIT, c.banner.demon + weight);
    }

    // ---- the body ----

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name);
    }

    static void attributes(Player player) {
        Path path = of(Cultivation.of(player));
        keep(player, Attributes.ATTACK_DAMAGE, id("dao_heaven"), path == Path.HEAVEN, -0.1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        keep(player, Attributes.MAX_HEALTH, id("dao_earth_health"), path == Path.EARTH, 4,
                AttributeModifier.Operation.ADD_VALUE);
        keep(player, Attributes.KNOCKBACK_RESISTANCE, id("dao_earth_weight"), path == Path.EARTH, 0.2,
                AttributeModifier.Operation.ADD_VALUE);
        keep(player, Attributes.ATTACK_SPEED, id("dao_heart"), path == Path.HEART, 0.08,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** Permanent modifiers, so that added health is not clipped away on the next login. */
    private static void keep(Player player, net.minecraft.core.Holder<Attribute> attribute, ResourceLocation id,
                             boolean on, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        if (on && !instance.hasModifier(id)) instance.addPermanentModifier(new AttributeModifier(id, amount, operation));
        else if (!on && instance.hasModifier(id)) instance.removeModifier(id);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 10 == 0) attributes(player);
    }

    // ---- network ----

    /** Client to server: I take this path. */
    public record Choose(int path) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "dao_choose"));
        public static final StreamCodec<ByteBuf, Choose> CODEC =
                StreamCodec.of((buf, c) -> buf.writeByte(c.path), buf -> new Choose(buf.readByte()));

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToServer(Choose.TYPE, Choose.CODEC, (payload, context) -> {
            if (payload.path() >= 0 && payload.path() < Path.values().length) {
                choose(context.player(), Path.values()[payload.path()]);
            }
        });
    }
}

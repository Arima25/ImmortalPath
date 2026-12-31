package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Intent Sight, the server's half: when a champion or boss gathers for a blow, those able to read it are told where
 * it is aimed. It follows the floor marks' meaning: what can be parried reads white, what cannot reads red.
 */
public class Intent {
    private static final double SEEN = 48;

    public record Warn(int foe, int target, boolean parry, int ticks) implements CustomPacketPayload {
        public static final Type<Warn> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "intent"));
        public static final StreamCodec<ByteBuf, Warn> CODEC = StreamCodec.of((buf, w) -> {
            buf.writeInt(w.foe);
            buf.writeInt(w.target);
            buf.writeBoolean(w.parry);
            buf.writeShort(w.ticks);
        }, buf -> new Warn(buf.readInt(), buf.readInt(), buf.readBoolean(), buf.readShort()));

        @Override
        public Type<Warn> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Warn.TYPE, Warn.CODEC, (payload, context) -> IntentClient.warn(payload));
    }

    /** Three Flowers opens the eye. */
    public static boolean sees(Cultivation c) {
        return c.realm().ordinal() >= RealmTier.THREE_FLOWERS.ordinal();
    }

    static void warn(Mob foe, LivingEntity target, boolean parry, int ticks) {
        if (target == null || !(foe.level() instanceof ServerLevel level)) return;
        Warn warn = new Warn(foe.getId(), target.getId(), parry, Math.max(6, Math.min(16, ticks)));
        for (ServerPlayer player : level.players()) {
            double seen = foe instanceof NirvanaBossEntity ? NirvanaBossEntity.SEEN : SEEN;
            if (player.distanceToSqr(foe) < seen * seen && player.connection != null
                    && player.connection.hasChannel(Warn.TYPE) && sees(Cultivation.of(player))) {
                PacketDistributor.sendToPlayer(player, warn);
            }
        }
    }

    /** For the bosses with their own fights: says nothing for guards, summons and other things that are not blows. */
    static void warn(Mob foe, LivingEntity target, Enum<?> attack) {
        Boolean parry = parryable(attack);
        if (parry != null) warn(foe, target, parry, 14);
    }

    static Boolean parryable(Enum<?> attack) {
        if (attack instanceof ThunderLord.Attack a) {
            return switch (a) {
                case PALM, STEP -> true;
                case ARRAY, TETHERS, MIRAGE, SPEARS, JUDGMENT, HEAVEN -> false;
                default -> null;
            };
        }
        if (attack instanceof AzureTiger.Attack a) {
            return switch (a) {
                case COMBO, UPPERCUT, MIRAGE, BARRAGE, COUNTER -> true;
                case SPLITTER, GRAB, VOID_ARMOR, METEOR, QUINTESSENCE, PUSH, PIERCE -> false;
                default -> null;
            };
        }
        if (attack instanceof GhostDevil.Attack a) {
            return switch (a) {
                case MELODY, GALE, BARRAGE, DRONE_DASH, MIRROR -> true;
                case LOTUS, GRASP, GUILLOTINE -> false;
                default -> null;
            };
        }
        if (attack instanceof Suruhtra.Attack a) {
            return switch (a) {
                case CLEAVE -> true;
                case SLAM, AURA, METEOR, ASHEN, ECHO -> false;
                default -> null;
            };
        }
        return null;
    }
}

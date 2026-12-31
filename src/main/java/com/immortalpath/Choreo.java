package com.immortalpath;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/** Tells watching clients what a champion is doing, so that they can act it out and draw it. */
public class Choreo {
    public static final byte GATHER = 0, STRIKE = 1, STAGGER = 2, END = 3, SCORCH = 4, POSE = 5;

    /** ticks = how long this phase lasts (for STRIKE, the recovery afterwards). */
    public record Cue(int entity, byte phase, String move, int beat, int ticks, byte shape, float size, float extra,
                      float power, boolean parry, Vec3 at, Vec3 aim, List<Vec3> spots) implements CustomPacketPayload {
        public static final Type<Cue> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "cue"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Cue> CODEC = StreamCodec.of(Cue::write, Cue::read);

        private static void write(RegistryFriendlyByteBuf buf, Cue cue) {
            buf.writeVarInt(cue.entity);
            buf.writeByte(cue.phase);
            buf.writeUtf(cue.move);
            buf.writeVarInt(cue.beat);
            buf.writeVarInt(cue.ticks);
            buf.writeByte(cue.shape);
            buf.writeFloat(cue.size);
            buf.writeFloat(cue.extra);
            buf.writeFloat(cue.power);
            buf.writeBoolean(cue.parry);
            buf.writeVec3(cue.at);
            buf.writeVec3(cue.aim);
            buf.writeVarInt(cue.spots.size());
            cue.spots.forEach(buf::writeVec3);
        }

        private static Cue read(RegistryFriendlyByteBuf buf) {
            int entity = buf.readVarInt();
            byte phase = buf.readByte();
            String move = buf.readUtf();
            int beat = buf.readVarInt(), ticks = buf.readVarInt();
            byte shape = buf.readByte();
            float size = buf.readFloat(), extra = buf.readFloat(), power = buf.readFloat();
            boolean parry = buf.readBoolean();
            Vec3 at = buf.readVec3(), aim = buf.readVec3();
            int count = Math.min(32, buf.readVarInt());
            List<Vec3> spots = new ArrayList<>(count);
            for (int i = 0; i < count; i++) spots.add(buf.readVec3());
            return new Cue(entity, phase, move, beat, ticks, shape, size, extra, power, parry, at, aim, spots);
        }

        @Override
        public Type<Cue> type() {
            return TYPE;
        }
    }

    static void send(Mob mob, Cue cue) {
        if (!(mob.level() instanceof ServerLevel level)) return;
        // whoever fights across the whole sky must be read across it
        double reach = mob instanceof NirvanaBossEntity ? NirvanaBossEntity.SEEN : 64;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(mob) < reach * reach && player.connection.hasChannel(Cue.TYPE)) {
                PacketDistributor.sendToPlayer(player, cue);
            }
        }
    }

    /** A cue with no geometry: a stagger, or the end of whatever was going on. */
    static void send(Mob mob, byte phase, int ticks) {
        send(mob, new Cue(mob.getId(), phase, "", 0, ticks, (byte) 0, 0, 0, 0, false, mob.position(), Vec3.ZERO, List.of()));
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Cue.TYPE, Cue.CODEC, (cue, context) -> ChoreoClient.accept(cue));
    }
}

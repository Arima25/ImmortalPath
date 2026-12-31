package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

public class Network {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name));
    }

    /** Client to server: a skill key was pressed. */
    public record UseSkill(int skill) implements CustomPacketPayload {
        public static final Type<UseSkill> TYPE = payloadType("use_skill");
        public static final StreamCodec<ByteBuf, UseSkill> CODEC = ByteBufCodecs.VAR_INT.map(UseSkill::new, UseSkill::skill);

        @Override
        public Type<UseSkill> type() {
            return TYPE;
        }
    }

    /** Server to client: progress and remaining cooldown ticks, for the HUD. */
    public record Sync(Cultivation data, List<Integer> cooldowns) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = payloadType("sync");
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.fromCodec(Cultivation.CODEC), Sync::data,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Sync::cooldowns,
                Sync::new);

        @Override
        public Type<Sync> type() {
            return TYPE;
        }
    }

    /** Last state received by the client. */
    public static volatile Sync client;

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(UseSkill.TYPE, UseSkill.CODEC, (payload, context) -> {
            Skills.Skill[] all = Skills.Skill.values();
            if (payload.skill() == -2) Artifact.toggle(context.player());
            else if (payload.skill() == -1) Skills.weaponArt(context.player());
            else if (payload.skill() >= 0 && payload.skill() < all.length) Skills.activate(context.player(), all[payload.skill()]);
        });
        registrar.playToClient(Sync.TYPE, Sync.CODEC, (payload, context) -> client = payload);
        VoidEclipse.payloads(registrar);
        VoidStep.payloads(registrar);
        Progression.payloads(registrar);
        Guard.payloads(registrar);
        Talents.payloads(registrar);
        ThunderLord.payloads(registrar);
        AzureTiger.payloads(registrar);
        Suruhtra.payloads(registrar);
        CelestialSpells.payloads(registrar);
        NirvanaBossEntity.payloads(registrar);
        GhostDevil.payloads(registrar);
        Choreo.payloads(registrar);
        Tribulation.payloads(registrar);
        QiCondensation.payloads(registrar);
        HuntingStar.payloads(registrar);
        Intent.payloads(registrar);
        DaoPath.payloads(registrar);
        SpiritualSense.payloads(registrar);
        Formations.payloads(registrar);
        MadnessSystem.payloads(registrar);
        LoreSites.payloads(registrar);
        AscensionPassage.payloads(registrar);
    }

    public static void sync(Player player) {
        // bots and test players have connections that never agreed to receive the mod's messages
        if (!(player instanceof ServerPlayer server) || server.connection == null
                || !server.connection.hasChannel(Sync.TYPE)) return;
        Cultivation c = Cultivation.of(player);
        List<Integer> cooldowns = new ArrayList<>();
        for (long ready : c.readyAt) cooldowns.add((int) Math.max(0, ready - player.level().getGameTime()));
        PacketDistributor.sendToPlayer(server, new Sync(c, cooldowns));
    }
}

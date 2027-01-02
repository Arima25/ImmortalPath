package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The pulse of spiritual sense: a single wave that names what is hostile, what is valuable and what is far above
 * the sender. Looked once, on the key press; nothing is scanned between pulses.
 */
public class SpiritualSense {
    public static final int BASIC = 24, WIDE = 48, COST = 6, COOLDOWN = 160;
    private static final int TALL = 16, MOST_FOES = 40, MOST_GLINTS = 64;

    /** Herbs, spirit stone veins, seals and formation flags. */
    public static final TagKey<Block> GLINTS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "sense_glints"));

    public static final DeferredBlock<DropExperienceBlock> SPIRIT_STONE_ORE = SectContent.BLOCKS.registerBlock(
            "spirit_stone_ore", p -> new DropExperienceBlock(UniformInt.of(2, 5), p),
            BlockBehaviour.Properties.of().strength(3f, 3f).requiresCorrectToolForDrops().sound(SoundType.STONE)
                    .lightLevel(s -> 3));

    /** Loading this class registers the ore. */
    static void register() {
        SectContent.ITEMS.registerSimpleBlockItem(SPIRIT_STONE_ORE);
    }

    private static final Map<UUID, Long> READY = new HashMap<>();

    /** How far this cultivator's sense reaches; 0 before the Five Energies. */
    public static int reach(Cultivation c) {
        if (c.realm().ordinal() < RealmTier.FIVE_ENERGIES.ordinal()
                && !(c.realm() == RealmTier.THREE_FLOWERS && TeaDao.has(c, TeaDao.Tea.SKY))) return 0;
        return (c.awakened ? WIDE : BASIC) + DaoPath.senseBonus(c) + QiCondensation.sense(c) + (TeaDao.keen(c) ? 12 : 0);
    }

    /** A thing found, and whether it stands a realm above the one looking. */
    public record Foe(int id, boolean above, boolean dread) {}

    /** From this far the Sealed Celestial is felt, however short the sense that is sent out. */
    static final int DREAD = 120;

    public record Result(float reach, List<Foe> foes, List<BlockPos> glints) {
        public boolean danger() {
            return foes.stream().anyMatch(Foe::above);
        }
    }

    /** What a pulse from this player would find. */
    static Result look(ServerPlayer player, int reach) {
        ServerLevel level = player.serverLevel();
        Cultivation c = Cultivation.of(player);
        List<Foe> foes = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach),
                e -> e != player && e.isAlive() && (e instanceof Enemy || Threat.of(e) != null)
                        && e.distanceToSqr(player) <= reach * reach)) {
            Threat.Entry threat = Threat.of(e);
            if (e instanceof NirvanaBossEntity) continue;
            foes.add(new Foe(e.getId(), threat != null && threat.realm().ordinal() > c.rank(), false));
            if (foes.size() >= MOST_FOES) break;
        }
        for (NirvanaBossEntity boss : level.getEntitiesOfClass(NirvanaBossEntity.class, player.getBoundingBox().inflate(DREAD),
                e -> e.isAlive() && e.distanceToSqr(player) <= DREAD * DREAD)) foes.add(new Foe(boss.getId(), true, true));
        return new Result(reach, foes, glints(level, player.blockPosition(), reach));
    }

    /** Walks only the chunk sections that hold something worth sensing. */
    private static List<BlockPos> glints(ServerLevel level, BlockPos from, int reach) {
        List<BlockPos> found = new ArrayList<>();
        int low = Math.max(level.getMinBuildHeight(), from.getY() - TALL);
        int high = Math.min(level.getMaxBuildHeight() - 1, from.getY() + TALL);
        for (int cx = (from.getX() - reach) >> 4; cx <= (from.getX() + reach) >> 4; cx++) {
            for (int cz = (from.getZ() - reach) >> 4; cz <= (from.getZ() + reach) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int sy = low >> 4; sy <= high >> 4; sy++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(GLINTS))) continue;
                    for (int x = 0; x < 16; x++) {
                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                BlockState state = section.getBlockState(x, y, z);
                                if (!state.is(GLINTS)) continue;
                                BlockPos pos = new BlockPos(SectionPos.sectionToBlockCoord(cx, x),
                                        SectionPos.sectionToBlockCoord(sy, y), SectionPos.sectionToBlockCoord(cz, z));
                                if (pos.getY() < low || pos.getY() > high || pos.distSqr(from) > reach * reach) continue;
                                found.add(pos);
                                if (found.size() >= MOST_GLINTS) return found;
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    /** Sends out a pulse if the player's realm, breath and qi allow. */
    public static boolean pulse(ServerPlayer player) {
        Cultivation c = Cultivation.of(player);
        int reach = DeepSeaSystem.range(player,reach(c));
        if (reach == 0) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.sense_locked"), true);
            return false;
        }
        long now = player.level().getGameTime();
        if (now < READY.getOrDefault(player.getUUID(), 0L)) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.sense_wait"), true);
            return false;
        }
        if (c.energy < COST) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.sense_no_qi"), true);
            return false;
        }
        c.energy -= COST;
        READY.put(player.getUUID(), now + COOLDOWN);
        Result result = look(player, reach);
        AncientForceSystem.observe(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.PLAYERS, 1.2f, 0.7f);
        if (result.danger()) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.sense_danger"), true);
        }
        if (player.connection != null && player.connection.hasChannel(Pulse.TYPE)) {
            PacketDistributor.sendToPlayer(player, new Pulse(result));
        }
        Network.sync(player);
        return true;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        READY.remove(event.getEntity().getUUID());
    }

    // ---- network ----

    public record Sense() implements CustomPacketPayload {
        public static final Type<Sense> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "sense"));
        public static final StreamCodec<ByteBuf, Sense> CODEC = StreamCodec.unit(new Sense());

        @Override
        public boolean equals(Object other) {
            return other instanceof Sense;
        }

        @Override
        public int hashCode() {
            return 3;
        }

        @Override
        public Type<Sense> type() {
            return TYPE;
        }
    }

    public record Pulse(Result result) implements CustomPacketPayload {
        public static final Type<Pulse> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "sense_pulse"));
        public static final StreamCodec<FriendlyByteBuf, Pulse> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeFloat(p.result.reach);
            buf.writeCollection(p.result.foes, (b, foe) -> {
                b.writeInt(foe.id);
                b.writeBoolean(foe.above);
                b.writeBoolean(foe.dread);
            });
            buf.writeCollection(p.result.glints, (b, pos) -> b.writeLong(pos.asLong()));
        }, buf -> new Pulse(new Result(buf.readFloat(),
                buf.readList(b -> new Foe(b.readInt(), b.readBoolean(), b.readBoolean())),
                buf.readList(b -> BlockPos.of(b.readLong())))));

        @Override
        public Type<Pulse> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToServer(Sense.TYPE, Sense.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) pulse(player);
        });
        registrar.playToClient(Pulse.TYPE, Pulse.CODEC, (payload, context) -> SpiritualSenseClient.pulse(payload.result()));
    }
}

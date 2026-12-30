package com.immortalpath;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Five Energies Converging at the Origin: stillness beside the elements, three of the five before the seal works. */
public class ElementalRite {
    public enum Element { METAL, WOOD, WATER, FIRE, EARTH }

    public static final int NEEDED = 3;
    /** Seconds of stillness before the elements nearby answer. */
    private static final int SECONDS = 5;

    private static final Map<UUID, Integer> STILL = new HashMap<>();

    public static int count(Cultivation c) {
        return Integer.bitCount(c.social.rites);
    }

    public static boolean lit(Cultivation c, Element element) {
        return (c.social.rites & bit(element)) != 0;
    }

    /** Called once a second. */
    static void tick(Player player, boolean meditating) {
        Cultivation c = Cultivation.of(player);
        if (!meditating || c.realm() != RealmTier.THREE_FLOWERS || count(c) >= Element.values().length) {
            STILL.remove(player.getUUID());
            return;
        }
        if (STILL.merge(player.getUUID(), 1, Integer::sum) < SECONDS) return;
        STILL.remove(player.getUUID());
        attune(player);
    }

    /** Lights every element that is close at hand and not yet lit. */
    static void attune(Player player) {
        Cultivation c = Cultivation.of(player);
        int found = near(player) & ~c.social.rites;
        if (found == 0) return;
        for (Element element : Element.values()) {
            if ((found & bit(element)) == 0) continue;
            c.social.rites |= bit(element);
            player.displayClientMessage(Component.translatable("msg.immortalpath.rite_lit",
                    Component.translatable("element.immortalpath." + element.name().toLowerCase(Locale.ROOT)),
                    count(c)), false);
            Progression.insight(player, 5);
            player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                    1.5f, 0.8f + element.ordinal() * 0.15f);
        }
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.2, player.getZ(), 30, 0.7, 0.6,
                    0.7, 0.02);
        }
        Network.sync(player);
    }

    /** The elements in reach, as bits. A small box, looked at once a rite. */
    static int near(Player player) {
        var level = player.level();
        BlockPos at = player.blockPosition();
        int found = 0;
        var biome = level.getBiome(at);
        if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE)) {
            found |= bit(Element.WOOD);
        }
        if (level.isRainingAt(at.above())) found |= bit(Element.WATER);
        BlockState under = level.getBlockState(at.below());
        if (at.getY() < 50 || at.getY() > 100 && (under.is(BlockTags.BASE_STONE_OVERWORLD) || under.is(BlockTags.TERRACOTTA))) {
            found |= bit(Element.EARTH);
        }
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 3, 4))) {
            BlockState state = level.getBlockState(pos);
            found |= elements(state);
            // the cave abode lies too high for deep earth, so its earth stone stands in
            if (state.is(Blocks.PACKED_MUD) && Artifact.inside(player)) found |= bit(Element.EARTH);
        }
        return found;
    }

    static int elements(BlockState state) {
        int found = 0;
        if (state.is(Blocks.IRON_BLOCK) || state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.COPPER_BLOCK)
                || state.is(Blocks.IRON_BARS) || state.is(BlockTags.ANVIL)) found |= bit(Element.METAL);
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(Blocks.BAMBOO)) found |= bit(Element.WOOD);
        if (state.getFluidState().is(FluidTags.WATER)) found |= bit(Element.WATER);
        if (state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.MAGMA_BLOCK)
                || state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)
                || state.getBlock() instanceof AbstractFurnaceBlock && state.getValue(AbstractFurnaceBlock.LIT)) {
            found |= bit(Element.FIRE);
        }
        return found;
    }

    static int bit(Element element) {
        return 1 << element.ordinal();
    }
}

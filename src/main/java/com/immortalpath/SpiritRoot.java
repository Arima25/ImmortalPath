package com.immortalpath;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/**
 * The spirit root arrives in Qi Condensation asleep. Whichever element a cultivator sits with longest wakes it, and it is
 * that element for the rest of this life. What belongs to an element is what {@link ElementalRite} says, weighed here.
 */
final class SpiritRoot {
    /** What one element must gather before the root wakes. Poor ground gives 1 a second, the richest 3. */
    static final int NEEDED = 180;
    /** Below this a place has no element to speak of. */
    static final int FAINT = 6;
    static final int RICH = 20;
    private static final int RICHEST = 60;
    /** Seconds between looks at the land. */
    private static final int LOOK = 2;
    static final int[] COLOURS = {0xE8E0C0, 0x5CC46A, 0x4AA8F0, 0xFF6A38, 0xC89858};

    private SpiritRoot() {}

    static boolean asleep(Cultivation c) {
        return c.awakened && c.root == 0;
    }

    static Component name(ElementalRite.Element element) {
        return Component.translatable("root.immortalpath." + element.name().toLowerCase(Locale.ROOT)).withColor(COLOURS[element.ordinal()]);
    }

    /** The element that has gathered most so far, or null while nothing has. */
    static ElementalRite.Element leaning(Cultivation c) {
        int best = -1;
        for (int i = 0; i < c.social.way.attuned.length; i++) {
            if (c.social.way.attuned[i] > 0 && (best < 0 || c.social.way.attuned[i] > c.social.way.attuned[best])) best = i;
        }
        return best < 0 ? null : ElementalRite.Element.values()[best];
    }

    static int percent(Cultivation c, ElementalRite.Element element) {
        return Math.min(100, c.social.way.attuned[element.ordinal()] * 100 / NEEDED);
    }

    /** Called once a second. */
    static void tick(Player player, boolean meditating) {
        if (!meditating || !asleep(Cultivation.of(player)) || player.tickCount / 20 % LOOK != 0) return;
        sit(player, LOOK);
    }

    /** So many seconds of stillness here. */
    static void sit(Player player, int seconds) {
        Cultivation c = Cultivation.of(player);
        int[] pull = pull(player), gathered = c.social.way.attuned;
        int best = 0;
        for (int i = 1; i < pull.length; i++) {
            if (pull[i] > pull[best] || pull[i] == pull[best] && gathered[i] > gathered[best]) best = i;
        }
        if (pull[best] < FAINT) {
            Progression.tell(player, "root_nothing");
            return;
        }
        ElementalRite.Element element = ElementalRite.Element.values()[best];
        gathered[best] = Math.min(NEEDED, gathered[best] + seconds * (pull[best] >= RICHEST ? 3 : pull[best] >= RICH ? 2 : 1));
        motes(player, element, 10, 1.6);
        if (gathered[best] >= NEEDED) {
            wake(player, element);
            return;
        }
        player.displayClientMessage(Component.translatable("msg.immortalpath.root_gathers", name(element), percent(c, element)), true);
    }

    static void wake(Player player, ElementalRite.Element element) {
        Cultivation c = Cultivation.of(player);
        c.root = element.ordinal() + 1;
        QiCondensation.begin(c);
        c.energy = c.maxEnergy();
        player.displayClientMessage(Component.translatable("msg.immortalpath.root_wakes", name(element)), false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.5f, 0.7f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.2f);
        motes(player, element, 80, 2.4);
        Network.sync(player);
    }

    static void motes(Player player, ElementalRite.Element element, int count, double wide) {
        if (!(player.level() instanceof ServerLevel level)) return;
        int colour = COLOURS[element.ordinal()];
        var dust = new DustParticleOptions(new Vector3f((colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f, (colour & 255) / 255f), 1);
        level.sendParticles(dust, player.getX(), player.getY() + 0.7, player.getZ(), count, wide / 2, 0.5, wide / 2, 0);
    }

    /** How strongly each element speaks here. A small box, looked at every other second of meditation. */
    static int[] pull(Player player) {
        int[] pull = new int[ElementalRite.Element.values().length];
        var level = player.level();
        BlockPos at = player.blockPosition();
        boolean abode = Artifact.inside(player);
        int stone = 0;
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 3, 4))) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (state.is(BeastStarBlocks.TOTEM.get())) pull[ElementalRite.Element.EARTH.ordinal()] += 6;
            if (state.is(BeastStarBlocks.HEART.get()) || state.is(BeastStarBlocks.LOG.get()))
                pull[ElementalRite.Element.WOOD.ordinal()] += 2;
            if (state.is(BeastStarBlocks.ORE.get()) || state.is(BlockTags.IRON_ORES) || state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.COPPER_ORES)) {
                pull[ElementalRite.Element.METAL.ordinal()] += 8;
                continue;
            }
            if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.TERRACOTTA)) stone++;
            // the cave abode has no mountain round it, so its earth stone stands in
            if (abode && state.is(Blocks.PACKED_MUD)) pull[ElementalRite.Element.EARTH.ordinal()] += 6;
            int found = ElementalRite.elements(state);
            if (found == 0) continue;
            for (ElementalRite.Element element : ElementalRite.Element.values()) {
                if ((found & ElementalRite.bit(element)) != 0) pull[element.ordinal()] += weight(element, state);
            }
        }
        // a cave or a mountain speaks of earth; a paved floor does not
        pull[ElementalRite.Element.EARTH.ordinal()] += stone / 16;
        var biome = level.getBiome(at);
        if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE)) {
            pull[ElementalRite.Element.WOOD.ordinal()] += FAINT;
        }
        if (level.isRainingAt(at.above())) pull[ElementalRite.Element.WATER.ordinal()] += FAINT;
        return pull;
    }

    private static int weight(ElementalRite.Element element, BlockState state) {
        return switch (element) {
            case METAL -> state.is(Blocks.IRON_BARS) ? 1 : 6;
            // one hearth is enough to sit by; lava is counted by the block
            case FIRE -> state.getBlock() instanceof CampfireBlock || state.getBlock() instanceof AbstractFurnaceBlock ? 7 : 2;
            default -> 1;
        };
    }
}

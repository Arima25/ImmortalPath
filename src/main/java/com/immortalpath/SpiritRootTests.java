package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The sleeping spirit root, and what wakes it. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class SpiritRootTests {
    private static ServerPlayer sleeper(GameTestHelper helper) {
        ServerPlayer p = Tests.serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Progression.setRealm(p, RealmTier.QI_CONDENSATION);
        return p;
    }

    private static void lay(GameTestHelper helper, Block block, int count) {
        for (int i = 0; i < 5; i++) helper.setBlock(new BlockPos(2 + i, 2, 6), i < count ? block : Blocks.AIR);
    }

    @GameTest(template = "empty")
    public static void theRootWakesAsWhatItSatBeside(GameTestHelper helper) {
        ServerPlayer p = sleeper(helper);
        Cultivation c = Cultivation.of(p);
        helper.assertTrue(SpiritRoot.asleep(c) && SpiritRoot.leaning(c) == null, "it comes asleep");
        SpiritRoot.sit(p, 20);
        helper.assertTrue(SpiritRoot.leaning(c) == null, "bare ground says nothing to it");

        lay(helper, Blocks.ANVIL, 2);
        SpiritRoot.sit(p, 20);
        helper.assertTrue(SpiritRoot.leaning(c) == ElementalRite.Element.METAL, "two anvils speak of metal");
        int metal = c.social.way.attuned[0];
        lay(helper, Blocks.MAGMA_BLOCK, 5);
        SpiritRoot.sit(p, SpiritRoot.NEEDED - 1);
        helper.assertTrue(c.root == 0 && c.social.way.attuned[0] == metal, "nothing is lost by moving, nor woken early");
        helper.assertTrue(SpiritRoot.leaning(c) == ElementalRite.Element.FIRE, "the longest sat with leads");
        SpiritRoot.sit(p, 1);
        helper.assertTrue(c.root == ElementalRite.Element.FIRE.ordinal() + 1, "and wakes it");
        lay(helper, Blocks.ANVIL, 5);
        SpiritRoot.tick(p, true);
        helper.assertTrue(!SpiritRoot.asleep(c) && c.root == ElementalRite.Element.FIRE.ordinal() + 1 && c.social.way.attuned[0] == metal, "for good");
        p.getServer().getPlayerList().remove(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void whatTheRootHasGatheredIsSavedUntilTheNextLife(GameTestHelper helper) {
        ServerPlayer p = sleeper(helper);
        Cultivation c = Cultivation.of(p);
        c.social.way.attuned[2] = 77;
        var saved = Cultivation.CODEC.encodeStart(NbtOps.INSTANCE, c).getOrThrow();
        Cultivation back = Cultivation.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(back.social.way.attuned[2] == 77 && SpiritRoot.asleep(back), "kept by a save");
        c.root = 3;
        Cultivation next = c.regressed();
        helper.assertTrue(next.root == 0 && next.social.way.attuned[2] == 0, "but not by a new life");
        p.getServer().getPlayerList().remove(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aRichPlaceWakesItFaster(GameTestHelper helper) {
        ServerPlayer p = sleeper(helper);
        lay(helper, Blocks.COPPER_ORE, 1);
        int poor = SpiritRoot.pull(p)[0];
        lay(helper, Blocks.COPPER_ORE, 5);
        int rich = SpiritRoot.pull(p)[0];
        helper.assertTrue(poor == 8 && rich == 40, "ore is counted: " + poor + ", " + rich);
        SpiritRoot.sit(p, 10);
        helper.assertTrue(Cultivation.of(p).social.way.attuned[0] == 20, "and twice as much gathers");
        lay(helper, Blocks.AIR, 0);
        p.getServer().getPlayerList().remove(p);
        helper.succeed();
    }
}

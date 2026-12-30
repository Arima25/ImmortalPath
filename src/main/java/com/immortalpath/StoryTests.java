package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The story's chapters, the Chronicle, lore tablets and what past lives leave. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class StoryTests {
    private static Player player(GameTestHelper helper) {
        return helper.makeMockPlayer(GameType.SURVIVAL);
    }

    @GameTest(template = "empty")
    public static void theChaptersFollowTheRoad(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        StoryArc.update(p);
        helper.assertTrue(c.story.chapter == 0 && c.story.knows(StoryArc.Entry.CHAPTER_0), "a mortal's first chapter");
        for (int realm = 1; realm <= 3; realm++) {
            c.realm = realm;
            StoryArc.update(p);
            helper.assertTrue(c.story.chapter == realm, "realm " + realm + " gave chapter " + c.story.chapter);
        }
        helper.assertFalse(StoryArc.cross(p), "no mortal passes the gate");
        c.awakened = true;
        StoryArc.update(p);
        helper.assertTrue(c.story.chapter == 4, "tribulation passed, was " + c.story.chapter);
        helper.assertTrue(StoryArc.cross(p), "through the gate");
        helper.assertTrue(c.story.chapter == 5 && c.story.knows(StoryArc.Entry.CHAPTER_5), "the last chapter");
        helper.assertFalse(StoryArc.cross(p), "once a life");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theChronicleOutlivesTheBody(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        c.realm = 2;
        StoryArc.update(p);
        c.story.read |= 1 << StoryArc.Entry.LOOM.ordinal();
        c.story.met = 1 << PastLifeEcho.Boss.LOOM.ordinal();
        Cultivation next = c.regressed();
        helper.assertTrue(next.story.chapter == 0, "a new life starts the story again");
        helper.assertTrue(next.story.knows(StoryArc.Entry.LOOM) && next.story.knows(StoryArc.Entry.CHAPTER_2),
                "what was read is kept");
        helper.assertTrue(next.story.remembered == c.story.met && next.story.met == 0, "the face is remembered");
        var saved = Cultivation.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, next).getOrThrow();
        Cultivation loaded = Cultivation.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(loaded.story.read == next.story.read && loaded.story.remembered == next.story.remembered,
                "and saved");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aTabletTeachesOnlyOnce(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        BlockPos at = new BlockPos(4, 2, 4);
        helper.setBlock(at, LoreSites.stele(StoryArc.Entry.THUNDER));
        BlockPos abs = helper.absolutePos(at);
        var hit = new BlockHitResult(Vec3.atCenterOf(abs), net.minecraft.core.Direction.UP, abs, false);
        helper.getBlockState(at).useWithoutItem(helper.getLevel(), p, hit);
        helper.assertTrue(c.story.knows(StoryArc.Entry.THUNDER), "written into the Chronicle");
        int taught = c.training;
        helper.assertTrue(taught > 0, "the first reading teaches");
        helper.getBlockState(at).useWithoutItem(helper.getLevel(), p, hit);
        helper.assertTrue(c.training == taught, "the second does not");
        helper.assertFalse(StoryArc.read(p, StoryArc.Entry.THUNDER), "nor any later");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aGreatFoeHalfRemembers(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        var tiger = helper.spawnWithNoFreeWill(Foes.LOOM_ELDER.get(), new BlockPos(2, 2, 2));
        helper.assertFalse(PastLifeEcho.meet(tiger, p), "a stranger is not remembered");
        helper.assertTrue((c.story.met & 1 << PastLifeEcho.Boss.LOOM.ordinal()) != 0, "but is now");
        c.story.slain = 1 << PastLifeEcho.Boss.LOOM.ordinal();
        helper.assertTrue(PastLifeEcho.meet(tiger, p), "one he once killed");
        helper.assertFalse(PastLifeEcho.meet(tiger, p), "said once");
        tiger.discard();
        var again = helper.spawnWithNoFreeWill(Foes.LOOM_ELDER.get(), new BlockPos(5, 2, 5));
        again.setTarget(p);
        helper.assertTrue(again.getPersistentData().getBoolean("immortalpath_echo_" + p.getUUID()),
                "taking a target is enough to speak");
        again.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aDeathLeavesAnEpitaph(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        c.realm = 2;
        helper.setBlock(new BlockPos(4, 2, 4), Blocks.AIR);
        BlockPos death = helper.absolutePos(new BlockPos(4, 2, 4));
        BlockPos at = PastLifeEcho.raise(helper.getLevel(), death, c,
                net.minecraft.network.chat.Component.literal("a tiger"));
        helper.assertTrue(at != null && !at.equals(death), "beside the grave's place");
        var stele = (PastLifeEcho.SteleEntity) helper.getLevel().getBlockEntity(at);
        String words = PastLifeEcho.epitaph(stele, helper.getLevel().registryAccess()).getString();
        helper.assertTrue(stele.realm == 2 && words.contains("tiger") || stele.killer.contains("tiger"),
                "who and how far: " + words);
        helper.getLevel().removeBlock(at, false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everyLoreSiteHoldsATablet(GameTestHelper helper) {
        BlockPos centre = helper.absolutePos(new BlockPos(4, 60, 4));
        var level = helper.getLevel();
        for (LoreSites.Kind kind : LoreSites.Kind.values()) {
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-6, -1, -6), centre.offset(6, -1, 6))) {
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
            LoreSites.raise(level, kind, centre, (x, z) -> centre.getY(), level.getRandom());
            int tablets = 0;
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-6, -1, -6), centre.offset(6, 10, 6))) {
                if (level.getBlockState(pos).is(LoreSites.STELE.get())) tablets++;
            }
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-6, -1, -6), centre.offset(6, 10, 6))) {
                if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container box) box.clearContent();
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            helper.assertTrue(tablets == 1, kind + " has " + tablets + " tablets");
        }
        helper.succeed();
    }
}

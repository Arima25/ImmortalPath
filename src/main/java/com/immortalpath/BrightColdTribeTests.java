package com.immortalpath;

import com.immortalpath.BrightColdFactions.Tribe;
import com.immortalpath.BrightColdFactions.Verdict;
import com.immortalpath.BrightColdFolk.Race;
import com.immortalpath.BrightColdFolk.Role;
import com.mojang.serialization.JsonOps;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Dragon Veins, the three tribes and the Ascender Inspection. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class BrightColdTribeTests {
    private static ServerPlayer mortal(GameTestHelper helper) {
        ServerPlayer player = Tests.serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    @GameTest(template = "empty")
    public static void theStormThinsTheElementsButNotTheBlade(GameTestHelper helper) {
        helper.assertTrue(DragonVeinZone.at(0, 0) == DragonVeinZone.Type.CELESTIAL, "the centre is Heaven's");
        helper.assertTrue(DragonVeinZone.at(0, 1200) == DragonVeinZone.Type.BEAST_BLOOD, "the south is the Earth Tribe's");
        helper.assertTrue(DragonVeinZone.at(0, 2200) == DragonVeinZone.Type.CHAOS_HEART, "past the rim is chaos");

        Cultivation c = new Cultivation();
        var elemental = Arrays.stream(Skills.Skill.values()).filter(Skills.Skill::lightning).findFirst().orElseThrow();
        var body = Skills.Skill.QUARRY_PALM;
        helper.assertTrue(DragonVeinZone.regenFactor(c, DragonVeinZone.Type.CELESTIAL) > 1, "celestial qi is rich");
        helper.assertTrue(DragonVeinZone.regenFactor(c, DragonVeinZone.Type.CHAOS_HEART) < 1, "the storm starves the unready");
        helper.assertTrue(DragonVeinZone.thwarted(c, DragonVeinZone.Type.CHAOS_HEART, elemental), "and thins their lightning");
        helper.assertFalse(DragonVeinZone.thwarted(c, DragonVeinZone.Type.CHAOS_HEART, body), "a palm is a palm anywhere");
        helper.assertFalse(DragonVeinZone.thwarted(c, DragonVeinZone.Type.CELESTIAL, elemental), "the stable realm thins nothing");

        c.social.way.dao = DaoPath.Path.HEART.ordinal() + 1;
        helper.assertTrue(DragonVeinZone.regenFactor(c, DragonVeinZone.Type.CHAOS_HEART) == 1, "the Heart path breathes the storm");
        helper.assertFalse(DragonVeinZone.thwarted(c, DragonVeinZone.Type.CHAOS_HEART, elemental), "and keeps its arts");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crossingAVeinIsNoticedAndChangesTheQi(GameTestHelper helper) {
        ServerPlayer player = mortal(helper);
        Cultivation c = Cultivation.of(player);
        helper.assertTrue(DragonVeinZone.enter(player, DragonVeinZone.Type.CELESTIAL), "the first vein is news");
        helper.assertFalse(DragonVeinZone.enter(player, DragonVeinZone.Type.CELESTIAL), "staying is not");
        float before = DragonVeinZone.regenFactor(c, c.vein);
        helper.assertTrue(DragonVeinZone.enter(player, DragonVeinZone.Type.BEAST_BLOOD), "crossing is");
        helper.assertTrue(c.vein == DragonVeinZone.Type.BEAST_BLOOD && DragonVeinZone.regenFactor(c, c.vein) != before, "and the qi changes with it");
        helper.assertTrue(DragonVeinZone.Type.BEAST_BLOOD.notice().getContents() instanceof TranslatableContents said
                && said.getKey().equals("msg.immortalpath.vein_beast_blood"), "with its own notice");
        helper.assertFalse(DragonVeinZone.enter(player, null), "leaving the realm says nothing");
        helper.assertTrue(DragonVeinZone.enter(player, DragonVeinZone.Type.BEAST_BLOOD), "but coming back is announced");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void eachTribeKeepsItsOwnCount(GameTestHelper helper) {
        ServerPlayer player = mortal(helper);
        Cultivation c = Cultivation.of(player);
        BrightColdFactions.change(player, Tribe.HEAVEN, 150);
        helper.assertTrue(c.tribes.standing(Tribe.HEAVEN) == 150 && c.tribes.standing(Tribe.EARTH) == 0 && c.tribes.standing(Tribe.HEART) == 0, "one at a time");
        helper.assertTrue(BrightColdFactions.rank(150).equals("guest"), "a guest");
        BrightColdFactions.slew(player, Tribe.HEAVEN);
        helper.assertTrue(c.tribes.standing(Tribe.HEAVEN) == 90 && c.tribes.standing(Tribe.EARTH) == 20 && c.tribes.standing(Tribe.HEART) == 0, "a death is remembered");
        BrightColdFactions.change(player, Tribe.HEART, -5000);
        helper.assertTrue(c.tribes.standing(Tribe.HEART) == -BrightColdFactions.LIMIT, "and bounded");

        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
        var saved = Cultivation.CODEC.encodeStart(ops, c);
        Cultivation back = Cultivation.CODEC.parse(ops, saved.getOrThrow()).getOrThrow();
        helper.assertTrue(back.tribes.standing(Tribe.HEAVEN) == 90 && back.tribes.standing(Tribe.EARTH) == 20
                && back.tribes.standing(Tribe.HEART) == -BrightColdFactions.LIMIT, "all three are saved");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theInspectorsSuspectTheVoidTouched(GameTestHelper helper) {
        ServerPlayer player = mortal(helper);
        Cultivation c = Cultivation.of(player);
        helper.assertTrue(BrightColdFactions.judge(player) == Verdict.CLEAR, "a clean ascender");
        c.passage.arrived = 1;
        helper.assertTrue(BrightColdFactions.judge(player) == Verdict.SURTR, "one who outran Surtr");
        c.social.karma = Karma.PATH;
        helper.assertTrue(BrightColdFactions.judge(player) == Verdict.CLEAR, "unless their merit speaks for them");
        c.social.karma = -Karma.PATH;
        helper.assertTrue(BrightColdFactions.judge(player) == Verdict.TAINTED, "a demonic road");
        c.social.karma = 0;
        player.getInventory().setItem(0, new ItemStack(SoulBanner.BANNER.get()));
        helper.assertTrue(BrightColdFactions.judge(player) == Verdict.TAINTED, "a Void-touched relic");

        BrightColdFactions.inspect(player);
        helper.assertTrue(c.tribes.inspection == BrightColdFactions.WARNED, "warned first");
        double x = player.getX(), y = player.getY(), z = player.getZ();
        player.moveTo(0, y, 0);
        helper.assertFalse(BrightColdFactions.hostile(player, Tribe.HEAVEN), "no blade yet");
        c.tribes.deadline = 0;
        BrightColdFactions.patience(player);
        helper.assertTrue(c.tribes.inspection == BrightColdFactions.HUNTED && BrightColdFactions.hostile(player, Tribe.HEAVEN), "then hunted");
        helper.assertFalse(BrightColdFactions.hostile(player, Tribe.EARTH), "by Heaven alone");
        player.moveTo(0, y, 1200);
        helper.assertFalse(BrightColdFactions.hostile(player, Tribe.HEAVEN), "past the Dragon Vein border they let go");
        player.moveTo(x, y, z);

        helper.assertFalse(BrightColdFactions.payToll(player), "the toll cannot be paid with nothing");
        player.getInventory().setItem(1, new ItemStack(SectReputation.SPIRIT_STONE.get(), 40));
        helper.assertTrue(BrightColdFactions.payToll(player) && c.tribes.inspection == BrightColdFactions.PASSED, "paid and passed");
        helper.assertTrue(player.getInventory().countItem(SectReputation.SPIRIT_STONE.get()) == 40 - BrightColdFactions.toll(Verdict.TAINTED), "at the Void-touched price");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theTribesPeopleStandAtFoundationAndAbove(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        BrightColdFolk guard = BrightColdFolk.spawn(level, at, Race.ASURA, Role.GUARD);
        BrightColdFolk champion = BrightColdFolk.spawn(level, at, Race.DRAGON, Role.CHAMPION);
        BrightColdFolk keeper = BrightColdFolk.spawn(level, at, Race.HUMAN, Role.GUARDIAN);
        helper.assertTrue(guard.threat().realm() == RealmTier.FOUNDATION_ESTABLISHMENT && guard.tribe() == Tribe.HEAVEN, "a common guard");
        helper.assertTrue(champion.threat().realm() == RealmTier.CORE_FORMATION && champion.tribe() == Tribe.EARTH, "an elite");
        helper.assertTrue(keeper.threat().realm() == RealmTier.ASCENDANT, "the guardian of the realm");

        ServerPlayer player = mortal(helper);
        Cultivation c = Cultivation.of(player);
        float health = keeper.getHealth();
        helper.assertFalse(keeper.hurt(level.damageSources().playerAttack(player), 1000), "nothing here touches the guardian");
        helper.assertTrue(keeper.getHealth() == health, "not at all");
        helper.assertFalse(BrightColdFactions.respected(c), "the Earth Tribe has not heard of them");
        champion.die(level.damageSources().playerAttack(player));
        helper.assertTrue(c.tribes.champion && BrightColdFactions.respected(c) && c.tribes.standing(Tribe.EARTH) == 250, "beating the champion earns respect");

        guard.discard();
        champion.discard();
        keeper.discard();
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void thePalaceAndTheSeatsAreBuiltOnGround(GameTestHelper helper) {
        for (BlockPos place : new BlockPos[]{BrightColdOutposts.STELE_AT, BrightColdOutposts.BEACONS.get(0)}) {
            var built = BrightColdTests.furnished(place.getX() >> 4, place.getZ() >> 4);
            helper.assertTrue(built.containsKey(place), "built at " + place.toShortString());
        }
        for (var seat : BrightColdOutposts.Seat.values()) {
            BlockPos at = seat.at();
            helper.assertTrue(BrightColdDimension.height(at.getX(), at.getZ()) > 10, seat + " stands on ground");
            DragonVeinZone.Type held = seat.ordinal() < 3 ? DragonVeinZone.Type.CELESTIAL : DragonVeinZone.Type.BEAST_BLOOD;
            helper.assertTrue(DragonVeinZone.at(at.getX(), at.getZ()) == held, seat + " stands in its tribe's vein");
        }
        helper.succeed();
    }
}

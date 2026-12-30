package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Sects, rumors, wanderers, karma and the heart demon. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class FactionTests {
    @GameTest(template = "empty")
    public static void pledgingAndBetraying(GameTestHelper helper) {
        var p = Tests.serverPlayer(helper);
        Social s = Cultivation.of(p).social;
        helper.assertTrue(SectReputation.pledge(p, "cinder"), "a rogue may pledge");
        helper.assertTrue(s.sect.equals("cinder"), "sworn to the Cinder Gate");
        helper.assertTrue(SectReputation.rank(Cultivation.of(p), "cinder") == SectReputation.Rank.OUTER,
                "an outer disciple");
        helper.assertFalse(SectReputation.pledge(p, "frost"), "one sect at a time");
        helper.assertTrue(SectReputation.renounce(p), "and may leave");
        helper.assertTrue(s.sect.isEmpty() && s.reputation.get("cinder") == SectReputation.BETRAYED,
                "hated for it, got " + s.reputation.get("cinder"));
        helper.assertTrue(SectReputation.hostile(p, "cinder"), "and hunted");
        helper.assertTrue(s.karma < 0, "betrayal stains");
        helper.assertFalse(SectReputation.pledge(p, "cinder"), "they will not take a traitor back");
        p.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rivalsMindTheirRivalsFriends(GameTestHelper helper) {
        var p = Tests.serverPlayer(helper);
        Social s = Cultivation.of(p).social;
        SectReputation.add(p, "loom", 100);
        helper.assertTrue(s.reputation.get("loom") == 100, "the gain itself");
        helper.assertTrue(s.reputation.getOrDefault("ghost", 0) == -25, "Ghost Valley takes note");
        helper.assertTrue(s.reputation.getOrDefault("lantern", 0) == -25, "so does the Hollow Lantern");
        helper.assertTrue(s.reputation.getOrDefault("frost", 0) == 0, "allies do not mind");
        p.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rumorsPointTheWay(GameTestHelper helper) {
        helper.assertTrue(Wanderers.bearing(0, -10).equals("north"), "north is towards negative z");
        helper.assertTrue(Wanderers.bearing(10, 0).equals("east"), "east is towards positive x");
        helper.assertTrue(Wanderers.bearing(-10, 10).equals("southwest"), "and the corners");
        helper.assertTrue(Wanderers.band(100).equals("near") && Wanderers.band(5000).equals("very_far"), "distance");
        var p = Tests.serverPlayer(helper);
        Social s = Cultivation.of(p).social;
        Wanderers.record(p, "loom", 100, 200);
        Wanderers.record(p, "loom", 300, 400);
        helper.assertTrue(s.rumors.size() == 1 && s.rumors.get(0).x() == 300, "the newest word replaces the old");
        Wanderers.visit(p, SectCourt.Kind.LOOM);
        helper.assertTrue(s.rumors.isEmpty(), "no rumor is needed of a court you have stood in");
        p.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tendingTheInjured(GameTestHelper helper) {
        var p = Tests.serverPlayer(helper, false); // a creative hand spends nothing
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Folk patient = Folk.spawn(helper.getLevel(), at.east(), Folk.Role.INJURED, "frost");
        helper.assertTrue(patient != null, "an injured disciple");
        p.getAbilities().instabuild = false; // the test server hands out creative abilities
        ItemStack pill = new ItemStack(Wild.MENDING_PILL.get(), 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, pill);
        p.interactOn(patient, InteractionHand.MAIN_HAND);
        Social s = Cultivation.of(p).social;
        helper.assertTrue(s.reputation.getOrDefault("frost", 0) == 75, "their sect remembers, got " + s.reputation);
        helper.assertTrue(s.karma == 50, "a righteous deed, got " + s.karma);
        helper.assertTrue(p.getMainHandItem().getCount() == 1, "one pill spent");
        helper.assertTrue(patient.isRemoved(), "and they go on their way");
        p.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deedsMoveKarma(GameTestHelper helper) {
        var p = Tests.serverPlayer(helper);
        Social s = Cultivation.of(p).social;
        var villager = helper.spawn(EntityType.VILLAGER, new BlockPos(4, 2, 4));
        villager.hurt(p.damageSources().playerAttack(p), 1000);
        helper.assertTrue(s.karma == -60, "murder of a villager, got " + s.karma);
        p.getInventory().add(new ItemStack(SoulBanner.BANNER.get()));
        var pig = helper.spawn(EntityType.PIG, new BlockPos(5, 2, 4));
        pig.hurt(p.damageSources().playerAttack(p), 1000);
        helper.assertTrue(s.karma == -64, "a soul taken, got " + s.karma);
        p.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aTroubledHeartMustFaceItself(GameTestHelper helper) {
        var p = Tests.serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 2));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Cultivation c = Cultivation.of(p);
        c.training = RealmTier.MORTAL.comprehension;
        c.insight = RealmTier.MORTAL.insight;
        c.banner.demon = HeartDemon.TENSION;
        helper.assertFalse(Progression.meditate(p), "the heart is not still");
        helper.assertTrue(c.social.pendingRealm == RealmTier.THREE_FLOWERS.ordinal(), "the realm waits");
        var shadows = helper.getLevel().getEntitiesOfClass(HeartDemonEntity.class,new AABB(at).inflate(12),
                m -> m.owner().filter(p.getUUID()::equals).isPresent());
        helper.assertTrue(shadows.size() == 1, "one shadow rises, got " + shadows.size());
        shadows.get(0).hurt(p.damageSources().playerAttack(p), 10000);
        helper.assertTrue(c.realm() == RealmTier.THREE_FLOWERS && c.social.pendingRealm == 0,
                "slaying it completes the breakthrough");
        p.discard();
        helper.succeed();
    }
}

package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The gate's guard. A husk stands in for the challenger, as test players are not found by entity searches. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class SuruhtraTests {
    private static Suruhtra giant(GameTestHelper helper) {
        return helper.spawnWithNoFreeWill(Suruhtra.TYPE.get(), new BlockPos(4, 1, 2));
    }

    private static Husk husk(GameTestHelper helper, BlockPos at) {
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, at);
        husk.setOnGround(true);
        return husk;
    }

    private static void steps(Suruhtra boss, int ticks) {
        for (int i = 0; i < ticks; i++) boss.customServerAiStep();
    }

    @GameTest(template = "empty")
    public static void suruhtraHasTwoLivesAndLeavesHisStele(GameTestHelper helper) {
        var level = helper.getLevel();
        Suruhtra boss = giant(helper);
        helper.assertTrue(Threat.of(boss).rank() == Threat.Rank.BOSS, "he is a boss");
        helper.assertTrue(boss.phase() == 1 && boss.fireImmune(), "first life, and fire is nothing to him");
        helper.assertTrue(boss.getBbHeight() >= 7 && boss.getBbHeight() <= 9, "he stands seven to nine blocks tall");
        boss.hurt(level.damageSources().magic(), 100000);
        helper.assertTrue(boss.isAlive() && boss.phase() == 2 && boss.transforming(), "he staggers into his second life");
        helper.assertFalse(boss.hurt(level.damageSources().magic(), 10), "untouchable while he changes");
        steps(boss, Suruhtra.TRANSITION_TICKS);
        helper.assertTrue(!boss.transforming() && boss.getHealth() == boss.getMaxHealth(), "the second bar is full");
        boss.invulnerableTime = 0;
        boss.hurt(level.damageSources().magic(), 100000);
        helper.assertTrue(boss.isDeadOrDying(), "and it can be ended");
        var drops = level.getEntitiesOfClass(ItemEntity.class, boss.getBoundingBox().inflate(3));
        helper.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Suruhtra.STELE.get())), "leaving the stele");
        helper.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Suruhtra.MAGMA_CORE.get())), "and a magma core");
        drops.forEach(ItemEntity::discard);
        boss.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void suruhtraCommitsOnlyToAnOpeningAndBacksFromABurst(GameTestHelper helper) {
        Suruhtra boss = giant(helper);
        Husk husk = husk(helper, new BlockPos(4, 1, 5));
        helper.assertTrue(boss.choose(4, false) == Suruhtra.Attack.CLEAVE, "with no opening he probes with a sweep");
        helper.assertTrue(boss.choose(4, true) == Suruhtra.Attack.SLAM, "with one he commits to the slam");
        helper.assertFalse(Suruhtra.opening(husk), "a healthy foe gives none");
        husk.setHealth(husk.getMaxHealth() * 0.3f);
        helper.assertTrue(Suruhtra.opening(husk), "a wounded one does");

        boss.setTarget(husk);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        boss.invulnerableTime = 0;
        // heavy enough to count even from a mortal, against whom he is barely hurt
        boss.hurt(helper.getLevel().damageSources().playerAttack(player), boss.getMaxHealth() * 0.9f);
        helper.assertTrue(boss.attack() == Suruhtra.Attack.RETREAT, "a burst sends him leaping back");
        husk.discard();
        boss.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void suruhtrasSweepLandsAndParriesPutHimOnAKnee(GameTestHelper helper) {
        Suruhtra boss = giant(helper);
        Husk husk = husk(helper, new BlockPos(4, 1, 5));
        boss.setTarget(husk);
        float health = husk.getHealth();
        boss.begin(Suruhtra.Attack.CLEAVE, husk);
        steps(boss, 15);
        helper.assertTrue(husk.getHealth() == health, "nothing lands during the wind-up");
        steps(boss, 1);
        helper.assertTrue(husk.getHealth() < health, "then the sweep lands");
        for (int i = 0; i < 3; i++) Moves.parried(boss);
        helper.assertTrue(boss.attack() == Suruhtra.Attack.STAGGER, "three parries break his stance");
        husk.discard();
        boss.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theSteleOpensTheGateForAnUnreadyPinnacle(GameTestHelper helper) {
        var player = Tests.serverPlayer(helper);
        Cultivation c = Cultivation.of(player);
        c.realm = RealmTier.PINNACLE.ordinal();
        helper.assertTrue(c.realm() == RealmTier.PINNACLE && !Progression.ready(c), "at the pinnacle but not ready");
        helper.assertFalse(Ascension.ascend(player), "the gate refuses without the stele");
        player.getInventory().add(Suruhtra.STELE.toStack());
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        helper.assertTrue(Ascension.ascend(player) && !c.awakened, "and opens to it, with heaven still to face");
        TrialTests.weather(helper, player);
        helper.assertTrue(c.awakened, "Qi Condensation");
        helper.assertTrue(player.getInventory().countItem(Suruhtra.STELE.get()) == 0, "which is spent");
        player.getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}

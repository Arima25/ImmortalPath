package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The weapon trial, alchemy and what Ultimate Pinnacle asks. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class PinnacleTests {
    private static Player swordsman(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        Mastery.addXp(player, Mastery.Weapon.SWORD, 10000);
        return player;
    }

    private static void cut(Player player, LivingEntity foe, float amount) {
        foe.invulnerableTime = 0;
        foe.hurt(player.damageSources().playerAttack(player), amount);
    }

    private static int sword(Player player) {
        return Mastery.level(Cultivation.of(player), Mastery.Weapon.SWORD);
    }

    @GameTest(template = "empty")
    public static void masteryCostsMoreEachLevelAndStopsAtTheTrial(GameTestHelper helper) {
        for (int level = 2; level <= Mastery.MAX_MASTERY; level++) {
            int step = Mastery.xpFor(level) - Mastery.xpFor(level - 1);
            helper.assertTrue(step > (Mastery.xpFor(level - 1) - Mastery.xpFor(level - 2)) * 1.4, "step " + level);
        }
        Player player = swordsman(helper);
        helper.assertTrue(sword(player) == Mastery.TRIAL_LEVEL - 1, "untried, the art stops a level short");
        helper.assertTrue(Cultivation.of(player).swordXp == Mastery.xpFor(Mastery.TRIAL_LEVEL), "and hoards nothing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anEliteFelledByTheWeaponAlonePassesTheTrial(GameTestHelper helper) {
        Player player = swordsman(helper);
        var foe = helper.spawnWithNoFreeWill(EntityType.RAVAGER, new BlockPos(4, 1, 4));
        cut(player, foe, 5);
        helper.assertTrue(WeaponTrial.active(player), "the first blow on an unhurt elite opens the trial");
        cut(player, foe, 1000);
        helper.assertTrue(sword(player) == Mastery.TRIAL_LEVEL, "passed");
        helper.assertFalse(WeaponTrial.active(player), "and over");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theTrialBreaksOnAnotherItemOrForce(GameTestHelper helper) {
        Player player = swordsman(helper);
        var foe = helper.spawnWithNoFreeWill(EntityType.RAVAGER, new BlockPos(2, 1, 2));
        cut(player, foe, 5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        cut(player, foe, 1000);
        helper.assertTrue(sword(player) < Mastery.TRIAL_LEVEL, "switching breaks it");

        Player second = swordsman(helper);
        var other = helper.spawnWithNoFreeWill(EntityType.RAVAGER, new BlockPos(6, 1, 2));
        cut(second, other, 5);
        other.invulnerableTime = 0;
        other.hurt(helper.getLevel().damageSources().lava(), 5);
        helper.assertFalse(WeaponTrial.active(second), "nothing else may wound the foe");
        cut(second, other, 1000);
        helper.assertTrue(sword(second) < Mastery.TRIAL_LEVEL, "and a wounded foe cannot start it again");

        Player third = swordsman(helper);
        var another = helper.spawnWithNoFreeWill(EntityType.RAVAGER, new BlockPos(4, 1, 6));
        cut(third, another, 5);
        WeaponTrial.cast(third, Skills.Skill.THUNDER_PALM);
        helper.assertFalse(WeaponTrial.active(third), "another art breaks it");
        another.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void refiningPillsTeachesAlchemy(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        NeoForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player, new ItemStack(Wild.MARROW_PILL.get()),
                player.getInventory()));
        NeoForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player, new ItemStack(Items.BREAD), player.getInventory()));
        helper.assertTrue(Cultivation.of(player).alchemyXp == 12, "only alchemy teaches");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pinnacleAsksForWeaponAlchemyAndAMaster(GameTestHelper helper) {
        Player player = swordsman(helper);
        Progression.setRealm(player, RealmTier.FIVE_ENERGIES);
        Cultivation c = Cultivation.of(player);
        c.training = c.realm().comprehension;
        c.insight = c.realm().insight;
        var seal = Progression.SEAL.get();
        helper.assertFalse(seal.apply(player), "a full gauge is not enough");
        Mastery.passTrial(player, Mastery.Weapon.SWORD);
        helper.assertFalse(seal.apply(player), "nor a weapon");
        Alchemy.addXp(player, Mastery.xpFor(Progression.PINNACLE_ALCHEMY));
        helper.assertFalse(seal.apply(player), "nor alchemy without a master felled");
        var lord = helper.spawnWithNoFreeWill(Foes.THUNDER_ELDER.get(), new BlockPos(4, 1, 4));
        NeoForge.EVENT_BUS.post(new LivingDeathEvent(lord, player.damageSources().playerAttack(player)));
        lord.discard();
        helper.assertTrue(Progression.slewMaster(c), "the master counts");
        helper.assertTrue(seal.apply(player) && c.realm() == RealmTier.PINNACLE, "and now the way opens");

        Cultivation next = c.regressed();
        helper.assertTrue(next.masters == 0 && next.alchemyXp == c.alchemyXp && next.trials == c.trials,
                "another life keeps its learning but must fell a master again");
        helper.succeed();
    }
}

package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The floating courts: raised far above and away from the other tests. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class ThunderCourtTests {
    private static final AABB AROUND = new AABB(-60, -10, -60, 60, 40, 60);

    private static BlockPos raise(GameTestHelper helper, int away) {
        ServerLevel level = helper.getLevel();
        BlockPos heart = helper.absolutePos(new BlockPos(0, 1, 0)).offset(away, 180, 0);
        SectCourt.build(level, SectCourt.Kind.THUNDER, heart, (x, z) -> heart.getY() - 30);
        return heart;
    }

    private static void clear(ServerLevel level, BlockPos heart) {
        level.getEntitiesOfClass(Entity.class, AROUND.move(heart), e -> !(e instanceof Player)).forEach(Entity::discard);
        level.setBlock(heart, Blocks.AIR.defaultBlockState(), 2);
    }

    @GameTest(template = "empty")
    public static void theFloatingCourtStandsWhole(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(level.registryAccess().registryOrThrow(Registries.STRUCTURE).containsKey(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "thunder_court")), "it generates");
        BlockPos heart = raise(helper, 400);
        helper.assertTrue(level.getBlockState(heart).is(SectCourt.HEART_BLOCK.get()), "the heart in the floor");
        for (int x : new int[]{-20, 20}) {
            for (int z : new int[]{-20, 20}) {
                helper.assertTrue(level.getBlockState(heart.offset(x, SectCourt.SPIRE, z)).is(Blocks.LIGHTNING_ROD),
                        "a spire at each corner");
            }
        }
        for (int x = -15; x <= 15; x += 5) {
            for (int z = -15; z <= 15; z += 5) {
                helper.assertFalse(level.getBlockState(heart.offset(x, 0, z)).isAir(), "a floor");
                helper.assertTrue(level.getBlockState(heart.offset(x, 1, z)).isAir()
                        && level.getBlockState(heart.offset(x, 2, z)).isAir(), "with nothing on it");
            }
        }
        for (int z = 22; z <= 55; z++) {
            helper.assertFalse(level.getBlockState(heart.offset(0, 0, z)).isAir(), "an unbroken way in at " + z);
        }
        // a 30-block climb takes four flights, the last of which reaches the ground
        helper.assertTrue(SectCourt.flights(SectCourt.Kind.THUNDER, heart, (x, z) -> heart.getY() - 30) == 4, "the stair meets the ground");
        helper.assertFalse(level.getBlockState(heart.offset(0, -31, 56 + 31)).isAir(), "and is built that far");
        helper.assertTrue(SectCourt.flights(SectCourt.Kind.THUNDER, heart, (x, z) -> heart.getY() - 200) < 0, "no stair into the abyss");
        clear(level, heart);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theCourtIsKeptAndItsLordWaitsEnthroned(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos heart = raise(helper, 800);
        var court = (SectCourt.Heart) level.getBlockEntity(heart);
        helper.assertTrue(court != null, "a heart with a mind");

        Player caller = helper.makeMockPlayer(GameType.SURVIVAL);
        caller.moveTo(heart.getX(), heart.getY() + 1, heart.getZ() + 60);
        court.step(level, List.of(caller));
        court.step(level, List.of(caller));
        var guards = level.getEntitiesOfClass(SectContent.SectFighter.class, AROUND.move(heart));
        helper.assertTrue(guards.size() == 10 && guards.stream().noneMatch(f -> f instanceof ThunderLord),
                "disciples posted once, found " + guards.size());
        helper.assertFalse(court.bossSpawned(), "no lord while the caller is outside");

        caller.moveTo(heart.getX(), heart.getY() + 1, heart.getZ() + 20);
        court.step(level, List.of(caller));
        court.step(level, List.of(caller));
        var lords = level.getEntitiesOfClass(ThunderLord.class, AROUND.move(heart));
        helper.assertTrue(lords.size() == 1 && court.bossSpawned(), "one lord, once");
        ThunderLord lord = lords.get(0);
        helper.assertTrue(lord.seated() && lord.getZ() < heart.getZ() - 20, "seated on his throne");

        helper.assertTrue(SectCourt.protects(level, heart.offset(5, 0, -5))
                && SectCourt.protects(level, heart.offset(20, 15, -20)), "floor and spires are kept");
        helper.assertFalse(SectCourt.protects(level, heart.offset(0, 1, 5))
                || SectCourt.protects(level, heart.offset(0, 0, 40)), "nothing else is");
        var broken = new BlockEvent.BreakEvent(level, heart.offset(5, 0, 5), level.getBlockState(heart.offset(5, 0, 5)), caller);
        helper.assertTrue(NeoForge.EVENT_BUS.post(broken).isCanceled(), "no breaking it");

        // guests and intruders
        var guard = guards.get(0);
        caller.moveTo(heart.getX(), heart.getY() + 1, heart.getZ() + 5);
        helper.assertTrue(lord.challengedBy(caller), "uninvited on the floor, he will stand");
        caller.getInventory().add(new ItemStack(SectCourt.INVITATION.get()));
        helper.assertFalse(lord.challengedBy(caller), "a guest may stand there");
        guard.setTarget(null);
        guard.setTarget(caller);
        helper.assertTrue(guard.getTarget() == null, "and the disciples let a guest pass");
        guard.hurt(level.damageSources().playerAttack(caller), 1);
        guard.setTarget(caller);
        helper.assertTrue(guard.getTarget() == caller && lord.challengedBy(caller), "until the guest draws blood");

        helper.assertFalse(lord.hurt(level.damageSources().playerAttack(caller), 5), "the first blow only stands him up");
        helper.assertTrue(!lord.seated() && lord.getTarget() == caller, "and he rises");
        lord.begin(ThunderLord.Attack.TETHERS, caller);
        helper.assertTrue(lord.tetherTouches(Vec3.atBottomCenterOf(heart.offset(19, 1, 19)), 0),
                "his tethers reach the spires");

        // once he is slain the court is only stone, and he does not come back
        lord.beginTransition();
        lord.invulnerableTime = 0;
        lord.kill();
        helper.assertTrue(court.bossDead() && !SectCourt.protects(level, heart.offset(5, 0, -5)), "no longer kept");
        lord.discard();
        caller.moveTo(heart.getX(), heart.getY() + 1, heart.getZ() + 20);
        court.step(level, List.of(caller));
        helper.assertTrue(level.getEntitiesOfClass(ThunderLord.class, AROUND.move(heart), Entity::isAlive).isEmpty(),
                "never a second");
        clear(level, heart);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theLoomPavilionIsWholeAndItsMasterWaits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(level.registryAccess().registryOrThrow(Registries.STRUCTURE).containsKey(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "loom_court")), "it generates");
        BlockPos heart = helper.absolutePos(new BlockPos(0, 1, 0)).offset(1200, 180, 0);
        SectCourt.build(level, SectCourt.Kind.LOOM, heart, (x, z) -> heart.getY() - 40);
        var court = (SectCourt.Heart) level.getBlockEntity(heart);
        helper.assertTrue(court != null && court.kind() == SectCourt.Kind.LOOM, "a heart of its own");
        for (int i = 0; i < 5; i++) {
            BlockPos top = heart.offset(SectCourt.pillar(i)).above(SectCourt.PILLAR - 2);
            helper.assertFalse(level.getBlockState(top).isAir(), "pillar " + i + " stands");
        }
        for (int x = -10; x <= 10; x += 5) {
            for (int z = -10; z <= 10; z += 5) {
                helper.assertFalse(level.getBlockState(heart.offset(x, 0, z)).isAir(), "a floor");
                helper.assertTrue(level.getBlockState(heart.offset(x, 1, z)).isAir()
                        && level.getBlockState(heart.offset(x, 2, z)).isAir(), "with nothing on it");
            }
        }
        // the way in, from the platform to the head of the stair, can be walked
        for (int z = 1; z <= 40; z++) {
            helper.assertFalse(level.getBlockState(heart.offset(0, 0, z)).isAir(), "ground underfoot at " + z);
            helper.assertTrue(level.getBlockState(heart.offset(0, 2, z)).isAir(), "headroom at " + z);
        }
        int flights = SectCourt.flights(SectCourt.Kind.LOOM, heart, (x, z) -> heart.getY() - 40);
        helper.assertTrue(flights == 6, "a 40-block climb, found " + flights);

        Player caller = helper.makeMockPlayer(GameType.SURVIVAL);
        caller.moveTo(heart.getX(), heart.getY() + 1, heart.getZ() + 50);
        court.step(level, List.of(caller));
        court.step(level, List.of(caller));
        var guards = level.getEntitiesOfClass(SectContent.SectFighter.class, AROUND.move(heart));
        helper.assertTrue(guards.size() >= 9 && guards.stream().noneMatch(f -> f instanceof AzureTiger),
                "disciples posted, found " + guards.size());
        helper.assertFalse(court.bossSpawned(), "no master while the caller is outside");

        // on the stair side of the platform, but not yet near enough to be a challenge
        caller.moveTo(heart.getX() + 0.5, heart.getY() + 1, heart.getZ() + 22.5);
        court.step(level, List.of(caller));
        var masters = level.getEntitiesOfClass(AzureTiger.class, AROUND.move(heart));
        helper.assertTrue(masters.size() == 1 && court.bossSpawned(), "one master");
        AzureTiger master = masters.get(0);
        helper.assertTrue(master.waiting() && master.blockPosition().equals(heart.above()), "at the centre of the Bagua");
        helper.assertFalse(master.challengedBy(caller), "not challenged from out there");
        caller.moveTo(heart.getX() + 0.5, heart.getY() + 1, heart.getZ() + 9.5);
        helper.assertTrue(master.challengedBy(caller), "uninvited on the floor");
        caller.getInventory().add(new ItemStack(SectCourt.AZURE_INVITATION.get()));
        helper.assertFalse(master.challengedBy(caller), "a guest may stand there");
        helper.assertFalse(master.hurt(level.damageSources().playerAttack(caller), 5), "the first blow opens the bout");
        helper.assertTrue(!master.waiting() && master.getTarget() == caller, "and he turns to it");

        helper.assertTrue(SectCourt.protects(level, heart.offset(5, 0, 5))
                && SectCourt.protects(level, heart.offset(SectCourt.pillar(0)).above(5)), "floor and pillars are kept");
        master.discard();
        court.callBack();
        court.step(level, List.of(caller));
        helper.assertTrue(level.getEntitiesOfClass(AzureTiger.class, AROUND.move(heart), Entity::isAlive).size() == 1,
                "called back for a rematch");
        clear(level, heart);
        helper.succeed();
    }
}

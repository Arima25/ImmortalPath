package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The cave abode, the readiness pips and the two-player cases. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class AbodeTests {
    @GameTest(template = "empty")
    public static void theCaveAbodeIsRaisedOnceAndKeepsWhatWasBuilt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // well above the test floor, so that nothing else is in the way
        BlockPos centre = helper.absolutePos(new BlockPos(4, 40, 4));
        BlockPos mine = centre.offset(14, 2, 0);
        level.setBlockAndUpdate(mine, Blocks.GOLD_BLOCK.defaultBlockState());
        helper.assertTrue(Artifact.build(level, centre), "raised the first time");
        helper.assertFalse(Artifact.build(level, centre), "and only then");
        helper.assertTrue(level.getBlockState(mine).is(Blocks.GOLD_BLOCK), "what stood there stays");
        helper.assertTrue(level.getBlockState(centre.offset(0, 1, -10)).is(Blocks.ANVIL), "metal");
        helper.assertTrue(level.getBlockState(centre.offset(10, 2, -3)).is(Blocks.AZALEA_LEAVES), "wood");
        helper.assertTrue(level.getFluidState(centre.offset(6, 0, 8)).isSource(), "water");
        helper.assertTrue(level.getBlockState(centre.offset(-6, 1, 8)).is(Blocks.CAMPFIRE), "fire");
        helper.assertTrue(level.getBlockState(centre.offset(-10, 1, -3)).is(Blocks.PACKED_MUD), "earth");
        helper.assertTrue(level.getBlockState(centre.above(6)).isAir(), "the sky is open at the middle");
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-15, -3, -15), centre.offset(15, 8, 15))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSparringPostCanNeitherKillNorBeKilled(GameTestHelper helper) {
        var post = helper.spawn(SparringPost.TYPE.get(), new BlockPos(4, 1, 4));
        var p = Tests.serverPlayer(helper, false);
        p.moveTo(post.getX(), post.getY(), post.getZ() + 2);
        post.hurt(p.damageSources().playerAttack(p), 5000);
        helper.assertTrue(post.isAlive() && post.getHealth() == post.getMaxHealth(), "it takes any blow");
        p.getAbilities().invulnerable = false; // the test server hands out creative abilities
        // nor can a player be hurt in the first moments after joining
        helper.runAfterDelay(70, () -> {
            p.moveTo(post.getX(), post.getY(), post.getZ() + 2);
            float before = p.getHealth();
            post.strike(p, true);
            boolean landed = p.getHealth() < before;
            p.setHealth(2);
            post.strike(p, false);
            boolean spared = p.getHealth() == 2;
            p.getServer().getPlayerList().remove(p);
            post.discard();
            helper.assertTrue(landed, "and lands its own");
            helper.assertTrue(spared, "but never the last of a life");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void readinessPipsShowOnlyWhatIsActive(GameTestHelper helper) {
        Player p = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Cultivation c = Cultivation.of(p);
        long now = helper.getLevel().getGameTime();
        helper.assertTrue(ReadinessPips.of(p, c, now).isEmpty(), "nothing active, nothing shown");
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MortalWares.SWIFT_BREATH, 100));
        c.social.clearUntil = now + 100;
        ItemStack paper = new ItemStack(Talismans.item(Talismans.Kind.SUBSTITUTE, 1).get());
        p.setItemInHand(InteractionHand.OFF_HAND, paper);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        List<ReadinessPips.Kind> shown = ReadinessPips.of(p, c, now).stream().map(ReadinessPips.Pip::kind).toList();
        helper.assertTrue(shown.equals(List.of(ReadinessPips.Kind.SUBSTITUTE, ReadinessPips.Kind.CLEAR_HEART,
                ReadinessPips.Kind.SWIFT_BREATH)), "the seal, the clear heart and the breath: " + shown);
        p.getCooldowns().addCooldown(paper.getItem(), 100);
        helper.assertTrue(ReadinessPips.of(p, c, now).getFirst().dim(), "a recharging seal is dimmed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sheOwesEveryOneSheRobbed(GameTestHelper helper) {
        GhostDevil devil = (GhostDevil) helper.spawnWithNoFreeWill(Foes.GHOST_ELDER.get(), new BlockPos(4, 1, 4));
        var saved = new net.minecraft.nbt.CompoundTag();
        devil.addAdditionalSaveData(saved);
        saved.putInt("ghost_phase", 2);
        devil.readAdditionalSaveData(saved);
        var first = Tests.serverPlayer(helper, false);
        var second = Tests.serverPlayer(helper, false);
        first.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        second.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
        devil.take(first);
        devil.take(second);
        for (int i = 0; i < 3; i++) devil.strain(40);
        boolean both = first.getMainHandItem().is(Items.IRON_SWORD) && second.getMainHandItem().is(Items.TRIDENT);
        first.getServer().getPlayerList().remove(first);
        second.getServer().getPlayerList().remove(second);
        devil.discard();
        helper.assertTrue(both, "a broken posture returns both");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aHeartDemonKeepsToItsOwnAndTurnsWhenLeft(GameTestHelper helper) {
        var owner = Tests.serverPlayer(helper, false);
        var other = Tests.serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(4, 1, 4));
        owner.moveTo(at.getX(), at.getY(), at.getZ() + 3);
        other.moveTo(at.getX() + 12, at.getY(), at.getZ());
        var mirror = HeartDemonEntity.raise(helper.getLevel(), owner, at, false);
        boolean own = mirror.prey() == owner;
        for (int i = 0; i < 30; i++) {
            mirror.invulnerableTime = 0;
            mirror.hurt(other.damageSources().playerAttack(other), 10000);
        }
        boolean spared = mirror.isAlive() && mirror.getHealth() >= 1;
        owner.getServer().getPlayerList().remove(owner);
        boolean turned = mirror.prey() != null && mirror.prey() != owner;
        other.getServer().getPlayerList().remove(other);
        mirror.discard();
        helper.assertTrue(own, "its own cultivator first");
        helper.assertTrue(spared, "no one else may finish it");
        helper.assertTrue(turned, "left alone it turns on whoever is near");
        helper.succeed();
    }
}

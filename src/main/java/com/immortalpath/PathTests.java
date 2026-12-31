package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Foundation quality, Intent Sight, spiritual sense, the Dao paths, talismans and formation arrays. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class PathTests {
    private static ServerPlayer walker(GameTestHelper helper, int x, int z) {
        var p = Tests.serverPlayer(helper, false);
        p.getAbilities().instabuild = false;
        BlockPos at = helper.absolutePos(new BlockPos(x, 2, z));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return p;
    }

    private static void leave(ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
    }

    private static LivingIncomingDamageEvent blow(LivingEntity struck, DamageSource source, float amount) {
        return new LivingIncomingDamageEvent(struck, new DamageContainer(source, amount));
    }

    private static Zombie zombie(GameTestHelper helper, int x, int z) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(x, 2, z));
        zombie.setNoAi(true);
        return zombie;
    }

    @GameTest(template = "empty")
    public static void theFoundationIsWeighedAtAscension(GameTestHelper helper) {
        var p = walker(helper, 2, 2);
        Progression.setRealm(p, RealmTier.PINNACLE);
        Cultivation c = Cultivation.of(p);
        helper.assertTrue(Foundation.grade(Foundation.points(c)) == Foundation.Grade.LOW, "nothing done is a low foundation");
        c.swordXp = c.spearXp = c.alchemyXp = Mastery.xpFor(5);
        // mastery 5 is only reached through the weapon's trial
        c.trials = 1 << Mastery.Weapon.SWORD.ordinal() | 1 << Mastery.Weapon.SPEAR.ordinal();
        helper.assertTrue(Foundation.grade(Foundation.points(c)) == Foundation.Grade.MID, "two weapons and alchemy");
        c.social.rites = 0b11111;
        c.masters = 0b111;
        helper.assertTrue(Foundation.grade(Foundation.points(c)) == Foundation.Grade.PEAK,
                "with every rite and three masters, got " + Foundation.points(c));
        helper.assertTrue(Foundation.locked(c) == null && Cultivation.awaken(p), "it is sealed by ascending");
        c = Cultivation.of(p);
        helper.assertTrue(Foundation.locked(c) == Foundation.Grade.PEAK, "and holds its grade");
        helper.assertTrue(Math.abs(c.maxEnergy() - c.realm().maxQi * 1.35f) < 0.01f,
                "a third more qi, got " + c.maxEnergy());
        c.swordXp = 0;
        c.masters = 0;
        helper.assertTrue(Foundation.locked(c) == Foundation.Grade.PEAK, "nothing afterwards moves it");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void intentReadsAsTheFloorMarksDo(GameTestHelper helper) {
        helper.assertTrue(Intent.parryable(ThunderLord.Attack.PALM) && !Intent.parryable(ThunderLord.Attack.ARRAY),
                "the palm can be turned, the array cannot");
        helper.assertTrue(!Intent.parryable(AzureTiger.Attack.GRAB) && !Intent.parryable(GhostDevil.Attack.GUILLOTINE)
                && Intent.parryable(Suruhtra.Attack.CLEAVE), "grabs read red, a cleave reads white");
        helper.assertTrue(Intent.parryable(AzureTiger.Attack.FORTIFY) == null, "a guard is not a blow");
        helper.assertFalse(Intent.sees(new Cultivation()), "a mortal cannot read intent");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oneDaoForOneLife(GameTestHelper helper) {
        var p = walker(helper, 2, 2);
        helper.assertFalse(DaoPath.choose(p, DaoPath.Path.EARTH), "not before the tribulation");
        Progression.setRealm(p, RealmTier.PINNACLE);
        Cultivation.awaken(p);
        double health = p.getMaxHealth();
        helper.assertTrue(DaoPath.choose(p, DaoPath.Path.EARTH), "the fork is offered once ascended");
        helper.assertTrue(p.getMaxHealth() == health + 4, "earth adds two hearts");
        helper.assertFalse(DaoPath.choose(p, DaoPath.Path.HEAVEN), "and cannot be taken back");
        Cultivation c = Cultivation.of(p);
        helper.assertTrue(DaoPath.of(c) == DaoPath.Path.EARTH && DaoPath.stepRecharge(c, 40) == 44, "a slower step");
        helper.assertTrue(DaoPath.of(c.regressed()) == null, "a new life chooses again");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void talismansAnswerTheirUse(GameTestHelper helper) {
        for (Talismans.Kind kind : Talismans.Kind.values()) {
            for (int tier = 0; tier < 3; tier++) {
                ResourceLocation id = Talismans.item(kind, tier).getId();
                helper.assertTrue(helper.getLevel().getRecipeManager().byKey(id).isPresent(), "no recipe for " + id);
            }
        }
        helper.assertTrue(Talismans.BRUSH.get().hasCraftingRemainingItem(new ItemStack(Talismans.BRUSH.get())),
                "the brush is not used up");

        var p = walker(helper, 2, 2);
        Zombie foe = zombie(helper, 2, 5);

        foe.setTarget(p);
        Talismans.invoke(p, Talismans.Kind.CONCEALMENT, 0);
        helper.assertTrue(foe.getTarget() == null, "concealment loses the pursuer");
        foe.setTarget(p);
        helper.assertTrue(foe.getTarget() == null, "and it cannot find the hidden again");
        Talismans.onDamage(blow(foe, p.damageSources().playerAttack(p), 1));
        helper.assertFalse(p.hasEffect(MortalWares.CONCEALED), "striking ends it");

        Talismans.invoke(p, Talismans.Kind.VAJRA, 0);
        var heavy = blow(p, p.damageSources().mobAttack(foe), 8);
        Talismans.onDamage(heavy);
        helper.assertTrue(heavy.isCanceled(), "the shield takes a heavy blow whole");
        var second = blow(p, p.damageSources().mobAttack(foe), 8);
        Talismans.onDamage(second);
        helper.assertTrue(!second.isCanceled() && second.getAmount() == 8, "the plain grade holds against only one");

        float before = foe.getHealth();
        Talismans.invoke(p, Talismans.Kind.SWORD_LIGHT, 0);
        helper.assertTrue(foe.getHealth() < before, "sword-light cuts what stands in the line");

        ItemStack paper = new ItemStack(Talismans.item(Talismans.Kind.SUBSTITUTE, 0).get(), 2);
        p.getInventory().setItem(0, paper);
        p.setHealth(0.5f);
        var fatal = new LivingDeathEvent(p, p.damageSources().mobAttack(foe));
        Talismans.onDeath(fatal);
        helper.assertTrue(fatal.isCanceled() && p.getHealth() > 0.5f, "the paper man takes the death");
        helper.assertTrue(paper.getCount() == 1, "and is spent");
        var again = new LivingDeathEvent(p, p.damageSources().mobAttack(foe));
        Talismans.onDeath(again);
        helper.assertTrue(!again.isCanceled() && paper.getCount() == 1, "a second must wait");
        foe.discard();
        leave(p);
        helper.succeed();
    }

    /** Every array test in one, so that no other test's flags are standing near. */
    @GameTest(template = "empty")
    public static void flagsRaiseArraysThatBreakWithThem(GameTestHelper helper) {
        var level = helper.getLevel();
        var p = walker(helper, 4, 4);
        Progression.setRealm(p, RealmTier.FIVE_ENERGIES);
        BlockPos[] spots = {new BlockPos(1, 2, 1), new BlockPos(7, 2, 1), new BlockPos(7, 2, 7),
                new BlockPos(1, 2, 7), new BlockPos(4, 2, 8)};
        for (int i = 0; i < 3; i++) helper.setBlock(spots[i], Formations.FLAG.get());
        BlockPos at = helper.absolutePos(spots[0]);
        var core = (Formations.Core) level.getBlockEntity(at);

        helper.assertFalse(Formations.activate(p, at, Formations.Type.GATHERING), "no spirit stone, no array");
        p.getInventory().add(new ItemStack(SectReputation.SPIRIT_STONE.get(), 16));
        for (int flags = 3; flags <= 5; flags++) {
            helper.setBlock(spots[flags - 1], Formations.FLAG.get());
            helper.assertTrue(Formations.activate(p, at, Formations.Type.GATHERING), flags + " flags make an array");
            helper.assertTrue(core.members.size() == flags, "it links all " + flags + ", got " + core.members.size());
            if (flags < 5) core.stop(level);
        }
        helper.assertTrue(core.drain() < 1, "more flags burn slower");

        Cultivation.of(p).energy = 0;
        float fuel = core.fuel;
        for (int i = 0; i < 20; i++) core.tick(level);
        helper.assertTrue(Cultivation.of(p).energy > 0, "the gathering array feeds those within");
        helper.assertTrue(core.fuel < fuel, "and burns its fuel");

        helper.assertTrue(SpiritualSense.look(p, 24).glints().contains(at), "the sense finds the flags");
        Zombie foe = zombie(helper, 4, 3);
        helper.assertTrue(SpiritualSense.look(p, 24).foes().stream().anyMatch(f -> f.id() == foe.getId()),
                "and whatever is hostile");

        core.fuel = 3;
        for (int i = 0; i < 10; i++) core.tick(level);
        helper.assertTrue(core.type == null, "a starved array goes out");

        helper.assertTrue(Formations.activate(p, at, Formations.Type.SUPPRESSING), "the gravity array is laid");
        for (int i = 0; i < 20; i++) core.tick(level);
        helper.assertTrue(core.shown && foe.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                "it shows itself and weighs the intruder down");
        core.stop(level);

        // the zombie outside stands past the test's own ground, where nothing is seen until that chunk is up
        var beyond = new net.minecraft.world.level.ChunkPos(helper.absolutePos(new BlockPos(4, 2, 16)));
        level.setChunkForced(beyond.x, beyond.z, true);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(
                level.areEntitiesLoaded(beyond.toLong()) && level.isPositionEntityTicking(beyond.getWorldPosition()), "the ground outside is loaded")).thenExecute(() -> {
            helper.assertTrue(Formations.activate(p, at, Formations.Type.ILLUSION), "the mist is raised");
            Zombie outside = zombie(helper, 4, 16);
            outside.setTarget(p);
            for (int i = 0; i < 10; i++) core.tick(level);
            helper.assertTrue(outside.getTarget() == null, "from outside, those within cannot be seen");

            helper.setBlock(spots[2], Blocks.AIR);
            helper.assertTrue(core.type == null, "breaking any flag breaks the array at once");

            helper.assertTrue(Formations.activate(p, at, Formations.Type.KILLING), "the blades are set");
            float health = foe.getHealth();
            for (int i = 0; i < 30; i++) core.tick(level);
            helper.assertTrue(foe.getHealth() < health, "and they cut");
            helper.setBlock(spots[0], Blocks.AIR);
            helper.assertTrue(Formations.coreOf(level, helper.absolutePos(spots[1])) == null, "the core's flag too");

            for (BlockPos spot : spots) helper.setBlock(spot, Blocks.AIR);
            foe.discard();
            outside.discard();
            leave(p);
        }).thenSucceed();
    }
}

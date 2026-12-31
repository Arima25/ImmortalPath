package com.immortalpath;

import com.immortalpath.QiCondensation.Breath;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The nine layers of Qi Condensation, the art of the root, and the foundation trial. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class CondensationTests {
    private static ServerPlayer condenser(GameTestHelper helper, ElementalRite.Element root) {
        ServerPlayer p = Tests.serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Progression.setRealm(p, RealmTier.QI_CONDENSATION);
        SpiritRoot.wake(p, root);
        return p;
    }

    private static void leave(GameTestHelper helper, ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
        helper.succeed();
    }

    private static void ninth(ServerPlayer p, int impurity) {
        QiCondensation.State s = QiCondensation.of(Cultivation.of(p));
        s.layer = QiCondensation.LAST;
        s.impurity = impurity;
    }

    /** Four rows of magma: strong ground for fire. */
    private static void hearth(GameTestHelper helper) {
        for (int x = 2; x < 7; x++) for (int z = 5; z < 7; z++) helper.setBlock(new BlockPos(x, 2, z), Blocks.MAGMA_BLOCK);
    }

    @GameTest(template = "empty")
    public static void theRingIsJudgedByTheWorldsClock(GameTestHelper helper) {
        long peak = 7L * QiCondensation.PERIOD + QiCondensation.PEAK;
        helper.assertTrue(QiCondensation.judge(peak) == Breath.PURE && QiCondensation.judge(peak - QiCondensation.PURE) == Breath.PURE, "at the close");
        helper.assertTrue(QiCondensation.judge(peak + QiCondensation.PURE + 1) == Breath.FAIR, "just after");
        helper.assertTrue(QiCondensation.judge(peak - QiCondensation.FAIR - 1) == Breath.RUSHED, "too soon");
        helper.assertTrue(QiCondensation.judge(peak + QiCondensation.FAIR + 1) == null, "too late is no breath at all");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aLayerAsksForQiAndForFights(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.METAL);
        Cultivation c = Cultivation.of(p);
        QiCondensation.State s = QiCondensation.of(c);
        helper.assertTrue(QiCondensation.layer(c) == 3 && s.impurity == 40, "a poor mortal base begins the third layer clouded, not " + s.impurity);
        for (int i = 0; i < 60; i++) QiCondensation.draw(p, Breath.FAIR);
        helper.assertTrue(s.qi == QiCondensation.needed(3) && s.layer == 3, "stillness alone fills it and goes no further");
        QiCondensation.fight(p, 1000);
        helper.assertTrue(s.layer == 4 && s.qi == 0 && s.fought == 0, "and fighting opens the next, with nothing carried over");
        int before = s.impurity;
        QiCondensation.draw(p, Breath.RUSHED);
        helper.assertTrue(s.impurity == before + 2, "a rushed breath clouds the qi");
        s.layer = 5;
        s.qi = QiCondensation.needed(5);
        QiCondensation.fight(p, 1000);
        helper.assertTrue(s.layer == 6 && c.knows(Skills.Skill.ROOT_ART), "the sixth layer brings the root's art");
        helper.assertTrue(QiCondensation.steps(c) == c.realm().dashCharges, "no fourth step yet");
        ninth(p, 0);
        helper.assertTrue(QiCondensation.steps(c) == 4 && c.realm().dashCharges == 3, "the ninth brings a fourth step");
        leave(helper, p);
    }

    @GameTest(template = "empty")
    public static void oneBreathIsAnsweredOnce(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.METAL);
        QiCondensation.State s = QiCondensation.of(Cultivation.of(p));
        p.setShiftKeyDown(true);
        p.setOnGround(true);
        long now = p.level().getGameTime();
        boolean late = QiCondensation.judge(now) == null;
        helper.assertTrue(!QiCondensation.breathe(p, now + 400), "a moment far from now is not believed");
        helper.assertTrue(QiCondensation.breathe(p, now) != late, "the first word counts");
        int qi = s.qi;
        helper.assertTrue(!QiCondensation.breathe(p, now) && s.qi == qi, "and no second");
        p.setShiftKeyDown(false);
        helper.assertTrue(!QiCondensation.breathe(p, now + QiCondensation.PERIOD), "nor one taken standing");
        leave(helper, p);
    }

    @GameTest(template = "empty")
    public static void whatWashesTheQi(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.FIRE);
        QiCondensation.State s = QiCondensation.of(Cultivation.of(p));
        s.impurity = 80;
        Wild.ANTIDOTE_PILL.get().swallow(p);
        helper.assertTrue(s.impurity == 70, "an antidote takes ten");
        Wild.MARROW_PILL.get().swallow(p);
        helper.assertTrue(s.impurity == 45, "marrow washing takes twenty-five");
        Mob boar = helper.spawn(Wild.CINDER_BOAR.get(), new BlockPos(2, 2, 2));
        boar.hurt(p.damageSources().playerAttack(p), 10000);
        helper.assertTrue(s.impurity == 40 && s.fought > 0, "a beast of the root's own element takes five");
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.hurt(p.damageSources().playerAttack(p), 10000);
        helper.assertTrue(s.impurity == 39, "anything else takes one");
        leave(helper, p);
    }

    @GameTest(template = "empty")
    public static void theLayersAreSavedUntilTheNextLife(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.WATER);
        Cultivation c = Cultivation.of(p);
        QiCondensation.State s = QiCondensation.of(c);
        s.layer = 7;
        s.qi = 33;
        s.fought = 5;
        s.impurity = 21;
        s.quality = 2;
        Cultivation back = Cultivation.CODEC.parse(NbtOps.INSTANCE, Cultivation.CODEC.encodeStart(NbtOps.INSTANCE, c).getOrThrow()).getOrThrow();
        QiCondensation.State kept = QiCondensation.of(back);
        helper.assertTrue(kept.layer == 7 && kept.qi == 33 && kept.fought == 5 && kept.impurity == 21 && kept.quality == 2, "kept by a save");
        QiCondensation.State next = QiCondensation.of(c.regressed());
        helper.assertTrue(next.layer == 0 && next.impurity == 0 && next.quality == 0, "but not by a new life");
        // a save from before the layers: a root, and nothing else
        s.layer = s.impurity = 0;
        QiCondensation.tick(p, false);
        helper.assertTrue(s.layer == 3 && s.impurity > 0, "an older save begins at the third layer");
        leave(helper, p);
    }

    @GameTest(template = "empty")
    public static void everyRootHasItsArt(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.METAL);
        Cultivation c = Cultivation.of(p);
        Cultivation.learn(p, Skills.Skill.ROOT_ART);
        for (ElementalRite.Element element : ElementalRite.Element.values()) {
            c.root = element.ordinal() + 1;
            c.energy = c.maxEnergy();
            c.readyAt[Skills.Skill.ROOT_ART.ordinal()] = 0;
            p.setYRot(0);
            p.setXRot(0);
            Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 6));
            zombie.setNoAi(true);
            zombie.setHealth(zombie.getMaxHealth());
            float energy = c.energy;
            helper.assertTrue(Skills.use(p, Skills.Skill.ROOT_ART), element + " answers");
            helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth() && c.energy < energy, element + " strikes, and costs qi");
            helper.assertFalse(Skills.use(p, Skills.Skill.ROOT_ART), "then it cools");
            zombie.discard();
        }
        c.root = 0;
        c.readyAt[Skills.Skill.ROOT_ART.ordinal()] = 0;
        float energy = c.energy = c.maxEnergy();
        helper.assertTrue(!Skills.use(p, Skills.Skill.ROOT_ART) && c.energy == energy, "a sleeping root answers nothing and spends nothing");
        leave(helper, p);
    }

    @GameTest(template = "empty")
    public static void thePillWaitsForBodyAndPlace(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.FIRE);
        helper.assertTrue("layer".equals(FoundationTrial.refusal(p)), "not before the ninth layer");
        ninth(p, 10);
        helper.assertTrue("ground".equals(FoundationTrial.refusal(p)), "nor on bare ground");
        hearth(helper);
        helper.assertTrue(FoundationTrial.refusal(p) == null, "but on strong ground, " + FoundationTrial.refusal(p));
        Progression.setRealm(p, RealmTier.FOUNDATION_ESTABLISHMENT);
        helper.assertTrue("built_already".equals(FoundationTrial.refusal(p)), "and only once");
        helper.assertTrue(Alchemy.worth(new ItemStack(FoundationTrial.PILL.get())) > 0, "the furnace can make it");
        leave(helper, p);
    }

    @GameTest(template = "empty", timeoutTicks = 1400, batch = "foundation")
    public static void twelveSteadyBreathsBuildAFoundation(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.FIRE);
        hearth(helper);
        ninth(p, 0);
        float qi = Cultivation.of(p).maxEnergy();
        helper.assertTrue(FoundationTrial.start(p, false), "it begins");
        int[] most = {0};
        helper.onEachTick(() -> {
            if (!FoundationTrial.undergoing(p)) return;
            p.setHealth(p.getMaxHealth());
            FoundationTrial.tick(p);
            var beasts = p.level().getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p);
            most[0] = Math.max(most[0], beasts.size());
            beasts.forEach(m -> m.setNoAi(true));
            if (Math.floorMod(p.level().getGameTime(), QiCondensation.PERIOD) == QiCondensation.PEAK) FoundationTrial.breath(p, Breath.PURE);
        });
        helper.succeedWhen(() -> {
            Cultivation c = Cultivation.of(p);
            helper.assertTrue(c.realm() == RealmTier.FOUNDATION_ESTABLISHMENT, "still holding, " + FoundationTrial.steady(p));
            helper.assertTrue(Foundation.built(c) == 3 && c.maxEnergy() > qi, "clean and steady is flawless, not " + Foundation.built(c));
            helper.assertTrue(most[0] > 0 && most[0] <= 8, "beasts came, " + most[0]);
            helper.assertTrue(p.level().getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p && m.isAlive()).isEmpty(), "and went");
            p.getServer().getPlayerList().remove(p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1400, batch = "foundation_failed")
    public static void anUnheldTrialCostsLayersAndNotLife(GameTestHelper helper) {
        ServerPlayer p = condenser(helper, ElementalRite.Element.FIRE);
        hearth(helper);
        ninth(p, 60);
        QiCondensation.State s = QiCondensation.of(Cultivation.of(p));
        boolean[] again = {false};
        // a player just arrived cannot be hurt for three seconds
        helper.runAfterDelay(70, () -> {
            p.getAbilities().invulnerable = false;
            helper.assertTrue(FoundationTrial.start(p, false), "it begins");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().magic(), 100000);
            helper.assertTrue(p.isAlive() && p.getHealth() >= 1, "a killing blow is stopped at the last breath");
            helper.assertTrue(!FoundationTrial.undergoing(p) && s.layer == 7, "and clouded qi costs two layers, left at " + s.layer);
            ninth(p, 10);
            p.setHealth(p.getMaxHealth());
            helper.assertTrue(FoundationTrial.start(p, false), "it can be tried again");
            again[0] = true;
        });
        helper.onEachTick(() -> {
            if (!FoundationTrial.undergoing(p)) return;
            FoundationTrial.tick(p);
            p.level().getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p).forEach(m -> m.setNoAi(true));
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(again[0] && !FoundationTrial.undergoing(p), "breaths let go wear it down, " + FoundationTrial.steady(p));
            helper.assertTrue(s.layer == 8 && Cultivation.of(p).realm() == RealmTier.QI_CONDENSATION && p.isAlive(), "clean qi costs one, left at " + s.layer);
            p.getServer().getPlayerList().remove(p);
        });
    }

    @GameTest(template = "empty")
    public static void cleanQiAndASteadyHandDecideTheFoundation(GameTestHelper helper) {
        helper.assertTrue(FoundationTrial.quality(0, 100) == 3 && FoundationTrial.quality(20, 90) == 3, "flawless");
        helper.assertTrue(FoundationTrial.quality(40, 60) == 2, "solid");
        helper.assertTrue(FoundationTrial.quality(90, 60) == 1, "cracked");
        helper.succeed();
    }
}

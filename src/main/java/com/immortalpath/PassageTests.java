package com.immortalpath;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The ship, the void and the fork. The test server has no dimensions of the mod's, so voyages sail through the test's
 * own level, driven by hand; each has a slot of its own, so that they never meet.
 */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class PassageTests {
    private static int slots = 5000;

    private static ServerPlayer immortal(GameTestHelper helper) {
        ServerPlayer player = Tests.serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Progression.setRealm(player, RealmTier.QI_CONDENSATION);
        // a player who has just joined cannot be hurt for three seconds
        for (int i = 0; i < 61; i++) player.tick();
        player.getAbilities().invulnerable = false; // the test server hands out creative abilities
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static AscensionPassage.Voyage sail(GameTestHelper helper, ServerPlayer player, AscensionPassage.Stage stage,
                                                float integrity) {
        // high over the test, clear of its neighbours
        Vec3 at = helper.absolutePos(new BlockPos(4, 2, 4)).getBottomCenter().add(0, 60, 0);
        AscensionPassage.Voyage v = AscensionPassage.begin(helper.getLevel(), slots++, List.of(player), at, false, integrity, stage);
        helper.assertTrue(v != null && AscensionPassage.of(player) == v, "the voyage is under way");
        return v;
    }

    private static void done(GameTestHelper helper, ServerPlayer player) {
        var v = AscensionPassage.of(player);
        if (v != null) AscensionPassage.end(v);
        player.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    // ---- the gate ----

    @GameTest(template = "empty")
    public static void theVoidCrushesWhoeverComesWithoutAShip(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        helper.assertFalse(AscensionPassage.endures(player), "Qi Condensation is not enough");
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        player.getInventory().add(new ItemStack(Items.TOTEM_OF_UNDYING));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 400, 4));
        player.addEffect(new MobEffectInstance(MortalWares.LIGHTNING_WARD, 400));
        player.setAbsorptionAmount(100);
        AscensionPassage.crush(player);
        helper.assertTrue(player.isAlive() && AscensionPassage.crushing(player), "half a second of white first");
        for (int i = 0; i < AscensionPassage.CRUSH_DELAY; i++) AscensionPassage.tick(player);
        helper.assertFalse(player.isAlive(), "armour, wards and totems are nothing to it");
        helper.assertTrue(Cultivation.of(player).regressed().realm() == RealmTier.MORTAL, "and a new life begins at the bottom");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void aNirvanaShattererNeedsNoShip(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        Progression.setRealm(player, RealmTier.NIRVANA_SHATTERER);
        helper.assertTrue(AscensionPassage.endures(player), "the body is enough");
        Vec3 at = player.position().add(0, 60, 0);
        var v = AscensionPassage.begin(helper.getLevel(), slots++, List.of(player), at, true, 0, AscensionPassage.Stage.DEPARTURE);
        player.setHealth(player.getMaxHealth());
        for (int i = 0; i < 100; i++) AscensionPassage.tick(v);
        helper.assertTrue(player.isAlive() && player.getHealth() == player.getMaxHealth(), "the void parts round them");
        helper.assertTrue(v.ship == null, "barehanded");
        done(helper, player);
    }

    // ---- the ship ----

    @GameTest(template = "empty")
    public static void theVoidHeartCannotBeMade(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var recipe : level.getRecipeManager().getRecipes()) {
            ItemStack made = recipe.value().getResultItem(level.registryAccess());
            helper.assertFalse(made.is(Shipwright.CORE.get()) || made.is(CrossingShip.ITEM.get()),
                    "no recipe gives " + made + ": " + recipe.id());
        }
        ServerPlayer player = immortal(helper);
        Cultivation c = Cultivation.of(player);
        c.masters = 0;
        c.social.suruhtra = 0;
        helper.assertTrue("vault_master".equals(Shipwright.barred(player)) && !Shipwright.HeartBlock.take(player), "a master first");
        c.masters = 1;
        helper.assertTrue("vault_fragment".equals(Shipwright.barred(player)), "then a remnant");
        c.story.read |= 1 << StoryArc.Entry.REMNANT_LOOM.ordinal();
        helper.assertTrue("vault_suruhtra".equals(Shipwright.barred(player)) && !Shipwright.HeartBlock.take(player), "then the guard");
        c.social.suruhtra = 1;
        helper.assertTrue(Shipwright.HeartBlock.take(player), "and the shrine gives it up");
        helper.assertTrue(player.getInventory().countItem(Shipwright.CORE.get()) == 1, "one");
        helper.assertFalse(Shipwright.HeartBlock.take(player), "and only one for a crossing");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void theVaultLiesSealedUnderTheAvenue(GameTestHelper helper) {
        BlockPos heart = Shipwright.SHRINE;
        helper.assertTrue(SkyIsle.block(heart.getX(), heart.getY(), heart.getZ()).is(Shipwright.HEART.get()), "the shrine is in the isle");
        helper.assertTrue(SkyIsle.block(9, heart.getY(), -24).is(Shipwright.DOOR.get()), "behind its door");
        helper.assertTrue(SkyIsle.block(9, heart.getY(), -20).isAir(), "at the end of a passage");
        helper.assertTrue(Shipwright.sealed(heart) && !Shipwright.sealed(SkyIsle.LANDING), "where no beast may spawn");
        helper.assertFalse(SkyIsle.block(0, heart.getY(), -24).isAir() || SkyIsle.block(11, heart.getY(), -30).isAir(), "and walled in");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theCradleDrawsAShipTogether(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        BlockPos at = new BlockPos(4, 2, 4);
        helper.setBlock(at, Shipwright.CRADLE.get());
        Shipwright.Cradle cradle = helper.getBlockEntity(at);
        for (var part : Shipwright.PARTS) cradle.offer(player, new ItemStack(part.item().get(), Math.min(64, part.count() + 3)));
        helper.assertTrue(cradle.full(), "it holds all it needs");
        helper.assertFalse(cradle.framed(), "but has no posts");
        for (int x : new int[]{2, 6}) for (int z : new int[]{2, 6}) helper.setBlock(new BlockPos(x, 2, z), Blocks.OAK_LOG);
        cradle.report(player);
        for (int i = 0; i < Shipwright.ASSEMBLY; i++) cradle.tick(helper.getLevel());
        var made = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(at)).inflate(4),
                e -> e.getItem().is(CrossingShip.ITEM.get()));
        helper.assertTrue(made.size() == 1, "one ship");
        helper.assertFalse(cradle.full(), "and all of it is spent");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void ironBambooWantsWater(GameTestHelper helper) {
        BlockPos at = new BlockPos(4, 2, 4);
        helper.setBlock(at.below(), SpiritSoil.SOIL.get());
        helper.setBlock(at, Shipwright.SHOOTS.get());
        helper.assertFalse(Shipwright.Shoots.watered(helper.getLevel(), helper.absolutePos(at)), "dry");
        for (int i = 0; i < 200; i++) helper.getBlockState(at).randomTick(helper.getLevel(), helper.absolutePos(at), helper.getLevel().random);
        helper.assertBlockProperty(at, Shipwright.Shoots.AGE, 0);
        helper.setBlock(at.east(3), CourtyardBlocks.AQUEDUCT.get());
        for (int i = 0; i < 400; i++) helper.getBlockState(at).randomTick(helper.getLevel(), helper.absolutePos(at), helper.getLevel().random);
        helper.assertBlockProperty(at, Shipwright.Shoots.AGE, 3);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theShipIsBoardedAndItsWardWearsAway(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        Cultivation.of(player).awakened = false;
        helper.assertTrue(CrossingShip.deploy(player, player.position().add(0, 3, 0)) == null, "not for a mortal root");
        Cultivation.of(player).awakened = true;
        var ship = CrossingShip.deploy(player, player.position().add(0, 3, 0));
        helper.assertTrue(ship != null && ship.waiting() && ship.integrity() == 100, "it unfolds whole");
        helper.assertTrue(CrossingShip.near(player) == ship && ship.party(player).contains(player), "and its owner is aboard");
        helper.assertTrue(CrossingShip.deploy(player, player.position()) == null, "one at a time");
        ship.discard();

        var v = sail(helper, player, AscensionPassage.Stage.DEPARTURE, 100);
        helper.assertTrue(v.ship != null && !v.ship.waiting(), "under sail");
        int before = 100;
        for (int blow : new int[]{45, 30, 20}) {
            v.damage(blow);
            helper.assertTrue(v.ship.integrity() == before - blow && !v.broken, "the hull keeps the count");
            before -= blow;
        }
        player.teleportTo(v.at.x, v.at.y, v.at.z);
        helper.assertTrue(v.sheltered(player), "the ward still stands");
        v.damage(50);
        helper.assertTrue(v.broken && v.integrity == 0 && !v.sheltered(player), "and then it does not");
        player.setHealth(player.getMaxHealth());
        for (int i = 0; i < 20; i++) AscensionPassage.tick(v);
        helper.assertTrue(player.isAlive() && player.getHealth() < player.getMaxHealth(), "the void leans on whoever is left");
        done(helper, player);
    }

    // ---- the crossing ----

    @GameTest(template = "empty")
    public static void noCrossingSkipsAnything(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        // someone who has crossed before gets no shorter road
        Cultivation.of(player).passage.outran = 0;
        Cultivation.of(player).passage.entry = 2;
        var v = sail(helper, player, AscensionPassage.Stage.DEPARTURE, 100);
        Set<AscensionPassage.Stage> seen = EnumSet.noneOf(AscensionPassage.Stage.class);
        int ticks = 0;
        for (; ticks < 12000 && AscensionPassage.of(player) == v; ticks++) {
            var stage = v.stage;
            helper.assertTrue(stage.ordinal() <= seen.size(), "in order: " + stage);
            seen.add(stage);
            v.lifeforms().forEach(VoidCreatures.Lifeform::discard);
            player.setHealth(player.getMaxHealth());
            AscensionPassage.tick(v);
        }
        helper.assertTrue(seen.size() == AscensionPassage.Stage.values().length, "every stretch is sailed: " + seen);
        helper.assertTrue(ticks > 2000, "and none is instant: " + ticks);
        var s = Cultivation.of(player).passage;
        helper.assertTrue(s.stage == 0 && s.arrived == 1, "the ship comes in at the fork");
        helper.assertTrue(s.integrity > 0 && s.outran == (v.integrity > 50 ? 1 : 0), "with what is left of its ward");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void aBrokenCrossingIsTakenUpWhereItWas(GameTestHelper helper) {
        var s = new AscensionPassage.State();
        s.stage = AscensionPassage.Stage.ABYSS.ordinal() + 1;
        s.integrity = 42;
        s.tempered = 3;
        var saved = AscensionPassage.State.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, s).getOrThrow();
        var back = AscensionPassage.State.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(back.stage == s.stage && back.integrity == 42 && back.tempered == 3, "it is written down");
        helper.assertTrue(AscensionPassage.Stage.BARRIER.resume() == AscensionPassage.Stage.RIP, "the hand is met from its start");
        helper.assertTrue(AscensionPassage.Stage.WATCHERS.resume() == AscensionPassage.Stage.WATCHERS, "a wave from its own");
        ServerPlayer player = immortal(helper);
        sail(helper, player, AscensionPassage.Stage.ABYSS, 42);
        helper.assertTrue(Cultivation.of(player).passage.stage == s.stage, "and kept with the player while they sail");
        done(helper, player);
    }

    /** Each kind must be able to do harm of its own accord. */
    private static void hunts(GameTestHelper helper, VoidCreatures.Kind kind) {
        ServerPlayer player = immortal(helper);
        var v = sail(helper, player, AscensionPassage.Stage.SWARM, 100);
        player.teleportTo(v.at.x, v.at.y, v.at.z);
        player.setHealth(player.getMaxHealth());
        var form = VoidCreatures.spawn(helper.getLevel(), kind, v.at.add(12, 2, 0), 1);
        form.ship = v;
        helper.assertTrue(form != null && form.voyage() == v && v.lifeforms().contains(form), "it has found the ship");
        boolean harm = false;
        for (int i = 0; i < 900 && !harm; i++) {
            v.ticks = 1;
            v.storm = 200;
            form.tickCount++;
            form.customServerAiStep();
            form.travel(Vec3.ZERO);
            harm = player.getHealth() < player.getMaxHealth() || v.integrity < 100 || Cultivation.of(player).energy < Cultivation.of(player).maxEnergy();
        }
        helper.assertTrue(harm, kind + " does harm");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void swimmersLunge(GameTestHelper helper) {
        hunts(helper, VoidCreatures.Kind.SCOUT);
    }

    @GameTest(template = "empty")
    public static void lanternLeechesDrink(GameTestHelper helper) {
        hunts(helper, VoidCreatures.Kind.LEECH);
    }

    @GameTest(template = "empty")
    public static void mantasCleave(GameTestHelper helper) {
        hunts(helper, VoidCreatures.Kind.MANTA);
    }

    @GameTest(template = "empty")
    public static void sentinelsBurnTheDeck(GameTestHelper helper) {
        hunts(helper, VoidCreatures.Kind.WATCHER);
    }

    @GameTest(template = "empty")
    public static void tribulationLeapsFromOneToTheNext(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        var v = sail(helper, player, AscensionPassage.Stage.SWARM, 100);
        player.teleportTo(v.at.x, v.at.y, v.at.z + 15);
        var level = helper.getLevel();
        var first = VoidCreatures.spawn(level, VoidCreatures.Kind.SCOUT, v.at, 1);
        var second = VoidCreatures.spawn(level, VoidCreatures.Kind.SCOUT, v.at.add(3, 0, 0), 1);
        var far = VoidCreatures.spawn(level, VoidCreatures.Kind.SCOUT, v.at.add(30, 0, 0), 1);
        first.ship = second.ship = far.ship = v;
        float whole = first.getHealth();
        first.hurt(level.damageSources().lava(), 5);
        helper.assertTrue(whole - first.getHealth() < 2, "fire hardly marks them");
        first.invulnerableTime = 0;
        first.ignite(player);
        helper.assertFalse(first.hurt(level.damageSources().playerAttack(player), 100), "a lit one is past hurting");
        for (int i = 0; i < VoidCreatures.Lifeform.FUSE; i++) first.customServerAiStep();
        helper.assertTrue(first.isRemoved(), "it tears itself apart");
        helper.assertTrue(second.burning() > 0 && far.burning() == 0, "and takes only its neighbour with it");
        helper.assertTrue(v.integrity < 100, "an unanswered burst is felt in the hull");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void theDeepSwallowsAndSpitsOut(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        var v = sail(helper, player, AscensionPassage.Stage.SWALLOWED, 80);
        boolean rained = false;
        int inside = 0;
        for (int i = 0; i < 600 && v.stage == AscensionPassage.Stage.SWALLOWED; i++) {
            player.setHealth(player.getMaxHealth());
            AscensionPassage.tick(v);
            rained |= !v.strikes.isEmpty();
            if (v.ticks == 60) {
                // the pull across must not be mistaken for a fall from the deck
                AscensionPassage.tick(player);
                helper.assertTrue(player.position().distanceTo(v.sea) < 8, "they stay where they were put");
            }
            if (v.ticks >= 60) inside++;
        }
        helper.assertTrue(rained, "colourless lightning falls in there");
        helper.assertTrue(inside >= 300 && inside <= 400, "for fifteen to twenty seconds: " + inside);
        helper.assertTrue(v.stage == AscensionPassage.Stage.RIP && AscensionPassage.of(player) == v, "and the ship comes back out");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void nobodyShouldLookDown(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        var v = sail(helper, player, AscensionPassage.Stage.ABYSS, 100);
        player.setXRot(20);
        for (int i = 0; i < 80; i++) AscensionPassage.tick(v);
        helper.assertTrue(v.looked.isEmpty(), "eyes ahead");
        player.setXRot(75);
        AscensionPassage.tick(v);
        helper.assertTrue(v.looked.contains(player.getUUID()) && player.hasEffect(MobEffects.DARKNESS), "eyes down");
        Cultivation.of(player).social.karma = Karma.LIMIT;
        helper.assertTrue(AscensionPassage.glimpse(player) == AscensionPassage.Sign.REVULSION && player.hasEffect(MobEffects.CONFUSION),
                "the righteous are sickened");
        Cultivation.of(player).social.karma = -Karma.LIMIT;
        helper.assertTrue(AscensionPassage.glimpse(player) == AscensionPassage.Sign.LONGING, "the demonic are homesick");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void surtrsHandFallsAndIsOutrun(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        var v = sail(helper, player, AscensionPassage.Stage.RIP, 90);
        for (int i = 0; i < 200 && v.stage == AscensionPassage.Stage.RIP; i++) AscensionPassage.tick(v);
        helper.assertTrue(v.stage == AscensionPassage.Stage.CHASE, "the hand comes through");
        player.teleportTo(v.at.x, v.at.y, v.at.z);
        player.setHealth(player.getMaxHealth());
        v.chase.slam(player.position());
        for (int i = 0; i < 32; i++) AscensionPassage.tick(v);
        helper.assertTrue(player.getHealth() < player.getMaxHealth() && v.integrity < 90, "the palm lands on both");
        for (int i = 0; i < 1000 && v.stage == AscensionPassage.Stage.CHASE; i++) {
            player.setHealth(player.getMaxHealth());
            AscensionPassage.tick(v);
        }
        helper.assertTrue(v.stage == AscensionPassage.Stage.BARRIER, "the wall between worlds");
        // blows at the prow bring it down before the ship's weight would
        for (int i = 0; i < 40; i++) v.chase.knock(player);
        player.setHealth(player.getMaxHealth());
        AscensionPassage.tick(v);
        helper.assertTrue(AscensionPassage.of(player) == null && Cultivation.of(player).passage.arrived == 1, "and through");
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void surtrsGraspIsPriedLooseOrPaidFor(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        var v = sail(helper, player, AscensionPassage.Stage.CHASE, 90);
        player.teleportTo(v.at.x, v.at.y, v.at.z);
        for (int i = 0; i < 260 && v.chase.grip < 0; i++) {
            player.setHealth(player.getMaxHealth());
            AscensionPassage.tick(v);
        }
        helper.assertTrue(v.chase.grip == 0, "the hand comes for the whole ship");
        player.setHealth(player.getMaxHealth());
        v.strikes.clear();
        float before = v.integrity;
        for (int i = 0; i < SurtrChase.CLOSING; i++) AscensionPassage.tick(v);
        helper.assertTrue(v.integrity < before && player.getHealth() == player.getMaxHealth(), "it bites the hull, not the middle of the deck");
        for (int i = 0; i < 7; i++) v.chase.pry(player);
        helper.assertTrue(v.chase.grip == -1, "enough blows open it");

        before = v.integrity;
        v.ticks = 40;
        v.chase.grasp();
        for (int i = 0; i < SurtrChase.CLOSING + SurtrChase.GRIP; i++) {
            player.setHealth(player.getMaxHealth());
            AscensionPassage.tick(v);
        }
        helper.assertTrue(v.chase.grip == -1 && before - v.integrity > 15, "left alone, it crushes and lets go");
        done(helper, player);
    }

    // ---- the fork ----

    @GameTest(template = "empty")
    public static void allSixShoresCanBeChosen(GameTestHelper helper) {
        ServerPlayer player = immortal(helper);
        Cultivation c = Cultivation.of(player);
        for (var shore : RealmFork.Shore.values()) {
            boolean last = shore == RealmFork.Shore.STAR_GRAVE;
            c.passage.arrived = 1;
            c.passage.outran = 0;
            if (last) {
                helper.assertFalse(RealmFork.choose(player, shore), "its threads hold");
                c.passage.outran = 1;
            }
            helper.assertTrue(RealmFork.choose(player, shore) && RealmFork.open(helper.getLevel(), shore), shore + " opens");
            helper.assertTrue(RealmFork.within(shore, shore.door()), "its door is where its arch is");
            for (var other : RealmFork.Shore.values()) {
                helper.assertTrue(other == shore || !RealmFork.within(other, shore.door()), "and leads nowhere else");
            }
            player.removeAllEffects();
            RealmFork.travel(player, shore);
            helper.assertTrue(c.passage.entry == shore.ordinal() + 1 && c.passage.arrived == 0, "it is where the road begins");
            helper.assertTrue(player.getActiveEffects().size() == 1, "with one blessing");
            String file = "/data/immortalpath/dimension/" + shore.level.location().getPath() + ".json";
            helper.assertTrue(PassageTests.class.getResource(file) != null, "and there is a world there: " + file);
            BlockPos at = shore.pedestal();
            helper.assertTrue(RealmFork.block(at.getX(), at.getY(), at.getZ()).is(RealmFork.PEDESTAL.get()), "its pedestal stands");
        }
        done(helper, player);
    }

    @GameTest(template = "empty")
    public static void everyLandingIsGround(GameTestHelper helper) {
        BlockPos fork = BlockPos.containing(RealmFork.LANDING);
        helper.assertTrue(solid(helper, RealmFork.block(fork.getX(), fork.getY() - 1, fork.getZ())), "the platform");
        for (var shore : RealmFork.Shore.values()) {
            if (shore == RealmFork.Shore.BRIGHT_COLD) continue;
            BlockPos at = ImmortalShores.landing(shore);
            var column = ImmortalShores.land(shore).column(at.getX(), at.getZ());
            helper.assertTrue(solid(helper, column.at(at.getY() - 1)), shore + " has ground");
            var feet = column.at(at.getY());
            helper.assertTrue(feet == null || !solid(helper, feet), shore + " has room to stand");
        }
        helper.succeed();
    }

    private static boolean solid(GameTestHelper helper, net.minecraft.world.level.block.state.BlockState state) {
        return state != null && !state.getCollisionShape(helper.getLevel(), BlockPos.ZERO).isEmpty();
    }
}

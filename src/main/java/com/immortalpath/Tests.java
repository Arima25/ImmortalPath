package com.immortalpath;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.LevelStem;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Run with: gradlew runGameTestServer */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class Tests {
    /**
     * A server player in the level. Epic Fight sends its data to everyone who joins and throws for a connection
     * that never agreed to it, so this is the vanilla mock player with mod payloads switched on.
     */
    @SuppressWarnings("removal")
    static net.minecraft.server.level.ServerPlayer serverPlayer(GameTestHelper helper) {
        return serverPlayer(helper, true);
    }

    /** With {@code creative} off, bosses treat this one as a challenger. */
    @SuppressWarnings("removal")
    static net.minecraft.server.level.ServerPlayer serverPlayer(GameTestHelper helper, boolean creative) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "test-mock-player"), false);
        var player = new net.minecraft.server.level.ServerPlayer(server, helper.getLevel(), cookie.gameProfile(),
                cookie.clientInformation()) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return creative;
            }
        };
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static Player player(GameTestHelper helper) {
        return helper.makeMockPlayer(GameType.SURVIVAL);
    }

    @GameTest(template = "empty")
    public static void trainingStopsAtTheBottleneck(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        helper.assertTrue(c.realm() == RealmTier.MORTAL && c.getVfxTier() == 0, "starts as a mortal");
        Progression.insight(p, 5);
        helper.assertTrue(c.insight == 0, "insight only settles at a bottleneck");
        Cultivation.addTraining(p, 5000);
        helper.assertTrue(c.training == RealmTier.MORTAL.comprehension, "the gauge fills and stops, got " + c.training);
        helper.assertTrue(c.realm() == RealmTier.MORTAL && !c.awakened, "training alone never breaks through");
        helper.assertTrue(Progression.bottlenecked(c), "a bottleneck");
        helper.assertFalse(Progression.meditate(p), "stillness without combat insight does nothing");
        var foe = husk(helper, 2);
        for (int i = 0; i < RealmTier.MORTAL.insight; i++) Progression.struck(p, foe);
        helper.assertTrue(Progression.ready(c), "fighting gives the insight");
        helper.assertTrue(Progression.meditate(p), "and meditation breaks through");
        helper.assertTrue(c.realm() == RealmTier.THREE_FLOWERS && c.training == 0 && c.insight == 0, "a fresh realm");
        helper.assertTrue(c.knows(Skills.Skill.VOID_STEP), "lightness footwork comes with it");
        foe.discard();
        helper.succeed();
    }

    /** A full gauge and full insight: one trigger away from the next realm. */
    private static Cultivation atTheDoor(Player p, RealmTier tier) {
        Progression.setRealm(p, tier);
        Cultivation c = Cultivation.of(p);
        c.training = tier.comprehension;
        c.insight = tier.insight;
        return c;
    }

    @GameTest(template = "empty")
    public static void theRealmLadderGrows(GameTestHelper helper) {
        RealmTier[] tiers = RealmTier.values();
        for (int i = 1; i < tiers.length; i++) {
            helper.assertTrue(tiers[i].maxQi > tiers[i - 1].maxQi && tiers[i].regen > 0
                    && tiers[i].attack > tiers[i - 1].attack && tiers[i].dashCharges >= tiers[i - 1].dashCharges
                    && tiers[i].vfxTier == i, "each realm is greater: " + tiers[i]);
        }
        Player p = player(helper);
        double bare = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        Progression.setRealm(p, RealmTier.PINNACLE);
        helper.assertTrue(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                == bare + RealmTier.PINNACLE.attack, "the realm strikes harder");
        helper.assertTrue(Cultivation.of(p).maxEnergy() == RealmTier.PINNACLE.maxQi, "and holds more qi");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scrollsAndSealsBreakTheHigherBottlenecks(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        Progression.setRealm(p, RealmTier.THREE_FLOWERS);
        helper.assertFalse(Progression.SCROLL.get().apply(p), "nothing to break yet");
        c = atTheDoor(p, RealmTier.THREE_FLOWERS);
        c.insight = 0;
        helper.assertFalse(Progression.SCROLL.get().apply(p), "without insight the words mean nothing");
        c = atTheDoor(p, RealmTier.THREE_FLOWERS);
        c.social.rites = 0b111;
        helper.assertFalse(Progression.meditate(p), "meditation no longer suffices");
        helper.assertTrue(Progression.SCROLL.get().apply(p), "the scroll opens the way");
        helper.assertTrue(c.realm() == RealmTier.FIVE_ENERGIES, "Five Energies");
        c = atTheDoor(p, RealmTier.FIVE_ENERGIES);
        helper.assertFalse(Progression.SCROLL.get().apply(p), "a scroll is too weak for the Pinnacle");
        // what else Pinnacle asks is PinnacleTests' business
        Mastery.passTrial(p, Mastery.Weapon.SWORD);
        c.swordXp = Mastery.xpFor(Mastery.TRIAL_LEVEL);
        c.alchemyXp = Mastery.xpFor(Progression.PINNACLE_ALCHEMY);
        c.masters = 1;
        helper.assertTrue(Progression.SEAL.get().apply(p), "a seal is not");
        helper.assertTrue(c.realm() == RealmTier.PINNACLE, "Ultimate Pinnacle");
        helper.assertTrue(p.getInventory().countItem(Ascension.TALISMAN.get()) == 1, "the sky gate sends its talisman");
        atTheDoor(p, RealmTier.PINNACLE);
        helper.assertFalse(Progression.SEAL.get().apply(p), "no writing leads to immortality");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void steleAndInheritanceTeachDifferently(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        helper.assertTrue(SectContent.SteleBlock.touch(p), "the stele teaches");
        helper.assertTrue(c.training == RealmTier.MORTAL.comprehension / 4, "a quarter of the gauge, got " + c.training);
        helper.assertFalse(SectContent.SteleBlock.touch(p), "but only once a day");

        helper.assertTrue(SectContent.InheritanceItem.apply(p), "the legacy passes on");
        helper.assertTrue(c.insight == RealmTier.MORTAL.insight, "all the insight of this realm");
        helper.assertTrue(java.util.Arrays.stream(Skills.Skill.values()).anyMatch(c::knows), "and a lost art");
        helper.assertFalse(c.awakened, "it no longer awakens");
        for (Skills.Skill skill : Skills.Skill.values()) {
            if (skill.rank < Cultivation.AWAKENED) Cultivation.learn(p, skill);
        }
        helper.assertFalse(SectContent.InheritanceItem.apply(p), "kept when it has nothing to give");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theSkyGateOpensOnlyAtThePinnacle(GameTestHelper helper) {
        var p = serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        atTheDoor(p, RealmTier.FIVE_ENERGIES);
        helper.assertFalse(Ascension.ascend(p), "not before the Pinnacle");
        Cultivation c = atTheDoor(p, RealmTier.PINNACLE);
        c.insight = 0;
        helper.assertFalse(Ascension.ascend(p), "nor without insight");
        atTheDoor(p, RealmTier.PINNACLE);
        helper.assertTrue(Ascension.ascend(p), "the gate opens");
        helper.assertFalse(c.awakened, "but heaven must be answered first");
        TrialTests.weather(helper, p);
        helper.assertTrue(c.awakened && c.realm() == RealmTier.QI_CONDENSATION && SpiritRoot.asleep(c), "Qi Condensation, its root asleep");
        helper.assertTrue(c.knows(Skills.Skill.QI_EDGE), "with Qi Edge");

        p.getServer().getPlayerList().remove(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theSkyIsleIsVastAndHollow(GameTestHelper helper) {
        var level = helper.getLevel();
        int gateY = SkyIsle.TERRACE + 8;
        helper.assertTrue(SkyIsle.block(200, SkyIsle.SURFACE - 6, 0).is(Ascension.CLOUDSTONE.get()), "it is hundreds wide");
        helper.assertTrue(SkyIsle.block(300, SkyIsle.SURFACE, 0).isAir(), "and ends in open sky");
        helper.assertTrue(SkyIsle.block(0, 2, 0).isAir(), "with nothing under it");
        helper.assertTrue(SkyIsle.block(0, 230, SkyIsle.PEAK_Z).is(Ascension.CLOUDSTONE.get()), "the peak stands high");
        helper.assertTrue(SkyIsle.block(3, gateY, SkyIsle.GATE_Z - 3).is(Ascension.GATE_DOOR.get()), "sealed doors");
        helper.assertTrue(SkyIsle.block(0, gateY, SkyIsle.GATE_Z - 3).is(Ascension.GATE.get()), "with a lit seam");
        helper.assertTrue(SkyIsle.block(3, gateY, SkyIsle.GATE_Z).isAir(), "set back in an arch");
        helper.assertTrue(SkyIsle.archHalf(SkyIsle.ARCH_HEIGHT) < SkyIsle.archHalf(1), "that comes to a point");

        // room to arrive, and a walk up to the doors that never rises more than a step at a time
        BlockPos landing = SkyIsle.LANDING;
        helper.assertTrue(SkyIsle.block(landing.getX(), landing.getY(), landing.getZ()).isAir()
                && !SkyIsle.block(landing.getX(), landing.getY() - 1, landing.getZ()).isAir(), "a place to land");
        int last = SkyIsle.SURFACE;
        for (int z = landing.getZ(); z >= SkyIsle.GATE_Z - 2; z--) {
            var column = new SkyIsle.Column(1, z);
            int ground = column.top;
            helper.assertTrue(z < SkyIsle.GATE_Z + 1 || ground - last >= 0 && ground - last <= 1, "a walkable stair at " + z);
            last = ground;
        }

        int hollow = 0;
        for (int x = -60; x <= -25; x++) {
            for (int z = -125; z <= -95; z++) {
                if (SkyIsle.block(x, 134, z).isAir()) hollow++;
            }
        }
        helper.assertTrue(hollow > 200, "caves in the mountain, got " + hollow);
        helper.assertTrue(SkyIsle.block(-100, 124, -80).isAir(), "with a mouth to walk in by");

        for (var state : new net.minecraft.world.level.block.state.BlockState[]{Ascension.PEAK_ROCK.get().defaultBlockState(),
                Ascension.GATE_DOOR.get().defaultBlockState(), Ascension.STAIRS.get().defaultBlockState()}) {
            helper.assertTrue(state.getDestroySpeed(level, BlockPos.ZERO) < 0, "nothing breaks the isle: " + state);
        }
        var ops = RegistryOps.create(JsonOps.INSTANCE, level.getServer().registryAccess());
        try (var in = Tests.class.getResourceAsStream("/data/immortalpath/dimension/sky_isle.json")) {
            var json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            LevelStem.CODEC.parse(ops, json).getOrThrow();
        } catch (Exception e) {
            helper.fail("sky isle dimension: " + e.getMessage());
        }
        helper.succeed();
    }

    /** A still beast with its mind switched off, so only the called blow acts. */
    private static <T extends net.minecraft.world.entity.Mob> T beast(GameTestHelper helper,
            net.minecraft.world.entity.EntityType<T> type, BlockPos at) {
        T mob = helper.spawnWithNoFreeWill(type, at);
        mob.setNoAi(true);
        mob.setYRot(0);
        mob.setYBodyRot(0);
        return mob;
    }

    @GameTest(template = "empty")
    public static void thePythonCanBeForcedToLetGo(GameTestHelper helper) {
        var python = beast(helper, IsleBeasts.PYTHON.get(), new BlockPos(4, 1, 4));
        Player p = player(helper);
        Progression.setRealm(p, RealmTier.QI_CONDENSATION); // an equal, so the numbers are plain
        python.coil(p);
        helper.assertTrue(python.held() == p, "coiled");
        python.invulnerableTime = 0;
        python.hurt(p.damageSources().playerAttack(p), IsleBeasts.Python.BREAK / 2);
        helper.assertTrue(python.held() == p, "a light wound is not enough");
        python.invulnerableTime = 0;
        python.hurt(p.damageSources().playerAttack(p), IsleBeasts.Python.BREAK);
        helper.assertTrue(python.held() == null && python.stance() == IsleBeasts.GreatBeast.SPENT, "it lets go, stunned");
        python.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theThunderbirdStrikesOnlyTheMark(GameTestHelper helper) {
        var bird = beast(helper, IsleBeasts.THUNDERBIRD.get(), new BlockPos(4, 3, 4));
        var prey = husk(helper, 2);
        bird.setTarget(prey);
        bird.call(prey);
        helper.assertTrue(bird.mark() != null && bird.stance() == IsleBeasts.GreatBeast.WINDING, "the sky is marked");
        prey.teleportTo(prey.getX() + 5, prey.getY(), prey.getZ());
        bird.strike();
        helper.assertTrue(prey.getHealth() == prey.getMaxHealth(), "stepping off the mark avoids it");
        bird.call(prey);
        bird.strike();
        helper.assertTrue(prey.getHealth() < prey.getMaxHealth(), "standing on it does not");
        bird.discard();
        prey.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theTyrantIsArmouredOnlyInFront(GameTestHelper helper) {
        var tyrant = beast(helper, IsleBeasts.TYRANT.get(), new BlockPos(4, 1, 4));
        Player p = player(helper);
        Progression.setRealm(p, RealmTier.QI_CONDENSATION); // an equal, so the numbers are plain
        p.setPos(tyrant.getX(), tyrant.getY(), tyrant.getZ() + 3);
        tyrant.hurt(p.damageSources().playerAttack(p), 30);
        float front = tyrant.getMaxHealth() - tyrant.getHealth();
        tyrant.setHealth(tyrant.getMaxHealth());
        tyrant.invulnerableTime = 0;
        p.setPos(tyrant.getX(), tyrant.getY(), tyrant.getZ() - 3);
        tyrant.hurt(p.damageSources().playerAttack(p), 30);
        float back = tyrant.getMaxHealth() - tyrant.getHealth();
        helper.assertTrue(back > front * 1.8f, "the back is soft: " + front + " before, " + back + " behind");

        tyrant.setTarget(p);
        p.setOnGround(false);
        float full = p.getHealth();
        tyrant.slam();
        helper.assertTrue(p.getHealth() == full, "a jump clears the slam");
        tyrant.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aHigherRealmIsNearlyUntouchable(GameTestHelper helper) {
        var elder = helper.spawnWithNoFreeWill(Foes.IRON_ELDER.get(), new BlockPos(4, 1, 4));
        Player mortal = player(helper), peer = player(helper);
        Progression.setRealm(peer, RealmTier.PINNACLE);
        var entry = Threat.of(elder);
        helper.assertTrue(entry.rank() == Threat.Rank.BOSS && elder.getMaxHealth() > 250, "a boss, and tough");
        helper.assertTrue(Threat.taken(entry, mortal) >= 2.4f && Threat.taken(entry, peer) == 1, "it hits a mortal hard");
        helper.assertTrue(Threat.dealt(entry, mortal) < 0.3f && Threat.dealt(entry, peer) == 1, "and barely feels one");
        mortal.setPos(elder.getX() + 2, elder.getY(), elder.getZ());
        mortal.hurt(elder.damageSources().mobAttack(elder), (float) elder.getAttributeValue(
                net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
        helper.assertTrue(!mortal.isAlive(), "one blow ends a mortal, " + mortal.getHealth() + " left");
        elder.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rollAndParryAnswerABlow(GameTestHelper helper) {
        var husk = husk(helper, 2);
        Player p = player(helper);
        p.setPos(husk.getX(), husk.getY(), husk.getZ() - 2);
        p.setYRot(0); // facing it
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        var blow = husk.damageSources().mobAttack(husk);

        helper.assertTrue(Guard.parry(p), "a sword can parry");
        helper.assertFalse(Guard.parry(p), "but not again at once");
        p.hurt(blow, 5);
        helper.assertTrue(p.getHealth() == p.getMaxHealth(), "the blow is turned aside");
        helper.assertTrue(husk.hasEffect(Arsenal.STUNNED), "and the attacker stumbles");
        Guard.unblockable(() -> p.hurt(blow, 5));
        helper.assertTrue(p.getHealth() < p.getMaxHealth(), "an unparryable blow goes through");

        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        float stamina = Cultivation.of(p).energy;
        helper.assertTrue(Guard.roll(p), "a mortal can roll");
        helper.assertTrue(Cultivation.of(p).energy == stamina - Guard.ROLL_COST, "for stamina");
        Guard.unblockable(() -> p.hurt(blow, 5));
        helper.assertTrue(p.getHealth() == p.getMaxHealth(), "and passes through anything");
        helper.runAfterDelay(Guard.IFRAMES + 2, () -> {
            p.invulnerableTime = 0;
            p.hurt(blow, 5);
            helper.assertTrue(p.getHealth() < p.getMaxHealth(), "only for an instant");
            husk.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void everyChampionHasItsOwnMoves(GameTestHelper helper) {
        String[] bosses = {"sect_master", "frost_elder", "iron_elder"};
        String[] lesser = {"bandit_chieftain", "jade_python", "thunderbird", "stoneback_tyrant"};
        var own = new java.util.HashSet<String>();
        for (String name : java.util.stream.Stream.of(bosses, lesser).flatMap(java.util.Arrays::stream).toList()) {
            var set = Moves.set(name);
            helper.assertTrue(set != null && !set.moves().isEmpty(), name + " has moves");
            helper.assertTrue(own.add(set.unique().name()) && own.add(set.ultimate().name()),
                    name + " has a signature and an ultimate like no other");
            helper.assertTrue(set.ultimate().beats().size() >= 3, "an ultimate is an ordeal");
        }

        var elder = helper.spawn(SectContent.MASTER.get(), new BlockPos(4, 1, 4));
        var chief = helper.spawn(Foes.CHIEFTAIN.get(), new BlockPos(2, 1, 2));
        helper.assertTrue(Moves.of(elder).boss() && !Moves.of(chief).boss(), "only a boss has a health bar");
        chief.discard();

        var champion = Moves.of(elder);
        Player p = player(helper);
        p.setPos(elder.getX(), elder.getY(), elder.getZ() + 3);
        elder.setTarget(p);
        champion.begin(champion.set.moves().get(0), p);
        helper.assertTrue(Moves.winding(elder) && champion.threatens(p), "the cleave is shown where the foe stands");
        p.setPos(elder.getX(), elder.getY(), elder.getZ() - 6);
        helper.assertFalse(champion.threatens(p), "and can be stepped out of");
        champion.begin(champion.set.ultimate(), p);
        p.setPos(elder.getX(), elder.getY(), elder.getZ() + 3);
        helper.assertTrue(champion.threatens(p), "the furnace begins underfoot");
        champion.strike();
        helper.assertFalse(champion.threatens(p), "then the safe ground is at its master's feet");
        for (int i = 0; i < champion.set.poise(); i++) Moves.parried(elder);
        helper.assertTrue(Moves.staggered(elder) && champion.move() == null, "enough parries break its stance");
        elder.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theGreatSectsStandInTheWorld(GameTestHelper helper) {
        var level = helper.getLevel();
        var placed = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        BlockPos high = helper.absolutePos(new BlockPos(4, 1, 4)).above(120);
        for (String sect : new String[]{"loom", "thunder", "lantern", "cinder", "frost", "iron"}) {
            helper.assertTrue(placed.containsKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    ImmortalPath.MODID, sect + "_compound")), sect + " generates");
            helper.assertTrue(SectCompounds.build(level, high, sect), sect + " can be raised");
            var gate = level.getBlockState(high).getBlock();
            helper.assertTrue(gate instanceof SectContent.SectGateBlock, "with its gate in the middle");
            helper.assertTrue(level.getBlockState(high.offset(3, 0, 0)).isAir()
                    && !level.getBlockState(high.offset(3, -1, 0)).isAir(), "and a floor to fight on");
            for (BlockPos p : BlockPos.betweenClosed(high.offset(-10, -17, -10), high.offset(10, 8, 10))) {
                level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            }
        }
        var biomes = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var homes = java.util.Map.of("loom", net.minecraft.world.level.biome.Biomes.PLAINS,
                "cinder", net.minecraft.world.level.biome.Biomes.SAVANNA,
                "frost", net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS,
                "iron", net.minecraft.world.level.biome.Biomes.WINDSWEPT_HILLS,
                "thunder", net.minecraft.world.level.biome.Biomes.STONY_PEAKS,
                "lantern", net.minecraft.world.level.biome.Biomes.OCEAN);
        homes.forEach((sect, biome) -> {
            var court = placed.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    ImmortalPath.MODID, sect + "_compound"));
            helper.assertTrue(biomes.getOrThrow(biome).getGenerationSettings().features().stream()
                    .anyMatch(step -> step.stream().anyMatch(f -> f.value() == court)), sect + " has its country");
        });
        var own = new java.util.HashSet<String>();
        for (var type : java.util.List.of(Foes.LANTERN_ELDER)) {
            var elder = helper.spawnWithNoFreeWill(type.get(), new BlockPos(4, 1, 4));
            String name = type.getId().getPath();
            var set = Moves.set(name);
            helper.assertTrue(elder.isMaster() && Threat.of(elder).rank() == Threat.Rank.BOSS && Moves.of(elder).boss(),
                    name + " is a boss");
            helper.assertTrue(set != null && own.add(set.unique().name()) && own.add(set.ultimate().name())
                    && !Moves.hidden(name).isEmpty() && own.add(Moves.hidden(name).get(0).move().name()),
                    name + " has moves like no other, one of them hidden");
            elder.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theCinderMasterWallsTheFieldInFire(GameTestHelper helper) {
        var master = helper.spawnWithNoFreeWill(SectContent.MASTER.get(), new BlockPos(4, 1, 4));
        var champion = Moves.of(master);
        Player p = player(helper);
        p.setPos(master.getX() + 11, master.getY(), master.getZ());
        champion.phases();
        helper.assertFalse(champion.burns(p), "no wall while he is fresh");
        master.setHealth(master.getMaxHealth() * 0.6f);
        champion.phases();
        helper.assertTrue(champion.burns(p), "fire rings the field");
        p.setPos(master.getX() + 5, master.getY(), master.getZ());
        helper.assertFalse(champion.burns(p), "and the ground within is still safe");
        helper.assertTrue(Moves.hidden("sect_master").size() == 3, "he keeps three moves back");
        master.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oldSavesKeepTheirStanding(GameTestHelper helper) {
        var saved = Cultivation.CODEC.encodeStart(JsonOps.INSTANCE, new Cultivation()).getOrThrow().getAsJsonObject();
        saved.remove("realm");
        saved.addProperty("training", 500);
        var loaded = Cultivation.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(loaded.realm() == RealmTier.FIVE_ENERGIES && loaded.training == 0,
                "a second-rate artist has Five Energies, got " + loaded.realm());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sectArtsCostQiAndCanBeDodged(GameTestHelper helper) {
        var elder = helper.spawnWithNoFreeWill(SectContent.MASTER.get(), new BlockPos(4, 1, 4));
        var npc = (MortalSectNpc) elder;
        Player p = player(helper);
        atTheDoor(p, RealmTier.THREE_FLOWERS).insight = 0;
        p.setPos(npc.getX() + 2, npc.getY(), npc.getZ());
        npc.setTarget(p);
        helper.assertTrue(npc.begin(MortalSectNpc.ELDER_THRUST, p), "the elder raises the blade");
        helper.assertTrue(npc.winding() && npc.guarding(), "a glowing guard warns of the thrust");
        p.setPos(npc.getX() - 12, npc.getY(), npc.getZ());
        npc.strike();
        helper.assertTrue(Cultivation.of(p).insight == 3, "a clean dodge teaches, got " + Cultivation.of(p).insight);
        helper.assertTrue(npc.begin(MortalSectNpc.ELDER_THRUST, p) && npc.begin(MortalSectNpc.ELDER_THRUST, p),
                "three thrusts");
        helper.assertFalse(npc.begin(MortalSectNpc.ELDER_THRUST, p), "then no qi is left");
        elder.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gatekeepersGrowAndLeaveWriting(GameTestHelper helper) {
        // high above the other tests, so their sect fighters do not count as a running challenge
        BlockPos gate = helper.absolutePos(new BlockPos(4, 90, 4));
        for (int x = -2; x <= 10; x++) {
            for (int z = -2; z <= 10; z++) helper.setBlock(new BlockPos(x, 90, z), Blocks.STONE);
        }
        Player p = player(helper);
        atTheDoor(p, RealmTier.FIVE_ENERGIES);
        Cultivation.of(p).sectWins = 2;
        helper.assertTrue(SectContent.SECT_GATE.get().open(helper.getLevel(), gate, p, 0), "the elder comes alone");
        var area = new net.minecraft.world.phys.AABB(gate).inflate(8);
        var fighters = helper.getLevel().getEntitiesOfClass(SectContent.SectFighter.class, area);
        helper.assertTrue(fighters.size() == 1 && fighters.get(0).isMaster(), "alone, got " + fighters.size());
        var elder = (MortalSectNpc) fighters.get(0);
        helper.assertTrue(elder.gateRank() == 3 && elder.getMaxHealth() > 100 * 2, "stronger than the last");
        elder.hurt(p.damageSources().playerAttack(p), 10000);
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area)
                .stream().anyMatch(e -> e.getItem().is(Progression.SEAL.get())), "and leaves a seal");
        elder.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void skillsNeedLearningAndEnergy(GameTestHelper helper) {
        Player p = player(helper);
        helper.assertFalse(Skills.use(p, Skills.Skill.REED_STEP), "unlearned skill must not fire");
        Cultivation.learn(p, Skills.Skill.REED_STEP);
        helper.assertTrue(Skills.use(p, Skills.Skill.REED_STEP), "learned skill fires");
        helper.assertTrue(Cultivation.of(p).energy == RealmTier.MORTAL.maxQi - 15, "it costs 15 energy");
        helper.assertFalse(Skills.use(p, Skills.Skill.REED_STEP), "cooldown blocks a second use");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void weaponArtFollowsTheHeldWeapon(GameTestHelper helper) {
        Player p = player(helper);
        Progression.setRealm(p, RealmTier.THREE_FLOWERS);
        Cultivation.learn(p, Skills.Skill.HUNTING_STAR);
        helper.assertFalse(Skills.weaponArt(p), "an empty hand has no art");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        helper.assertFalse(Skills.weaponArt(p), "the sword art has not been learned");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        helper.assertTrue(Skills.weaponArt(p), "the bow art fires");
        helper.assertTrue(Cultivation.of(p).starUntil > helper.getLevel().getGameTime(), "the next arrow is primed");
        helper.assertTrue(Mastery.weapon(new ItemStack(Wild.IRON_SPEAR.get())) == Mastery.Weapon.SPEAR,
                "a spear is not a sword");
        helper.succeed();
    }

    /** Through the event bus: the art must change the next arrow from a bow, and only that one. */
    @GameTest(template = "empty")
    public static void huntingStarRidesTheNextShot(GameTestHelper helper) {
        var p = serverPlayer(helper, false);
        Progression.setRealm(p, RealmTier.THREE_FLOWERS);
        Cultivation.learn(p, Skills.Skill.HUNTING_STAR);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        helper.assertTrue(Skills.weaponArt(p), "the bow art is drawn");
        var blade = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), p, new ItemStack(Items.ARROW),
                new ItemStack(Items.IRON_SWORD));
        helper.getLevel().addFreshEntity(blade);
        helper.assertTrue(!HuntingStar.carries(blade) && HuntingStar.primed(p), "only a bow looses the star");
        var first = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), p, new ItemStack(Items.ARROW),
                new ItemStack(Items.BOW));
        double plain = first.getBaseDamage();
        helper.getLevel().addFreshEntity(first);
        var second = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), p, new ItemStack(Items.ARROW),
                new ItemStack(Items.BOW));
        helper.getLevel().addFreshEntity(second);
        boolean rode = HuntingStar.carries(first) && first.getBaseDamage() == plain * 3;
        boolean once = !HuntingStar.carries(second) && second.getBaseDamage() == plain && !HuntingStar.primed(p);
        blade.discard();
        first.discard();
        second.discard();
        p.getServer().getPlayerList().remove(p);
        helper.assertTrue(rode, "the next shot is three times as heavy");
        helper.assertTrue(once, "and the one after is an ordinary arrow");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tooManyPillsPoison(GameTestHelper helper) {
        Player p = player(helper);
        Progression.setRealm(p, RealmTier.FIVE_ENERGIES); // room in the gauge for two pills
        helper.assertTrue(Wild.MARROW_PILL.get().swallow(p), "first dose is safe");
        helper.assertTrue(Wild.MARROW_PILL.get().swallow(p), "second dose is safe");
        helper.assertFalse(Wild.MARROW_PILL.get().swallow(p), "third dose backfires");
        helper.assertTrue(Cultivation.of(p).training == 200, "a backfired pill gives nothing");
        helper.assertTrue(p.hasEffect(MobEffects.POISON), "and poisons");
        helper.assertTrue(Wild.ANTIDOTE_PILL.get().swallow(p), "the antidote is always safe");
        helper.assertFalse(p.hasEffect(MobEffects.POISON), "and clears the poison");
        helper.assertTrue(Cultivation.of(p).toxicity == 50, "and sheds toxicity");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void masteryAndVenomStrengthenHits(GameTestHelper helper) {
        Player p = player(helper);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        var boar = helper.spawnWithNoFreeWill(Wild.CINDER_BOAR.get(), new BlockPos(4, 1, 4));
        Cultivation.of(p).trials = 1 << Mastery.Weapon.SWORD.ordinal();
        Mastery.addXp(p, Mastery.Weapon.SWORD, Mastery.xpFor(Mastery.MAX_MASTERY));
        Cultivation.of(p).venom = 1;
        boar.hurt(p.damageSources().playerAttack(p), 10);
        helper.assertTrue(Math.abs(boar.getMaxHealth() - boar.getHealth() - 15) < 0.01f,
                "mastery 10 adds half again, took " + (boar.getMaxHealth() - boar.getHealth()));
        helper.assertTrue(boar.hasEffect(MobEffects.POISON), "venom poisons");
        helper.assertTrue(Cultivation.of(p).venom == 0, "and is used up");
        boar.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beastsSpawn(GameTestHelper helper) {
        var boar = helper.spawn(Wild.CINDER_BOAR.get(), new BlockPos(2, 1, 2));
        var widow = helper.spawn(Wild.MIRE_WIDOW.get(), new BlockPos(6, 1, 2));
        var ape = helper.spawn(Wild.CRAG_APE.get(), new BlockPos(4, 1, 6));
        helper.assertTrue(boar.getMaxHealth() > 50 && widow.getMaxHealth() > 30 && ape.getMaxHealth() > 100,
                "beasts have their own attributes");
        boar.discard();
        widow.discard();
        ape.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void regressionKeepsArtsAndTrainsFaster(GameTestHelper helper) {
        Player old = player(helper);
        helper.assertTrue(helper.getLevel().getGameRules().getBoolean(Regression.RULE), "regression is on by default");
        Cultivation.awaken(old);
        Cultivation.learn(old, Skills.Skill.REED_STEP);
        Cultivation.of(old).swordXp = 90;
        Cultivation.of(old).sectWins = 2;
        Player reborn = player(helper);
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(reborn, old, true));
        Cultivation c = Cultivation.of(reborn);
        helper.assertTrue(c.regressions == 1, "one past life");
        helper.assertTrue(c.knows(Skills.Skill.REED_STEP) && c.swordXp == 90, "arts and mastery are remembered");
        helper.assertTrue(c.rank() == 0 && !c.awakened && c.root == 0 && c.sectWins == 0, "the body starts over");
        for (int i = 0; i < 8; i++) Cultivation.addTraining(reborn, 1);
        helper.assertTrue(c.training == 10, "second life trains a quarter faster, got " + c.training);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deathLeavesAGraveForItsOwner(GameTestHelper helper) {
        // only a real server player collects its drops and respawns, so the whole death is exercised
        var p = serverPlayer(helper);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        p.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        p.getInventory().add(new ItemStack(Items.IRON_HELMET));
        Cultivation.addTraining(p, 500);
        Cultivation.learn(p, Skills.Skill.REED_STEP);
        p.die(p.damageSources().genericKill());
        helper.assertTrue(helper.getLevel().getBlockState(at).is(Regression.GRAVE.get()),
                "a grave marks the death at " + at + ", recorded " + Cultivation.of(p).grave);
        helper.assertTrue(p.getInventory().isEmpty(), "the dead carry nothing");

        var players = helper.getLevel().getServer().getPlayerList();
        var reborn = players.respawn(p, false, Entity.RemovalReason.KILLED);
        Cultivation c = Cultivation.of(reborn);
        int lives = c.regressions, training = c.training;
        boolean remembers = c.knows(Skills.Skill.REED_STEP);
        players.remove(reborn);
        helper.assertTrue(lives == 1 && training == 0 && remembers, "respawning starts the next life");

        Player stranger = player(helper);
        helper.assertFalse(Regression.GraveBlock.reclaim(helper.getLevel(), at, stranger), "strangers are refused");
        Player owner = player(helper);
        owner.setUUID(p.getUUID());
        helper.assertTrue(Regression.GraveBlock.reclaim(helper.getLevel(), at, owner), "the owner recovers it");
        helper.assertTrue(owner.getInventory().countItem(Items.DIAMOND) == 3, "diamonds return");
        helper.assertTrue(owner.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "armour goes back on");
        helper.assertTrue(helper.getLevel().getBlockState(at).isAir(), "the grave is gone");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pendantOpensASanctumThatOutlivesDeath(GameTestHelper helper) {
        var p = serverPlayer(helper);
        var players = helper.getLevel().getServer().getPlayerList();
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        helper.assertFalse(Artifact.toggle(p), "no sanctum without the pendant");
        helper.assertTrue(Artifact.PendantItem.bind(p), "the pendant binds");
        helper.assertFalse(Artifact.PendantItem.bind(p), "only once");
        // the test server loads no extra dimensions, so the key must refuse politely here
        helper.assertFalse(Artifact.toggle(p), "no sanctum to open in the test world");
        Cultivation c = Cultivation.of(p);
        int sanctum = c.sanctum, next = c.regressed().sanctum;
        players.remove(p);
        helper.assertTrue(sanctum > 0 && next == sanctum, "the soul keeps it through death");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sanctumPlatformIsBuiltOnce(GameTestHelper helper) {
        BlockPos centre = helper.absolutePos(new BlockPos(4, 30, 4));
        var level = helper.getLevel();
        Artifact.build(level, centre);
        helper.assertTrue(level.getBlockState(centre).is(Blocks.MOSS_BLOCK), "moss floor");
        helper.assertTrue(level.getBlockState(centre.offset(3, 1, 2)).is(Wild.DEW_GRASS.get()), "spirit grass grows");
        helper.assertTrue(level.getBlockState(centre.offset(-3, 1, 2)).is(Wild.VENOM_LILY.get()), "venom lily grows");
        level.removeBlock(centre, false);
        Artifact.build(level, centre);
        helper.assertTrue(level.getBlockState(centre).isAir(), "mined blocks are not handed out again");
        helper.succeed();
    }

    /** Parses the dimension files with the game's own codecs, since the test server never loads them. */
    @GameTest(template = "empty")
    public static void sanctumDimensionFilesParse(GameTestHelper helper) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().getServer().registryAccess());
        try (var in = Tests.class.getResourceAsStream("/data/immortalpath/dimension/inner_sanctum.json")) {
            var json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            LevelStem.CODEC.parse(ops, json).getOrThrow();
        } catch (Exception e) {
            helper.fail("inner sanctum dimension: " + e.getMessage());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void spiritTeachesForBeastCores(GameTestHelper helper) {
        Player p = player(helper);
        helper.assertTrue(Artifact.RemnantSpirit.teach(p) == null, "no lesson without a core");
        p.getInventory().add(new ItemStack(Wild.BEAST_CORE.get(), 3));
        helper.assertTrue(Artifact.RemnantSpirit.teach(p) == Skills.Skill.REED_STEP, "first art first");
        helper.assertTrue(Artifact.RemnantSpirit.teach(p) == Skills.Skill.QUARRY_PALM, "then the next");
        helper.assertTrue(Artifact.RemnantSpirit.teach(p) == null, "the rest need a higher rank");
        helper.assertTrue(p.getInventory().countItem(Wild.BEAST_CORE.get()) == 1, "advice costs nothing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bannerGathersAndReleasesSouls(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        var first = helper.spawnWithNoFreeWill(Wild.CINDER_BOAR.get(), new BlockPos(2, 2, 2));
        first.hurt(p.damageSources().playerAttack(p), 100);
        helper.assertTrue(c.banner.souls == 0, "no banner, no soul");
        p.getInventory().add(new ItemStack(SoulBanner.BANNER.get()));
        var second = helper.spawnWithNoFreeWill(Wild.CINDER_BOAR.get(), new BlockPos(6, 2, 2));
        second.hurt(p.damageSources().playerAttack(p), 100);
        helper.assertTrue(c.banner.souls == 1 && c.banner.demon == 2, "the banner takes the soul and the demon feeds");
        var shade = SoulBanner.release(p);
        helper.assertTrue(shade != null && c.banner.souls == 0, "the soul walks out");
        helper.assertFalse(shade.hurt(p.damageSources().playerAttack(p), 5), "its master cannot harm it");
        shade.discard();
        helper.assertTrue(SoulBanner.release(p) == null, "an empty banner releases nothing");
        helper.assertTrue(c.regressed().banner.souls == 0, "death scatters the souls");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void heartDemonComesAndCanBeSlain(GameTestHelper helper) {
        Player p = player(helper);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        SoulBanner.feed(p, SoulBanner.DEMON_LIMIT);
        var demons = helper.getLevel().getEntitiesOfClass(SoulBanner.Shade.class,
                new net.minecraft.world.phys.AABB(at).inflate(3), SoulBanner.Shade::isDemon);
        helper.assertTrue(demons.size() == 1, "a full demon walks out");
        helper.assertTrue(Cultivation.of(p).banner.demon == 50, "leaving half its hold behind");
        demons.get(0).hurt(p.damageSources().playerAttack(p), 1000);
        helper.assertTrue(Cultivation.of(p).banner.demon == 0, "slaying it clears the mind");
        helper.assertTrue(Cultivation.of(p).training >= 50, "and is a lesson");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void shadeFightsForItsMaster(GameTestHelper helper) {
        // high above the other tests, so the shade cannot reach their monsters
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 6; z++) helper.setBlock(new BlockPos(x, 40, z), Blocks.STONE);
        }
        var p = serverPlayer(helper);
        BlockPos at = helper.absolutePos(new BlockPos(3, 41, 3));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Cultivation.of(p).banner.souls = 1;
        var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(5, 41, 5));
        var shade = SoulBanner.release(p);
        helper.succeedWhen(() -> {
            helper.assertTrue(husk.getHealth() < husk.getMaxHealth(), "the shade has not struck yet");
            shade.discard();
            husk.discard();
            helper.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    /** A player standing on the floor, facing south (+Z), holding the given weapon. */
    private static Player armed(GameTestHelper helper, net.minecraft.world.item.Item item) {
        Player p = player(helper);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 2));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        return p;
    }

    private static net.minecraft.world.entity.monster.Husk husk(GameTestHelper helper, int z) {
        return helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(4, 2, z));
    }

    @GameTest(template = "empty")
    public static void bladesAfflict(GameTestHelper helper) {
        var target = husk(helper, 4);
        Player p = armed(helper, Arsenal.DAO.get());
        Arsenal.DAO.get().hurtEnemy(p.getMainHandItem(), target, p);
        Arsenal.GREAT_SABRE.get().hurtEnemy(p.getMainHandItem(), target, p);
        Arsenal.IRON_STAFF.get().hurtEnemy(p.getMainHandItem(), target, p);
        helper.assertTrue(target.hasEffect(Arsenal.BLEEDING) && target.hasEffect(Arsenal.SUNDERED)
                && target.hasEffect(Arsenal.STUNNED), "bleeding, sundered and stunned");
        helper.assertTrue(Mastery.weapon(new ItemStack(Arsenal.GUANDAO.get())) == Mastery.Weapon.SPEAR, "guandao is a polearm");
        helper.assertTrue(new ItemStack(Arsenal.JIAN.get()).is(net.minecraft.tags.ItemTags.SWORDS), "jian is a sword");
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(target.getHealth() < target.getMaxHealth(), "bleeding draws blood");
            target.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void daggersRewardBackstabs(GameTestHelper helper) {
        var front = husk(helper, 4);
        var back = husk(helper, 4);
        front.setYRot(180);
        back.setYRot(0);
        Player p = armed(helper, Arsenal.TWIN_DAGGERS.get());
        front.hurt(p.damageSources().playerAttack(p), 6);
        back.hurt(p.damageSources().playerAttack(p), 6);
        helper.assertTrue(back.getHealth() < front.getHealth(), "a blow from behind hurts more");
        front.discard();
        back.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void umbrellaStopsArrowsAndJianParries(GameTestHelper helper) {
        var foe = husk(helper, 5);
        Player p = armed(helper, Arsenal.UMBRELLA.get());
        p.startUsingItem(InteractionHand.MAIN_HAND);
        var arrow = helper.spawn(net.minecraft.world.entity.EntityType.ARROW, new BlockPos(4, 3, 5));
        float before = p.getHealth();
        p.hurt(p.damageSources().arrow(arrow, foe), 6);
        helper.assertTrue(p.getHealth() == before, "the canopy turns the arrow");
        p.stopUsingItem();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Arsenal.JIAN.get()));
        p.startUsingItem(InteractionHand.MAIN_HAND);
        p.hurt(p.damageSources().mobAttack(foe), 6);
        helper.assertTrue(p.getHealth() == before && foe.getHealth() < foe.getMaxHealth(), "parried and answered");
        arrow.discard();
        foe.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fanAndUmbrellaArts(GameTestHelper helper) {
        var foe = husk(helper, 5);
        Player p = armed(helper, Arsenal.IRON_FAN.get());
        Progression.setRealm(p, RealmTier.THREE_FLOWERS);
        Cultivation.learn(p, Skills.Skill.GALE_FAN);
        Cultivation.learn(p, Skills.Skill.TURNING_CANOPY);
        helper.assertTrue(Skills.weaponArt(p), "the fan art fires");
        float afterFan = foe.getHealth();
        helper.assertTrue(afterFan < foe.getMaxHealth(), "and strikes what is ahead");
        foe.invulnerableTime = 0;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Arsenal.UMBRELLA.get()));
        helper.assertTrue(Skills.weaponArt(p), "the umbrella art fires");
        helper.assertTrue(foe.getHealth() < afterFan, "and cuts all around");
        foe.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void thrownWeaponsSpendAmmunition(GameTestHelper helper) {
        Player p = armed(helper, Arsenal.THROWING_KNIFE.get());
        p.getMainHandItem().setCount(2);
        var level = helper.getLevel();
        Arsenal.THROWING_KNIFE.get().use(level, p, InteractionHand.MAIN_HAND);
        helper.assertTrue(p.getMainHandItem().getCount() == 1, "a knife is spent");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Arsenal.SLEEVE_DARTS.get()));
        helper.assertFalse(Arsenal.SLEEVE_DARTS.get().use(level, p, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "no darts, no shot");
        p.getInventory().add(new ItemStack(Arsenal.SLEEVE_DART.get(), 3));
        Arsenal.SLEEVE_DARTS.get().use(level, p, InteractionHand.MAIN_HAND);
        helper.assertTrue(p.getInventory().countItem(Arsenal.SLEEVE_DART.get()) == 2, "a dart is spent");
        var flying = level.getEntitiesOfClass(Arsenal.FlyingBlade.class, p.getBoundingBox().inflate(4));
        helper.assertTrue(flying.size() == 2, "knife and dart are in flight, got " + flying.size());
        flying.forEach(f -> f.discard());
        helper.succeed();
    }

    /** Spawns the way the game does, so the enemy arrives armed. */
    private static <T extends net.minecraft.world.entity.Mob> T foe(GameTestHelper helper,
            net.minecraft.world.entity.EntityType<T> type, BlockPos relative) {
        T mob = type.spawn(helper.getLevel(), helper.absolutePos(relative), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED);
        mob.setNoAi(true);
        // a player in a test far along the grid would otherwise count as too far away, and it would despawn
        mob.setPersistenceRequired();
        return mob;
    }

    @GameTest(template = "empty")
    public static void enemiesArriveArmed(GameTestHelper helper) {
        var cutthroat = foe(helper, Foes.CUTTHROAT.get(), new BlockPos(2, 2, 2));
        var brute = foe(helper, Foes.BRUTE.get(), new BlockPos(6, 2, 2));
        var frost = foe(helper, Foes.FROST_DISCIPLE.get(), new BlockPos(2, 2, 6));
        var iron = foe(helper, Foes.IRON_ELDER.get(), new BlockPos(6, 2, 6));
        helper.assertTrue(cutthroat.getMainHandItem().is(Arsenal.TWIN_DAGGERS.get()), "cutthroats carry daggers");
        helper.assertTrue(brute.getMainHandItem().is(Arsenal.GREAT_SABRE.get()), "brutes carry great sabres");
        helper.assertTrue(frost.getMainHandItem().is(Arsenal.IRON_FAN.get()), "Frost Lotus carry fans");
        helper.assertTrue(iron.getMainHandItem().is(Arsenal.GUANDAO.get()) && iron.isMaster(), "the Iron elder is a master");
        cutthroat.doHurtTarget(brute);
        helper.assertTrue(brute.hasEffect(Arsenal.BLEEDING), "daggers in a cutthroat's hand draw blood");
        java.util.List.of(cutthroat, brute, frost, iron).forEach(e -> e.discard());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void banditPatterns(GameTestHelper helper) {
        var brute = foe(helper, Foes.BRUTE.get(), new BlockPos(3, 2, 3));
        var target = husk(helper, 4);
        brute.setTarget(target);
        brute.slam();
        helper.assertTrue(target.getHealth() < target.getMaxHealth(), "the slam hurts");
        var chief = foe(helper, Foes.CHIEFTAIN.get(), new BlockPos(4, 2, 6));
        helper.assertTrue(chief.callGang(), "the chieftain calls help");
        helper.assertFalse(chief.callGang(), "only once");
        var gang = helper.getLevel().getEntitiesOfClass(Foes.Bandit.class, chief.getBoundingBox().inflate(4),
                e -> e.getType() == Foes.CUTTHROAT.get());
        helper.assertTrue(gang.size() == 3, "three cutthroats answer, got " + gang.size());
        gang.forEach(e -> e.discard());
        brute.discard();
        chief.discard();
        target.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sectPatterns(GameTestHelper helper) {
        var frost = (Foes.Frost) foe(helper, Foes.FROST_DISCIPLE.get(), new BlockPos(4, 2, 2));
        var target = husk(helper, 5);
        frost.frostWave(target);
        helper.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the frost wave slows");
        var iron = (Foes.Iron) foe(helper, Foes.IRON_DISCIPLE.get(), new BlockPos(2, 2, 4));
        var other = (Foes.Iron) foe(helper, Foes.IRON_DISCIPLE.get(), new BlockPos(6, 2, 4));
        iron.startGuard();
        iron.hurt(helper.getLevel().damageSources().generic(), 8);
        other.hurt(helper.getLevel().damageSources().generic(), 8);
        helper.assertTrue(iron.getHealth() > other.getHealth(), "a planted staff soaks the blow");
        java.util.List.of(frost, iron, other, target).forEach(e -> e.discard());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rivalElderWaitsForDisciples(GameTestHelper helper) {
        // high above the other tests, so their sect fighters do not count as a running challenge
        BlockPos gate = helper.absolutePos(new BlockPos(4, 60, 4));
        for (int x = -2; x <= 10; x++) {
            for (int z = -2; z <= 10; z++) helper.setBlock(new BlockPos(x, 60, z), Blocks.STONE);
        }
        Player p = player(helper);
        helper.assertTrue(Foes.FROST_GATE.get().open(helper.getLevel(), gate, p, 3), "the Frost Lotus answers");
        var fighters = helper.getLevel().getEntitiesOfClass(SectContent.SectFighter.class,
                new net.minecraft.world.phys.AABB(gate).inflate(8));
        helper.assertTrue(fighters.size() == 4, "three disciples and an elder, got " + fighters.size());
        var elder = fighters.stream().filter(SectContent.SectFighter::isMaster).findFirst().orElseThrow();
        helper.assertTrue(elder.sect().equals("frost"), "of the right sect");
        helper.assertFalse(elder.hurt(p.damageSources().playerAttack(p), 10), "protected while disciples stand");
        fighters.forEach(f -> f.discard());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wolfBitesHarderInAPack(GameTestHelper helper) {
        // high above the other tests, so no stray packmates are in reach
        var lone = foe(helper, Beasts.GALE_WOLF.get(), new BlockPos(1, 40, 1));
        var first = husk(helper, 2);
        first.teleportTo(lone.getX() + 1, lone.getY(), lone.getZ());
        lone.doHurtTarget(first);
        float alone = first.getMaxHealth() - first.getHealth();
        var mate = foe(helper, Beasts.GALE_WOLF.get(), new BlockPos(3, 40, 1));
        var second = husk(helper, 6);
        second.teleportTo(lone.getX() + 1, lone.getY(), lone.getZ());
        lone.doHurtTarget(second);
        float together = second.getMaxHealth() - second.getHealth();
        helper.assertTrue(together > alone, "the pack bites harder: " + alone + " then " + together);
        java.util.List.of(lone, mate, first, second).forEach(e -> e.discard());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tortoiseTurnsBlowsBack(GameTestHelper helper) {
        var tortoise = foe(helper, Beasts.STONE_TORTOISE.get(), new BlockPos(3, 2, 3));
        var attacker = husk(helper, 5);
        tortoise.withdraw();
        tortoise.hurt(helper.getLevel().damageSources().mobAttack(attacker), 10);
        helper.assertTrue(tortoise.getHealth() > tortoise.getMaxHealth() - 3, "the shell takes most of it");
        helper.assertTrue(attacker.getHealth() < attacker.getMaxHealth(), "and hurts the one who struck");
        tortoise.discard();
        attacker.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void hawkDivesOnItsPrey(GameTestHelper helper) {
        var target = husk(helper, 4);
        target.teleportTo(target.getX(), target.getY() + 25, target.getZ());
        var hawk = Beasts.THUNDER_HAWK.get().spawn(helper.getLevel(), target.blockPosition().above(6),
                net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED);
        helper.onEachTick(() -> {
            if (hawk.isAlive()) hawk.setTarget(target);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() < target.getMaxHealth(), "the hawk has not struck yet");
            hawk.discard();
            target.discard();
        });
    }

    @GameTest(template = "empty")
    public static void demonicCrafts(GameTestHelper helper) {
        var adept = foe(helper, Demons.POISONER.get(), new BlockPos(2, 2, 2));
        var prey = husk(helper, 6);
        adept.throwCloud(prey);
        var clouds = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.AreaEffectCloud.class,
                prey.getBoundingBox().inflate(1));
        helper.assertTrue(!clouds.isEmpty(), "a cloud blooms at the target");
        helper.assertFalse(adept.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 100)),
                "the adept shrugs off poison");
        var blood = foe(helper, Demons.BLOOD.get(), new BlockPos(4, 2, 4));
        blood.setHealth(20);
        blood.doHurtTarget(prey);
        helper.assertTrue(blood.getHealth() > 20, "it feeds on the wound");
        clouds.forEach(e -> e.discard());
        java.util.List.of(adept, blood, prey).forEach(e -> e.discard());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void puppetRisesOnce(GameTestHelper helper) {
        var burned = foe(helper, Demons.PUPPET.get(), new BlockPos(6, 2, 2));
        burned.hurt(helper.getLevel().damageSources().inFire(), 1000);
        helper.assertTrue(!burned.isAlive(), "fire ends it at once");
        var puppet = foe(helper, Demons.PUPPET.get(), new BlockPos(2, 2, 6));
        puppet.hurt(helper.getLevel().damageSources().generic(), 1000);
        helper.assertTrue(puppet.isAlive() && puppet.down(), "it falls but does not die");
        helper.assertFalse(puppet.hurt(helper.getLevel().damageSources().generic(), 1000), "untouchable while down");
        helper.runAfterDelay(60, () -> {
            helper.assertFalse(puppet.down(), "it stands again");
            puppet.hurt(helper.getLevel().damageSources().generic(), 1000);
            helper.assertTrue(!puppet.isAlive(), "only once");
            puppet.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void sealArrayWorksAndSpendsCharge(GameTestHelper helper) {
        // high above the other tests so the array reaches nobody else's monsters
        BlockPos floor = new BlockPos(4, 70, 4);
        helper.setBlock(floor, Blocks.STONE);
        BlockPos plate = floor.above();
        helper.setBlock(plate, Seals.SLAUGHTER.get());
        var target = husk(helper, 4);
        BlockPos at = helper.absolutePos(plate);
        target.teleportTo(at.getX() + 2.5, at.getY(), at.getZ() + 0.5);
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(target.getHealth() < target.getMaxHealth(), "the array cuts monsters");
            int charge = helper.getBlockState(plate).getValue(Seals.SealBlock.CHARGE);
            helper.assertTrue(charge == Seals.FULL_CHARGE - 2, "one charge a second, got " + charge);
            helper.setBlock(plate, Blocks.AIR);
            target.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void sealsBindAndGather(GameTestHelper helper) {
        BlockPos plate = new BlockPos(4, 80, 4);
        var target = husk(helper, 4);
        BlockPos at = helper.absolutePos(plate);
        target.teleportTo(at.getX() + 2.5, at.getY(), at.getZ() + 0.5);
        Seals.pulse(helper.getLevel(), at, Seals.Kind.BINDING);
        helper.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the binding array slows");
        Player p = player(helper);
        float before = Cultivation.of(p).energy = 10;
        Seals.gather(p);
        helper.assertTrue(Cultivation.of(p).energy > before, "the gathering array restores energy");
        target.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void eclipseStrikesAndTearsTheGround(GameTestHelper helper) {
        // a thick floor high above every other test, since this art destroys what is around it
        for (int x = -8; x <= 16; x++) {
            for (int z = -4; z <= 20; z++) {
                for (int y = 116; y <= 119; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
        BlockPos bedrock = new BlockPos(4, 119, 11), chest = new BlockPos(5, 119, 11);
        helper.setBlock(bedrock, Blocks.BEDROCK);
        helper.setBlock(chest, Blocks.CHEST);
        Player p = player(helper);
        BlockPos feet = helper.absolutePos(new BlockPos(4, 120, 2));
        p.setPos(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        p.setYRot(0);
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Arsenal.JIAN.get()));
        helper.assertFalse(VoidEclipse.cast(p), "unlearned");
        Cultivation.awaken(p);
        Cultivation.learn(p, Skills.Skill.VOID_ECLIPSE);
        Cultivation c = Cultivation.of(p);
        c.energy = c.maxEnergy();
        var target = husk(helper, 4);
        target.teleportTo(feet.getX() + 3.5, feet.getY(), feet.getZ() + 9.5);
        helper.assertTrue(VoidEclipse.cast(p), "the art begins");
        helper.assertTrue(c.energy == c.maxEnergy() - 120, "it costs 120 qi");
        helper.assertFalse(VoidEclipse.cast(p), "one domain at a time");
        helper.runAfterDelay(VoidEclipse.END + 10, () -> {
            helper.assertFalse(VoidEclipse.casting(p), "the domain closes by itself");
            helper.assertTrue(!target.isAlive() || target.hasEffect(VoidEclipse.VOID_SCAR), "the blast lands");
            helper.assertTrue(target.getHealth() < target.getMaxHealth(), "and wounds");
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(4, 118, 9));
            helper.assertBlockPresent(Blocks.BEDROCK, bedrock);
            helper.assertBlockPresent(Blocks.CHEST, chest);
            helper.assertBlockPresent(Blocks.STONE, new BlockPos(4, 119, 2)); // the caster's footing
            target.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void hollowEdgeClosesThePath(GameTestHelper helper) {
        Player p = player(helper);
        helper.assertFalse(HollowEdge.absorb(p), "the first use only warns");
        helper.assertTrue(HollowEdge.absorb(p), "the second takes it");
        Cultivation c = Cultivation.of(p);
        atTheDoor(p, RealmTier.PINNACLE);
        helper.assertFalse(Ascension.ascend(p), "the gate is shut to the edge");
        helper.assertFalse(Cultivation.awaken(p), "nor can anything else");

        var saved = Cultivation.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow();
        var loaded = Cultivation.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(loaded.edge && loaded.training == c.training, "the edge is saved with the rest");
        helper.assertFalse(c.regressed().edge, "a new life starts without it");

        int before = c.training;
        helper.assertTrue(HollowEdge.disperse(p), "it can be dispersed");
        helper.assertTrue(c.training == before / 2, "for half the training");
        helper.assertTrue(Cultivation.awaken(p), "and the path opens again");
        helper.assertFalse(HollowEdge.absorb(p), "the awakened cannot take it");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hollowEdgeCutsDeeper(GameTestHelper helper) {
        Player plain = player(helper);
        Player edged = player(helper);
        Cultivation.of(edged).edge = true;
        var first = husk(helper, 2);
        var second = husk(helper, 4);
        first.hurt(helper.getLevel().damageSources().playerAttack(plain), 5);
        second.hurt(helper.getLevel().damageSources().playerAttack(edged), 5);
        helper.assertTrue(second.getHealth() < first.getHealth(), "the edge hits harder");
        var weak = husk(helper, 6);
        weak.setHealth(weak.getMaxHealth() * HollowEdge.SEVER_AT);
        weak.hurt(helper.getLevel().damageSources().playerAttack(edged), 1);
        helper.assertTrue(!weak.isAlive(), "badly wounded prey is severed");
        java.util.List.of(first, second, weak).forEach(e -> e.discard());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void masterWaitsForDisciples(GameTestHelper helper) {
        Player p = player(helper);
        BlockPos gate = helper.absolutePos(new BlockPos(4, 1, 4));
        helper.assertTrue(SectContent.SectGateBlock.challenge(helper.getLevel(), gate, p), "challenge starts");
        helper.assertFalse(SectContent.SectGateBlock.challenge(helper.getLevel(), gate, p), "no second challenge");
        var fighters = helper.getLevel().getEntitiesOfClass(SectContent.SectFighter.class,
                new net.minecraft.world.phys.AABB(gate).inflate(8));
        helper.assertTrue(fighters.size() == 4, "three disciples and a master, got " + fighters.size());
        var master = fighters.stream().filter(SectContent.SectFighter::isMaster).findFirst().orElseThrow();
        helper.assertFalse(master.hurt(p.damageSources().playerAttack(p), 10), "master is protected");
        fighters.stream().filter(f -> !f.isMaster()).forEach(f -> f.discard());
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(master.hurt(p.damageSources().playerAttack(p), 10), "master can now be hit");
            fighters.forEach(f -> f.discard());
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void loadoutStartsOnDefaults(GameTestHelper helper) {
        Loadout plain = new Loadout(false), epic = new Loadout(true);
        helper.assertTrue(plain.key(Skills.Skill.REED_STEP).equals("key.keyboard.r"), "Reed Step starts on R");
        helper.assertTrue(epic.key(Skills.Skill.REED_STEP).equals("key.keyboard.j"), "Epic Fight owns R");
        helper.assertTrue(epic.key(Skills.Skill.QUARRY_PALM).equals("key.keyboard.m"), "Epic Fight owns G");
        helper.assertTrue(plain.key(Skills.Skill.SEVERING_ARC).isEmpty(), "weapon arts start without their own key");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bindingTakesTheKeyAndSurvivesSaving(GameTestHelper helper) {
        Loadout loadout = new Loadout(false);
        loadout.bind(Skills.Skill.QI_EDGE, "key.keyboard.r");
        helper.assertTrue(loadout.on("key.keyboard.r").equals(java.util.List.of(Skills.Skill.QI_EDGE)),
                "one key, one skill");
        helper.assertTrue(loadout.key(Skills.Skill.REED_STEP).isEmpty(), "Reed Step gave up its key");
        loadout.unequip(Skills.Skill.QUARRY_PALM);
        Loadout again = new Loadout(false);
        again.read(loadout.write());
        helper.assertTrue(again.key(Skills.Skill.QI_EDGE).equals("key.keyboard.r"), "the binding is saved");
        helper.assertTrue(again.key(Skills.Skill.QUARRY_PALM).isEmpty(), "unequipping is saved");
        helper.assertTrue(again.on("key.keyboard.g").isEmpty(), "nothing is left on G");
        Loadout moved = new Loadout(false);
        moved.bind(Skills.Skill.SEVERING_ARC, "key.keyboard.v");
        helper.assertTrue(moved.on("key.keyboard.v").equals(java.util.List.of(Skills.Skill.SEVERING_ARC)),
                "a default never shares a key the player gave away");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anAssignedSkillFiresFromItsOwnKey(GameTestHelper helper) {
        Player p = player(helper);
        Progression.setRealm(p, RealmTier.THREE_FLOWERS);
        Cultivation.learn(p, Skills.Skill.REED_STEP);
        Cultivation.learn(p, Skills.Skill.HUNTING_STAR);
        helper.assertTrue(Skills.activate(p, Skills.Skill.REED_STEP), "a skill fires from its key");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        helper.assertFalse(Skills.activate(p, Skills.Skill.HUNTING_STAR), "a bow art needs a bow");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        helper.assertTrue(Skills.activate(p, Skills.Skill.HUNTING_STAR), "the bow art fires with a bow");
        helper.assertFalse(Skills.activate(p, Skills.Skill.THIRD_RIPPLE), "the passive has no button");
        helper.succeed();
    }

    private static Player stepper(GameTestHelper helper) {
        Player p = player(helper);
        p.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        Progression.setRealm(p, RealmTier.PINNACLE);
        return p;
    }

    @GameTest(template = "empty")
    public static void voidStepEasesOutAlongTheMovementKeys(GameTestHelper helper) {
        double travelled = 0;
        for (int i = 0; i < VoidStep.DASH; i++) {
            travelled += VoidStep.speed(i);
            helper.assertTrue(i == 0 || VoidStep.speed(i) < VoidStep.speed(i - 1), "the step only slows");
        }
        helper.assertTrue(travelled > 5 && travelled < 8, "about six blocks, got " + travelled);
        helper.assertTrue(VoidStep.direction(0, 0, 0, 0).z > 0.99, "no keys means forward");
        helper.assertTrue(VoidStep.direction(0, 0, -1, 0).z < -0.99, "backward");
        helper.assertTrue(VoidStep.direction(0, 0, 0, 1).x > 0.99, "left of south is east");
        helper.assertTrue(VoidStep.direction(0, -60, 1, 0).y > 0.5, "looking up lifts the step");
        helper.assertTrue(VoidStep.direction(0, -60, 1, 0).y < 0.6, "but only so far");
        helper.assertTrue(VoidStep.direction(0, -60, -1, 0).y == 0, "a backward step stays level");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void voidStepSpendsChargesThatReturn(GameTestHelper helper) {
        VoidStep.Charges charges = new VoidStep.Charges();
        for (int i = 0; i < VoidStep.MAX_CHARGES; i++) helper.assertTrue(charges.take(100), "a full store");
        helper.assertFalse(charges.take(100), "then empty");
        helper.assertTrue(charges.held(100 + VoidStep.RECHARGE) == 1, "one returns");
        helper.assertTrue(charges.held(100 + VoidStep.RECHARGE * 9) == VoidStep.MAX_CHARGES, "never more than full");

        Player p = stepper(helper);
        var way = new net.minecraft.world.phys.Vec3(0, 0, 1);
        double before = Cultivation.of(p).energy;
        helper.assertTrue(VoidStep.dash(p, way), "the first step");
        helper.assertTrue(Cultivation.of(p).energy == before - Skills.Skill.VOID_STEP.cost, "it costs qi");
        helper.assertFalse(VoidStep.dash(p, way), "a double press is one step");
        helper.assertTrue(VoidStep.charges(p) == VoidStep.MAX_CHARGES - 1, "one charge gone");
        Player stranger = player(helper);
        helper.assertFalse(VoidStep.dash(stranger, way), "it has to be learned");
        Player novice = stepper(helper);
        Progression.setRealm(novice, RealmTier.THREE_FLOWERS);
        helper.assertTrue(VoidStep.dash(novice, way), "one step at Three Flowers");
        helper.assertTrue(VoidStep.charges(novice) == 0, "and only one");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void voidStepGuardsTheBodyBriefly(GameTestHelper helper) {
        Player p = stepper(helper);
        VoidStep.dash(p, new net.minecraft.world.phys.Vec3(0, 0, 1));
        float full = p.getHealth();
        p.hurt(helper.getLevel().damageSources().generic(), 4);
        helper.assertTrue(p.getHealth() == full, "untouchable mid-step");
        helper.assertFalse(p.causeFallDamage(12, 1, helper.getLevel().damageSources().fall()), "the landing is soft");
        helper.assertTrue(p.getHealth() == full, "no fall damage");
        helper.assertTrue(VoidStep.inComboWindow(p), "the eclipse can follow");
        helper.runAfterDelay(VoidStep.IFRAMES + 2, () -> {
            p.hurt(helper.getLevel().damageSources().generic(), 4);
            helper.assertTrue(p.getHealth() < full, "the guard is short");
        });
        helper.runAfterDelay(VoidStep.DASH + VoidStep.COMBO + 2, () -> {
            helper.assertFalse(VoidStep.inComboWindow(p), "the window closes");
            helper.succeed();
        });
    }

    private static ThunderLord lord(GameTestHelper helper) {
        return (ThunderLord) helper.spawnWithNoFreeWill(Foes.THUNDER_ELDER.get(), new BlockPos(4, 1, 4));
    }

    @GameTest(template = "empty")
    public static void theThunderLordHasTwoLives(GameTestHelper helper) {
        var level = helper.getLevel();
        ThunderLord lord = lord(helper);
        helper.assertTrue(lord.isMaster() && Threat.of(lord).rank() == Threat.Rank.BOSS, "he is a boss");
        helper.assertTrue(Moves.set("thunder_elder") == null, "and fights by his own rules");
        lord.finalizeSpawn(level, level.getCurrentDifficultyAt(lord.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
        helper.assertTrue(lord.getMainHandItem().is(Arsenal.THUNDER_GREATSWORD.get()), "he carries a greatsword");
        lord.hurt(level.damageSources().magic(), 100000);
        helper.assertTrue(lord.isAlive() && lord.phase() == 2 && lord.transforming(), "the first life opens the second");
        helper.assertFalse(lord.hurt(level.damageSources().magic(), 10), "untouchable while he rises");
        for (int i = 0; i < ThunderLord.TRANSITION; i++) lord.customServerAiStep();
        helper.assertTrue(!lord.transforming() && lord.getHealth() == lord.getMaxHealth(), "the second bar is full");
        lord.invulnerableTime = 0;
        lord.hurt(level.damageSources().magic(), 100000);
        helper.assertTrue(lord.isDeadOrDying(), "and it can be ended");
        helper.assertFalse(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                lord.getBoundingBox().inflate(3), e -> e.getItem().is(Progression.GOLDEN_SEAL.get())).isEmpty(),
                "leaving his golden seal");
        for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                lord.getBoundingBox().inflate(3))) item.discard();
        lord.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theThunderLordPunishesGreedAndCanBeRead(GameTestHelper helper) {
        ThunderLord lord = lord(helper);
        Player p = player(helper);
        p.setPos(lord.getX(), lord.getY(), lord.getZ() + 3);
        var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(4, 1, 6));
        lord.begin(ThunderLord.Attack.GUARD, p);
        float health = lord.getHealth(), before = husk.getHealth();
        helper.assertFalse(lord.hurt(helper.getLevel().damageSources().mobAttack(husk), 10), "a blow on his guard is lost");
        helper.assertTrue(lord.getHealth() == health && husk.getHealth() < before, "and answered with thunder");

        lord.begin(ThunderLord.Attack.PALM, p);
        Moves.parried(lord);
        Moves.parried(lord);
        helper.assertTrue(lord.attack() == ThunderLord.Attack.PALM, "two parries do not move him");
        Moves.parried(lord);
        helper.assertTrue(lord.attack() == ThunderLord.Attack.NONE, "the third breaks his stance");

        p.setPos(lord.getX() + 6, lord.getY(), lord.getZ());
        lord.begin(ThunderLord.Attack.TETHERS, p);
        helper.assertTrue(lord.tetherTouches(lord.position().add(6, 0, 0), 0), "a tether lies along his facing");
        helper.assertFalse(lord.tetherTouches(lord.position().add(4, 0, 4), 0), "with room between them");
        helper.assertTrue(lord.tetherTouches(lord.position().add(4, 0, 4), 25)
                || lord.tetherTouches(lord.position().add(4, 0, -4), 25), "and they turn");
        husk.discard();
        lord.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theThunderLordOpensFromTheSky(GameTestHelper helper) {
        ThunderLord lord = lord(helper);
        Player p = player(helper);
        p.setPos(lord.getX(), lord.getY(), lord.getZ() + 5);
        lord.setTarget(p);
        lord.customServerAiStep();
        helper.assertTrue(lord.attack() == ThunderLord.Attack.HEAVEN, "the fight starts in the air");
        helper.assertFalse(lord.hurt(helper.getLevel().damageSources().magic(), 10), "where nothing touches him");
        helper.assertTrue(lord.getMainHandItem().isEmpty() && lord.isNoGravity(), "arms open, floating");
        for (int i = 0; i < ThunderLord.HEAVEN; i++) lord.customServerAiStep();
        helper.assertTrue(lord.attack() == ThunderLord.Attack.NONE && !lord.isNoGravity(), "then he comes down");
        helper.assertTrue(lord.getMainHandItem().is(Arsenal.THUNDER_GREATSWORD.get()), "sword in hand");
        lord.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theSacredLightningBodyIsAtHomeInThunder(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        int plain = Skills.cost(c, Skills.Skill.THUNDER_PALM);
        Cultivation.learn(p, Skills.Skill.THUNDER_BODY);
        helper.assertTrue(Skills.cost(c, Skills.Skill.THUNDER_PALM) < plain, "lightning arts come cheaper");
        helper.assertTrue(Skills.cost(c, Skills.Skill.REED_STEP) == Skills.Skill.REED_STEP.cost, "others do not");
        helper.assertFalse(Skills.activate(p, Skills.Skill.THUNDER_BODY), "there is nothing to press");
        float health = p.getHealth();
        p.hurt(helper.getLevel().damageSources().lightningBolt(), 5);
        helper.assertTrue(p.getHealth() == health, "lightning does not touch it");
        for (Skills.Skill skill : new Skills.Skill[]{Skills.Skill.THUNDER_PALM, Skills.Skill.SEVEN_THUNDERS,
                Skills.Skill.THUNDER_PALACE, Skills.Skill.THUNDER_BODY}) {
            helper.assertTrue(SectContent.manual(skill) != net.minecraft.world.item.Items.AIR, skill.id + " has its manual");
        }
        helper.succeed();
    }

    /** The Palace sparks whoever strikes; a counter that strikes back must not set it off for ever. */
    @GameTest(template = "empty")
    public static void thePalaceAndACounterDoNotAnswerEachOtherForEver(GameTestHelper helper) {
        var p = serverPlayer(helper, false);
        var other = serverPlayer(helper, false);
        for (var each : new net.minecraft.server.level.ServerPlayer[]{p, other}) {
            Cultivation.learn(each, Skills.Skill.THUNDER_PALACE);
            Progression.setRealm(each, RealmTier.QI_CONDENSATION);
            Cultivation.of(each).energy = 1000;
            each.setGameMode(GameType.SURVIVAL);
        }
        // a player just arrived cannot be hurt yet; ticking them by hand keeps them from lingering,
        // since any player in the world makes far-off mobs of other tests despawn
        for (int i = 0; i < 61; i++) {
            p.tick();
            other.tick();
        }
        var players = helper.getLevel().getServer().getPlayerList();
        var lord = helper.spawnWithNoFreeWill(Foes.THUNDER_ELDER.get(), new BlockPos(4, 1, 4));
        var server = helper.getLevel().getServer();
        boolean pvp = server.isPvpAllowed();
        server.setPvpAllowed(true);
        try {
            for (var each : new net.minecraft.server.level.ServerPlayer[]{p, other}) {
                each.moveTo(lord.getX(), lord.getY(), lord.getZ() + 2);
                helper.assertTrue(Skills.use(each, Skills.Skill.THUNDER_PALACE), "the palace opens");
            }
            var guarding = (ThunderLord) (net.minecraft.world.entity.Mob) lord;
            guarding.begin(ThunderLord.Attack.GUARD, p);
            float before = p.getHealth();
            guarding.hurt(p.damageSources().playerAttack(p), 5);
            helper.assertTrue(p.getHealth() < before, "the counter lands");
            helper.assertTrue(guarding.attack() == ThunderLord.Attack.NONE, "and the guard is spent");

            float mine = p.getHealth(), theirs = other.getHealth();
            p.invulnerableTime = other.invulnerableTime = 0;
            p.hurt(other.damageSources().playerAttack(other), 4);
            helper.assertTrue(p.getHealth() < mine && other.getHealth() < theirs, "one spark, not a storm of them");
        } finally {
            lord.discard();
            players.remove(p);
            players.remove(other);
            server.setPvpAllowed(pvp);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aHigherRealmIsAHarderBody(GameTestHelper helper) {
        Player p = player(helper);
        Progression.setRealm(p, RealmTier.PINNACLE);
        helper.assertTrue(p.getMaxHealth() == 20 + RealmTier.PINNACLE.health, "more life");
        p.setHealth(p.getMaxHealth());
        float health = p.getHealth();
        p.hurt(helper.getLevel().damageSources().magic(), 10);
        helper.assertTrue(Math.abs(health - p.getHealth() - 10) < 0.01, "no one's blow is not turned");
        var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(4, 1, 4));
        float full = RealmTier.PINNACLE.guard;
        helper.assertTrue(Progression.guard(Cultivation.of(p), husk) == full, "the whole guard against its equals");
        var above = helper.spawnWithNoFreeWill(Foes.GHOST_ELDER.get(), new BlockPos(2, 1, 2));
        Cultivation low = Cultivation.of(player(helper));
        low.realm = RealmTier.THREE_FLOWERS.ordinal();
        helper.assertTrue(Progression.guard(low, above) == RealmTier.THREE_FLOWERS.guard / 4, "a quarter, two realms up");
        husk.discard();
        above.discard();
        Progression.setRealm(p, RealmTier.MORTAL);
        helper.assertTrue(p.getMaxHealth() == 20 && p.getHealth() <= 20, "a mortal again");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oneTalentToARowAndOnlyInAnOpenRow(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        helper.assertFalse(Talents.choose(p, Talents.Talent.IRON_SKIN), "a mortal has none");
        Progression.setRealm(p, RealmTier.THREE_FLOWERS);
        helper.assertFalse(Talents.choose(p, Talents.Talent.RIPOSTE), "the next row is shut");
        helper.assertTrue(Talents.choose(p, Talents.Talent.IRON_SKIN), "the first row is open");
        helper.assertFalse(Talents.choose(p, Talents.Talent.SWIFT_STEP), "once only");
        helper.assertTrue(p.getMaxHealth() == 20 + RealmTier.THREE_FLOWERS.health + 4, "iron skin adds hearts");
        var saved = Cultivation.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, c).getOrThrow();
        var loaded = Cultivation.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(Talents.has(loaded, Talents.Talent.IRON_SKIN), "it is saved");
        helper.assertTrue(c.regressed().talents == 0, "and lost with the life");
        Progression.setRealm(p, RealmTier.PINNACLE);
        helper.assertTrue(Talents.choose(p, Talents.Talent.SECOND_WIND), "the third row");
        p.hurt(helper.getLevel().damageSources().magic(), 1000);
        helper.assertTrue(p.isAlive() && p.getHealth() > 0, "a second wind");
        p.invulnerableTime = 0;
        p.hurt(helper.getLevel().damageSources().magic(), 1000);
        helper.assertTrue(!p.isAlive() || p.getHealth() <= 0, "but not twice");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void progressIsWrittenInTheAdvancements(GameTestHelper helper) {
        var p = serverPlayer(helper);
        var players = helper.getLevel().getServer().getPlayerList();
        try {
            Progression.setRealm(p, RealmTier.PINNACLE);
            Achievements.update(p);
            for (String page : new String[]{"root", "bottleneck", "three_flowers", "five_energies", "pinnacle"}) {
                helper.assertTrue(Achievements.has(p, page), "earned " + page);
            }
            helper.assertFalse(Achievements.has(p, "qi_condensation") || Achievements.has(p, "talent"), "not yet earned");
        } finally {
            players.remove(p);
        }
        helper.succeed();
    }

    private static AzureTiger tiger(GameTestHelper helper) {
        var level = helper.getLevel();
        AzureTiger tiger = (AzureTiger) helper.spawnWithNoFreeWill(Foes.LOOM_ELDER.get(), new BlockPos(4, 1, 4));
        tiger.finalizeSpawn(level, level.getCurrentDifficultyAt(tiger.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
        return tiger;
    }

    @GameTest(template = "empty")
    public static void theAzureTigerHasTwoLivesAndAnIronBody(GameTestHelper helper) {
        var level = helper.getLevel();
        AzureTiger tiger = tiger(helper);
        helper.assertTrue(tiger.isMaster() && Threat.of(tiger).rank() == Threat.Rank.BOSS, "he is a boss");
        helper.assertTrue(Moves.set("loom_elder") == null, "and fights by his own rules");
        helper.assertTrue(tiger.getMainHandItem().isEmpty(), "bare fisted");
        float health = tiger.getHealth();
        tiger.hurt(level.damageSources().magic(), 20);
        helper.assertTrue(Math.abs(health - tiger.getHealth() - 11) < 0.1, "the first body turns 45% aside");
        tiger.invulnerableTime = 0;
        tiger.hurt(level.damageSources().magic(), 100000);
        helper.assertTrue(tiger.isAlive() && tiger.phase() == 2 && tiger.transforming(), "day gives way to night");
        helper.assertFalse(tiger.hurt(level.damageSources().magic(), 10), "untouchable while he changes");
        for (int i = 0; i < AzureTiger.TRANSITION; i++) tiger.customServerAiStep();
        helper.assertTrue(!tiger.transforming() && tiger.getHealth() == tiger.getMaxHealth(), "the second bar is full");
        helper.assertTrue(Math.abs(tiger.resistance() - 0.55f) < 0.001f, "the starlit body turns 55% aside");
        tiger.invulnerableTime = 0;
        tiger.hurt(level.damageSources().magic(), 100000);
        helper.assertTrue(tiger.isDeadOrDying(), "and it can be ended");
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, tiger.getBoundingBox().inflate(3));
        helper.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Progression.THREE_FLOWERS_SEAL.get())), "leaving his seal");
        for (var item : drops) item.discard();
        tiger.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theAzureTigerIsBrokenByPostureNotByDrumming(GameTestHelper helper) {
        var level = helper.getLevel();
        AzureTiger tiger = tiger(helper);
        Player p = player(helper);
        p.setPos(tiger.getX(), tiger.getY(), tiger.getZ() + 3);
        Moves.parried(tiger);
        Moves.parried(tiger);
        helper.assertTrue(!tiger.broken() && tiger.posture() > 60, "two parries only shake him");
        Moves.parried(tiger);
        helper.assertTrue(tiger.broken(), "the third takes a knee from him");
        float health = tiger.getHealth();
        tiger.hurt(level.damageSources().magic(), 10);
        helper.assertTrue(Math.abs(health - tiger.getHealth() - 20) < 0.1, "a broken body takes double");

        AzureTiger other = tiger(helper);
        var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(4, 1, 6));
        other.setTarget(husk);
        float full = husk.getHealth();
        for (int i = 0; i < 3; i++) other.drummed();
        helper.assertTrue(husk.getHealth() == full, "three blows are borne");
        other.drummed();
        helper.assertTrue(husk.getHealth() < full, "drumming on him is answered");
        husk.discard();
        tiger.discard();
        other.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theAzureTigerShovesAndPiercesArmour(GameTestHelper helper) {
        AzureTiger tiger = tiger(helper);
        var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(4, 1, 6));
        husk.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
        tiger.setTarget(husk);
        tiger.begin(AzureTiger.Attack.PIERCE, husk);
        float health = husk.getHealth();
        for (int i = 0; i < 24; i++) tiger.customServerAiStep();
        helper.assertTrue(Math.abs(health - husk.getHealth() - AzureTiger.PIERCE_DAMAGE) < 0.01,
                "armour takes nothing off the finger, took " + (health - husk.getHealth()));
        husk.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        husk.setHealth(husk.getMaxHealth());
        husk.setPos(tiger.getX(), tiger.getY(), tiger.getZ() + 2);
        tiger.begin(AzureTiger.Attack.PUSH, husk);
        for (int i = 0; i < 16; i++) tiger.customServerAiStep();
        helper.assertTrue(husk.getDeltaMovement().z > 1, "and his roar throws the challenger off");
        husk.discard();
        tiger.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theAzureTigersGiftsAreEarnedAndUsed(GameTestHelper helper) {
        Player p = player(helper);
        Cultivation c = Cultivation.of(p);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Arsenal.AZURE_GAUNTLETS.get()));
        helper.assertFalse(Skills.weaponArt(p), "a mortal cannot wake the gauntlets");
        helper.assertTrue(Skills.Skill.AZURE_BODY.passive() && Skills.Skill.AZURE_BODY.exclusive(), "no teacher hands it out");
        helper.assertTrue(SectContent.manual(Skills.Skill.AZURE_BODY) != net.minecraft.world.item.Items.AIR, "it has its manual");
        helper.assertFalse(Progression.THREE_FLOWERS_SEAL.get().apply(p), "the seal waits for a bottleneck");
        c.training = c.realm().comprehension;
        c.insight = c.realm().insight;
        helper.assertTrue(Progression.THREE_FLOWERS_SEAL.get().apply(p), "then carries a mortal up");
        helper.assertTrue(c.realm() == RealmTier.THREE_FLOWERS, "to Three Flowers");
        helper.assertFalse(Skills.weaponArt(p), "still below Five Energies");
        c.realm = RealmTier.FIVE_ENERGIES.ordinal();
        c.energy = 100;
        helper.assertTrue(Skills.weaponArt(p), "the combo fires");
        helper.assertTrue(c.energy == 70, "for thirty qi");
        helper.assertFalse(Skills.weaponArt(p), "and not again at once");
        helper.succeed();
    }

    private static GhostDevil devil(GameTestHelper helper) {
        var level = helper.getLevel();
        GhostDevil devil = (GhostDevil) helper.spawnWithNoFreeWill(Foes.GHOST_ELDER.get(), new BlockPos(4, 1, 4));
        devil.finalizeSpawn(level, level.getCurrentDifficultyAt(devil.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
        return devil;
    }

    private static void fell(GhostDevil devil) {
        devil.invulnerableTime = 0;
        devil.hurt(devil.damageSources().magic(), 100000);
    }

    @GameTest(template = "empty")
    public static void theGhostDevilHasThreeLivesAndHidesOne(GameTestHelper helper) {
        GhostDevil devil = devil(helper);
        helper.assertTrue(devil.isMaster() && Threat.of(devil).rank() == Threat.Rank.BOSS, "she is a boss");
        helper.assertTrue(Moves.set("ghost_elder") == null, "and fights by her own rules");
        helper.assertTrue(devil.phase() == 1 && devil.getMainHandItem().is(Arsenal.SPIRIT_PIPA.get()), "she begins with the pipa");
        fell(devil);
        helper.assertTrue(devil.isAlive() && devil.phase() == 2 && devil.transforming(), "the melody breaks");
        for (int i = 0; i < GhostDevil.TRANSITION; i++) devil.customServerAiStep();
        helper.assertTrue(!devil.transforming() && devil.getHealth() == devil.getMaxHealth(), "the second bar is full");
        helper.assertTrue(Arsenal.SpiritPipa.sword(devil.getMainHandItem()), "and the pipa is a sword");
        fell(devil);
        helper.assertTrue(devil.isAlive() && devil.faded() && devil.isInvisible(), "she only seems to die");
        helper.assertFalse(devil.hurt(devil.damageSources().magic(), 10), "nothing is there to strike");
        for (int i = 0; i < GhostDevil.FADE; i++) devil.customServerAiStep();
        helper.assertTrue(devil.phase() == 3 && !devil.isInvisible() && devil.getHealth() == devil.getMaxHealth(), "a third life");
        helper.assertTrue(devil.getMainHandItem().is(Arsenal.BONE_GREATSWORD.get()), "with the bone blade");
        fell(devil);
        helper.assertTrue(devil.isDeadOrDying(), "and that one can be ended");
        var level = helper.getLevel();
        for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, devil.getBoundingBox().inflate(4))) {
            item.discard();
        }
        devil.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theGhostDevilTakesAWeaponAndOwesItBack(GameTestHelper helper) {
        GhostDevil devil = devil(helper);
        Player p = player(helper);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setDamageValue(17);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword.copy());
        p.setHealth(3);
        devil.backstab(p);
        helper.assertTrue(p.isAlive() && p.getHealth() >= 1 && p.getHealth() < 3, "the blade never takes the last of a life");
        helper.assertTrue(p.getMainHandItem().isEmpty() && devil.stolen().is(Items.DIAMOND_SWORD), "she holds it");
        Cultivation c = Cultivation.of(p);
        var ops = RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, helper.getLevel().registryAccess());
        var saved = Cultivation.CODEC.encodeStart(ops, c).getOrThrow();
        helper.assertFalse(Cultivation.CODEC.parse(ops, saved).getOrThrow().seized.isEmpty(), "the debt is saved");
        helper.assertFalse(c.regressed().seized.isEmpty(), "and kept through death");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        devil.take(p);
        helper.assertTrue(p.getMainHandItem().is(Items.STICK), "she takes only one");
        GhostDevil.giveBack(p);
        GhostDevil.giveBack(p);
        helper.assertTrue(p.getInventory().countItem(Items.DIAMOND_SWORD) == 1, "it comes back once");
        helper.assertTrue(ItemStack.matches(p.getInventory().getItem(p.getInventory().findSlotMatchingItem(sword)), sword),
                "exactly as it was");
        devil.discard();

        var real = serverPlayer(helper);
        var players = helper.getLevel().getServer().getPlayerList();
        GhostDevil other = devil(helper);
        real.moveTo(other.getX(), other.getY(), other.getZ() + 2);
        real.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
        other.take(real);
        boolean taken = real.getMainHandItem().isEmpty();
        other.discard();
        boolean returned = real.getMainHandItem().is(Items.TRIDENT) && Cultivation.of(real).seized.isEmpty();
        players.remove(real);
        helper.assertTrue(taken && returned, "she cannot carry it out of the world");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theGhostDevilCallsHerDeadOnlyOnce(GameTestHelper helper) {
        GhostDevil devil = devil(helper);
        var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(4, 1, 6));
        helper.assertTrue(devil.choose(husk) == GhostDevil.Attack.SUMMON, "she opens by calling them");
        devil.begin(GhostDevil.Attack.SUMMON, husk);
        for (int i = 0; i < 40; i++) {
            helper.assertTrue(devil.choose(husk) != GhostDevil.Attack.SUMMON, "and never again, horde or no horde");
        }
        var saved = new net.minecraft.nbt.CompoundTag();
        devil.addAdditionalSaveData(saved);
        saved.putInt("ghost_phase", 3);
        GhostDevil reloaded = devil(helper);
        reloaded.readAdditionalSaveData(saved);
        helper.assertTrue(reloaded.choose(husk) != GhostDevil.Attack.HORDE, "not in her last life or after a reload");
        husk.discard();
        devil.discard();
        reloaded.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theGhostValleyCallsAnyHostileButHerself(GameTestHelper helper) {
        var level = helper.getLevel();
        var pools = GhostHorde.pools(level);
        helper.assertTrue(pools.regular().contains(net.minecraft.world.entity.EntityType.ZOMBIE), "the common dead");
        helper.assertTrue(pools.elite().contains(net.minecraft.world.entity.EntityType.WARDEN), "the great ones");
        helper.assertFalse(pools.regular().contains(net.minecraft.world.entity.EntityType.COW), "nothing gentle");
        helper.assertFalse(pools.elite().contains(Foes.GHOST_ELDER.get()) || pools.regular().contains(Foes.GHOST_ELDER.get()),
                "never herself");
        helper.assertFalse(pools.elite().contains(net.minecraft.world.entity.EntityType.ENDER_DRAGON), "the blacklist holds");

        GhostDevil devil = devil(helper);
        var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(4, 1, 6));
        for (int i = 0; i < 3; i++) devil.call(level, husk, i == 0, helper.absolutePos(new BlockPos(4, 1, 4)));
        var called = new java.util.ArrayList<>(devil.horde());
        boolean came = !called.isEmpty() && called.stream().allMatch(m -> m.getTags().contains(GhostHorde.TAG));
        boolean loyal = true;
        for (var mob : called) {
            mob.setTarget(devil);
            loyal &= mob.getTarget() != devil && !mob.hurt(mob.damageSources().mobAttack(devil), 5);
        }
        devil.dismissHorde();
        husk.discard();
        devil.discard();
        helper.assertTrue(came, "the called answer and are marked");
        helper.assertTrue(loyal, "and cannot turn on her");
        helper.assertTrue(called.stream().allMatch(net.minecraft.world.entity.Entity::isRemoved), "and go when she does");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theGhostDevilsPipaChangesShapeAndHerFireEatsAtGear(GameTestHelper helper) {
        Player p = player(helper);
        ItemStack pipa = new ItemStack(Arsenal.SPIRIT_PIPA.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pipa);
        p.setShiftKeyDown(true);
        pipa.use(helper.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(Arsenal.SpiritPipa.sword(pipa), "sneaking turns it to a sword");
        pipa.use(helper.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertFalse(Arsenal.SpiritPipa.sword(pipa), "and back");

        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pick);
        GhostDevil.wear(p);
        pick.setDamageValue(10);
        GhostDevil.wear(p);
        helper.assertTrue(pick.getDamageValue() == 15, "half as much again, was " + pick.getDamageValue());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyAGrownInnocentLeavesASoul(GameTestHelper helper) {
        Player p = player(helper);
        var grown = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.VILLAGER, new BlockPos(2, 2, 2));
        var child = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.VILLAGER, new BlockPos(4, 2, 4));
        child.setBaby(true);
        var husk = husk(helper, 6);
        for (var victim : java.util.List.of(grown, child, husk)) {
            victim.hurt(victim.damageSources().playerAttack(p), 1000);
        }
        var souls = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(4, 2, 4))).inflate(5),
                e -> e.getItem().is(SoulBanner.SOUL.get()));
        helper.assertTrue(souls.size() == 1, "one soul, from the grown villager, found " + souls.size());
        helper.assertTrue(souls.get(0).distanceTo(grown) < 2, "where the villager fell");
        souls.forEach(net.minecraft.world.entity.Entity::discard);
        helper.succeed();
    }

    /** The Eclipse is won from Suruhtra, never made. */
    @GameTest(template = "empty")
    public static void theEclipseCannotBeCrafted(GameTestHelper helper) {
        var manual = SectContent.manual(Skills.Skill.VOID_ECLIPSE);
        helper.assertTrue(manual != Items.AIR, "the manual exists");
        for (var holder : helper.getLevel().getRecipeManager().getAllRecipesFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
            helper.assertFalse(holder.value().getResultItem(helper.getLevel().registryAccess()).is(manual),
                    holder.id() + " makes it");
        }
        helper.succeed();
    }

    /** So that another mod's ingot or stick works as well as the vanilla one. */
    @GameTest(template = "empty")
    public static void recipesUseSharedTags(GameTestHelper helper) {
        java.util.Set<net.minecraft.world.item.Item> shared = java.util.Set.of(Items.IRON_INGOT, Items.GOLD_INGOT,
                Items.COPPER_INGOT, Items.IRON_NUGGET, Items.STICK, Items.LEATHER, Items.STRING, Items.FEATHER,
                Items.BONE, Items.AMETHYST_SHARD, Items.LAPIS_LAZULI, Items.DIAMOND, Items.GOLD_BLOCK,
                Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.ENDER_PEARL, Items.NETHER_STAR, Items.WHEAT);
        var recipes = helper.getLevel().getRecipeManager()
                .getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING);
        for (var holder : recipes) {
            if (!holder.id().getNamespace().equals(ImmortalPath.MODID)) continue;
            for (var ingredient : holder.value().getIngredients()) {
                for (var value : ingredient.getValues()) {
                    if (value instanceof net.minecraft.world.item.crafting.Ingredient.ItemValue exact) {
                        helper.assertFalse(shared.contains(exact.item().getItem()),
                                holder.id() + " asks for exactly " + exact.item());
                    } else if (value instanceof net.minecraft.world.item.crafting.Ingredient.TagValue tag) {
                        helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getTag(tag.tag())
                                .map(set -> set.size() > 0).orElse(false), holder.id() + " uses an empty tag " + tag.tag());
                    }
                }
            }
        }
        var input = net.minecraft.world.item.crafting.CraftingInput.of(2, 2, java.util.List.of(
                new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.STICK), new ItemStack(Items.LAPIS_LAZULI)));
        helper.assertTrue(helper.getLevel().getRecipeManager()
                .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, helper.getLevel())
                .map(r -> r.value().getResultItem(helper.getLevel().registryAccess()).is(Arsenal.JIAN.get()))
                .orElse(false), "the jian is still forged from vanilla materials");
        helper.succeed();
    }

    /** Text added to the English file alone would show in English to Chinese players: rerun gen_assets.py. */
    @GameTest(template = "empty")
    public static void everyEnglishLineHasChinese(GameTestHelper helper) {
        var english = lang("en_us");
        var chinese = lang("zh_cn");
        helper.assertTrue(english.keySet().equals(chinese.keySet()), "zh_cn.json and en_us.json have different keys");
        helper.succeed();
    }

    private static com.google.gson.JsonObject lang(String code) {
        var path = "/assets/" + ImmortalPath.MODID + "/lang/" + code + ".json";
        try (var in = Tests.class.getResourceAsStream(path)) {
            return com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}

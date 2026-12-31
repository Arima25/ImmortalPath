package com.immortalpath;

import com.immortalpath.CelestialSpells.Cast;
import com.immortalpath.CelestialSpells.Kind;
import com.immortalpath.CelestialSpells.Spell;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Sealed Celestial. He strikes everyone for hundreds of blocks round, so each of these runs in a batch of its own,
 * where there is nobody else to strike. The test server has no Bright Cold Realm: {@code anywhere} stands in for it.
 */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class NirvanaTests {
    private static ServerPlayer player(GameTestHelper helper, RealmTier realm) {
        ServerPlayer player = Tests.serverPlayer(helper, false);
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Progression.setRealm(player, realm);
        for (int i = 0; i < 61; i++) player.tick();
        player.getAbilities().invulnerable = false;
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static NirvanaBossEntity boss(GameTestHelper helper, Vec3 from) {
        NirvanaBossEntity boss = NirvanaBossEntity.TYPE.get().create(helper.getLevel());
        boss.anywhere = true;
        MirrorSanctuaryReset.forget(helper.getLevel());
        boss.moveTo(from.x, from.y, from.z);
        boss.enthrone(from);
        return boss;
    }

    private static void leave(ServerPlayer player) {
        player.getServer().getPlayerList().remove(player);
    }

    /** Puts all of it back at once. */
    private static void mend(GameTestHelper helper, ServerLevel level) {
        var land = MirrorSanctuaryReset.of(level);
        land.mend();
        for (int i = 0; i < 400 && !land.restore(level); i++);
        helper.assertTrue(land.broken() == 0 && !land.mending(), "nothing is left to put back");
    }

    @GameTest(template = "empty", batch = "qing_ladder")
    public static void theLadderIsNineteenRealmsInTheirOrder(GameTestHelper helper) {
        helper.assertTrue(RealmTier.values().length == 19, "nineteen realms");
        RealmTier[] above = {RealmTier.QI_CONDENSATION, RealmTier.FOUNDATION_ESTABLISHMENT, RealmTier.CORE_FORMATION, RealmTier.NASCENT_SOUL,
                RealmTier.SOUL_FORMATION, RealmTier.SOUL_TRANSFORMATION, RealmTier.ASCENDANT, RealmTier.NIRVANA_SCRYER, RealmTier.NIRVANA_CLEANSER,
                RealmTier.NIRVANA_SHATTERER, RealmTier.SPIRIT_VOID, RealmTier.VOID_TRIBULANT, RealmTier.HALF_HEAVEN_TRIBULANT,
                RealmTier.HEAVEN_TRIBULANT, RealmTier.GOVERNING_IMMORTAL};
        for (int i = 0; i < above.length; i++) helper.assertTrue(above[i].ordinal() == 4 + i, above[i] + " has its place");
        ServerPlayer p = Tests.serverPlayer(helper, false);
        for (RealmTier realm : RealmTier.values()) {
            Progression.setRealm(p, realm);
            helper.assertTrue(Cultivation.of(p).realm() == realm, realm + " can be reached");
            var saved = Cultivation.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, Cultivation.of(p)).getOrThrow();
            helper.assertTrue(Cultivation.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow().realm() == realm, realm + " is saved");
        }
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "qing_lethal")
    public static void nobodyBelowVoidTribulantSurvivesHisHand(GameTestHelper helper) {
        ServerPlayer low = player(helper, RealmTier.SPIRIT_VOID);
        NirvanaBossEntity boss = boss(helper, low.position().add(6, 0, 0));
        low.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        low.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        low.getInventory().add(new ItemStack(Items.TOTEM_OF_UNDYING));
        low.getInventory().add(new ItemStack(Talismans.item(Talismans.Kind.SUBSTITUTE, 1).get(), 2));
        Talismans.invoke(low, Talismans.Kind.VAJRA, 1);
        low.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 400, 4));
        low.setAbsorptionAmount(500);
        helper.assertTrue(CelestialSpells.smite(boss, low, 1), "it lands");
        helper.assertFalse(low.isAlive(), "armour, resistance, totem, vajra and paper man are nothing to it");
        helper.assertTrue(Cultivation.of(low).regressed().realm() == RealmTier.MORTAL, "and the usual regression follows");
        leave(low);

        ServerPlayer high = player(helper, RealmTier.VOID_TRIBULANT);
        float before = high.getHealth();
        helper.assertTrue(CelestialSpells.smite(boss, high, 1), "it lands on a Void Tribulant too");
        helper.assertTrue(high.isAlive() && high.getHealth() < before, "who is hurt and stands: " + high.getHealth() + " of " + before);
        leave(high);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "qing_step")
    public static void aVoidStepPassesThroughAndASealStopsIt(GameTestHelper helper) {
        ServerPlayer p = player(helper, RealmTier.ASCENDANT);
        NirvanaBossEntity boss = boss(helper, p.position().add(6, 0, 0));
        Cultivation.learn(p, Skills.Skill.VOID_STEP);
        Cultivation.of(p).energy = 300;
        Vec3 at = p.position();
        CelestialSpells.hold(p, at, 48);
        helper.assertFalse(VoidStep.dash(p, new Vec3(1, 0, 0)), "nothing steps out of a closed seal");
        p.moveTo(at.x + 3, at.y, at.z);
        CelestialSpells.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(p.position().distanceTo(at) < 0.5, "and walking brings them back");
        CelestialSpells.free(p);
        helper.assertTrue(VoidStep.dash(p, new Vec3(1, 0, 0)), "free again");
        helper.assertFalse(CelestialSpells.smite(boss, p, 1), "the blow finds nobody there");
        helper.assertTrue(p.isAlive(), "alive, at a realm he kills with a touch");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "qing_aura")
    public static void theArsenalWeighsOnEveryoneUnderIt(GameTestHelper helper) {
        ServerPlayer p = player(helper, RealmTier.VOID_TRIBULANT);
        ServerLevel level = helper.getLevel();
        NirvanaBossEntity boss = boss(helper, p.position().add(20, 0, 0));
        // high up, so that the volleys cut nothing of the tests' own
        Vec3 at = p.position().add(0, 90, 0);
        p.moveTo(at.x, at.y, at.z);
        var spell = new CelestialSpells.Working(level, boss, new Cast(-1, Spell.ARSENAL.ordinal(), at, new Vec3(-1, 0, 0), 45, 7), false, true);
        for (int i = 0; i < 10; i++) spell.tick();
        var slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        helper.assertTrue(slow != null && slow.getAmplifier() >= 2, "the slaughter aura slows whoever stands in it");
        float before = p.getHealth();
        for (int i = 10; i < Spell.ARSENAL.life; i++) spell.tick();
        helper.assertTrue(p.getHealth() < before, "and its volleys strike whoever stays");
        mend(helper, level);
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "qing_stones")
    public static void monolithsAreTornLooseAndThrown(GameTestHelper helper) {
        ServerPlayer p = player(helper, RealmTier.ASCENDANT);
        ServerLevel level = helper.getLevel();
        Vec3 at = p.position().add(0, 80, 0);
        p.moveTo(at.x, at.y, at.z);
        NirvanaBossEntity boss = boss(helper, at.add(0, 10, 30));
        var spell = new CelestialSpells.Working(level, boss, new Cast(-1, Spell.MONOLITHS.ordinal(), at, new Vec3(0, 0, -1), 4, 11), false, true);
        spell.tick();
        helper.assertTrue(spell.quarries.size() == 4, "four stones, from four places");
        for (Vec3 from : spell.quarries) {
            BlockPos middle = BlockPos.containing(from);
            for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, -2, -2), middle.offset(2, 2, 2))) level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var land = MirrorSanctuaryReset.of(level);
        for (int i = 1; i < 40; i++) {
            spell.tick();
            land.work(level, boss);
        }
        for (Vec3 from : spell.quarries) helper.assertTrue(level.getBlockState(BlockPos.containing(from)).isAir(), "the land is left with a hole in it");
        helper.assertTrue(p.isAlive(), "nothing thrown yet");
        for (int i = 0; i < 4; i++) {
            Vec3 stone = CelestialSpells.orbit(spell.cast, i, 60);
            helper.assertTrue(stone.horizontalDistance() > 20, "they circle him first");
        }
        for (int i = 40; i < Spell.MONOLITHS.life && p.isAlive(); i++) {
            spell.tick();
            land.work(level, boss);
        }
        helper.assertFalse(p.isAlive(), "and then they are thrown at whoever is there");
        mend(helper, level);
        for (Vec3 from : spell.quarries) {
            BlockPos middle = BlockPos.containing(from);
            helper.assertTrue(level.getBlockState(middle).is(Blocks.OBSIDIAN), "the island is whole again");
            for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, -2, -2), middle.offset(2, 2, 2))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "qing_land")
    public static void whatHeBreaksIsPutBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var land = MirrorSanctuaryReset.of(level);
        MirrorSanctuaryReset.forget(level);
        BlockPos middle = helper.absolutePos(new BlockPos(4, 4, 4));
        Vec3 at = Vec3.atCenterOf(middle);
        List<BlockPos> all = BlockPos.betweenClosedStream(middle.offset(-1, -1, -1), middle.offset(1, 1, 1)).map(BlockPos::immutable).toList();
        for (BlockPos pos : all) level.setBlockAndUpdate(pos, Blocks.PACKED_ICE.defaultBlockState());
        level.setBlockAndUpdate(middle.above(), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(middle.below(), MirrorSanctuaryReset.CORE.get().defaultBlockState());

        var rule = level.getGameRules().getRule(MirrorSanctuaryReset.GRIEFING);
        helper.assertTrue(rule.get(), "he breaks the land unless told not to");
        land.crater(at, 1.6, false);
        for (int i = 0; i < 40; i++) land.work(level, null);
        helper.assertTrue(land.broken() == 0, "never outside the Chaos Rim");
        rule.set(false, level.getServer());
        land.crater(at, 1.6, true);
        for (int i = 0; i < 40; i++) land.work(level, null);
        rule.set(true, level.getServer());
        helper.assertTrue(land.broken() == 0, "nor against the game rule");

        land.crater(at, 1.9, true);
        for (int i = 0; i < 40; i++) land.work(level, null);
        helper.assertTrue(level.getBlockState(middle).isAir() && land.broken() > 0, "a crater");
        helper.assertTrue(level.getBlockState(middle.above()).is(Blocks.CHEST), "what holds something is spared");
        helper.assertTrue(level.getBlockState(middle.below()).is(MirrorSanctuaryReset.CORE.get()), "the core slab cannot be broken");
        land.freeze(middle, true);
        for (int i = 0; i < 40; i++) land.work(level, null);
        mend(helper, level);
        for (BlockPos pos : all) {
            if (!pos.equals(middle.above()) && !pos.equals(middle.below())) helper.assertTrue(level.getBlockState(pos).is(Blocks.PACKED_ICE), "as it was at " + pos);
        }
        helper.succeed();
    }

    /** From his seat to his end: he wakes, takes the fight up into the high sky, loses the last seals and leaves his gifts. */
    @GameTest(template = "empty", batch = "qing_fight", timeoutTicks = 1000)
    public static void heRisesIntoTheHighSkyAndFalls(GameTestHelper helper) {
        ServerPlayer p = player(helper, RealmTier.GOVERNING_IMMORTAL);
        p.setNoGravity(true);
        ServerLevel level = helper.getLevel();
        NirvanaBossEntity boss = boss(helper, p.position().add(3, 0, 0));
        level.addFreshEntity(boss);
        // he circles wider than the ground a test keeps awake
        hold(level, p.blockPosition(), true);
        // it is his flight that is being tried here, not the one he fights
        helper.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        helper.assertTrue(boss.seated() && boss.seals() == 9, "he sits under nine seals");
        helper.assertTrue(NirvanaBossEntity.altitude(-40) == 120 && NirvanaBossEntity.altitude(400) == 290, "his sky is from 120 to 290");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(!boss.seated() && boss.transforming(), "someone in the pavilion wakes him");
            float health = boss.getHealth();
            boss.hurt(p.damageSources().playerAttack(p), 50);
            helper.assertTrue(boss.getHealth() == health, "and nothing touches him while he wakes");
        });
        helper.runAfterDelay(140, () -> {
            helper.assertTrue(boss.phase() == 1 && !boss.transforming(), "the first seals");
            boss.hurt(p.damageSources().playerAttack(p), 100000);
            helper.assertTrue(boss.isAlive() && boss.getHealth() >= boss.getMaxHealth() * NirvanaBossEntity.SECOND - 1, "one blow ends a phase, never the fight");
            // with no land near them he has none to bring down, and stays up
            p.moveTo(p.getX(), 180, p.getZ());
        });
        // the test world is low: he has some way to climb
        helper.runAfterDelay(520, () -> {
            helper.assertTrue(boss.phase() == 2 && boss.getY() >= NirvanaBossEntity.LOW - 1 && boss.getY() <= NirvanaBossEntity.HIGH + 1, "in the high sky: " + boss.getY());
            boss.hurt(p.damageSources().playerAttack(p), 100000);
        });
        helper.runAfterDelay(660, () -> {
            helper.assertTrue(boss.phase() == 3 && boss.seals() == 0, "all nine are gone");
            helper.assertTrue(boss.getY() >= NirvanaBossEntity.LOW - 1 && boss.getY() <= NirvanaBossEntity.HIGH + 1, "still in the high sky");
            boss.hurt(p.damageSources().playerAttack(p), 100000);
            helper.assertTrue(boss.isDeadOrDying(), "and he can fall");
        });
        helper.runAfterDelay(800, () -> {
            helper.assertTrue(boss.isRemoved(), "he goes out like a lamp");
            var left = level.getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(6));
            for (var item : List.of(NirvanaBossEntity.SCROLL.get(), Arsenal.GLACIAL_SWORD.get(), LoreSites.REMNANTS.get(StoryArc.Entry.CELESTIAL_MADNESS).get())) {
                helper.assertTrue(left.stream().anyMatch(e -> e.getItem().is(item)), "he leaves " + item);
            }
            left.forEach(ItemEntity::discard);
            mend(helper, level);
            hold(level, p.blockPosition(), false);
            leave(p);
            helper.succeed();
        });
    }

    private static void hold(ServerLevel level, BlockPos middle, boolean held) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) level.setChunkForced((middle.getX() >> 4) + dx, (middle.getZ() >> 4) + dz, held);
        }
    }

    @GameTest(template = "empty", batch = "qing_scroll")
    public static void hisScrollTeachesThreeSmallerArts(GameTestHelper helper) {
        ServerPlayer p = player(helper, RealmTier.GOVERNING_IMMORTAL);
        for (Skills.Skill skill : NirvanaBossEntity.ARTS) {
            helper.assertTrue(skill.exclusive(), "no teacher has " + skill);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(NirvanaBossEntity.SCROLL.get()));
            NirvanaBossEntity.SCROLL.get().use(helper.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
            helper.assertTrue(Cultivation.of(p).knows(skill) && p.getMainHandItem().isEmpty(), "it teaches " + skill);
        }
        var husk = helper.spawn(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(6, 2, 4));
        husk.setNoAi(true);
        husk.setTarget(p);
        Cultivation.of(p).energy = 20000;
        helper.assertTrue(Skills.use(p, Skills.Skill.ICE_SEAL), "it can be cast");
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(!husk.isAlive() || husk.getHealth() < husk.getMaxHealth(), "and it bites");
            leave(p);
            helper.succeed();
        });
    }
}

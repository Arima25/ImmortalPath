package com.immortalpath;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The pill furnace, the elemental rites, rematch tokens, the tribulation and the heart demon mirror. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class TrialTests {
    private static ServerPlayer challenger(GameTestHelper helper, int x, int z) {
        var p = Tests.serverPlayer(helper, false);
        p.getAbilities().instabuild = false;
        BlockPos at = helper.absolutePos(new BlockPos(x, 2, z));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return p;
    }

    private static void leave(ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
    }

    private static List<HeartDemonEntity> shadows(GameTestHelper helper, ServerPlayer p) {
        return helper.getLevel().getEntitiesOfClass(HeartDemonEntity.class, p.getBoundingBox().inflate(16),
                m -> m.isAlive() && m.owner().filter(p.getUUID()::equals).isPresent());
    }

    /** Stands through a tribulation: healed between bolts, and the shadow cut down when it comes. */
    static void weather(GameTestHelper helper, ServerPlayer p) {
        for (int i = 0; i < 3000 && Tribulation.undergoing(p); i++) {
            p.setHealth(p.getMaxHealth());
            Tribulation.tick(p);
            if (Tribulation.wave(p) == 3) {
                for (var shadow : shadows(helper, p)) shadow.hurt(p.damageSources().playerAttack(p), 100000);
            }
        }
    }

    @GameTest(template = "empty")
    public static void theFurnaceTeachesMore(GameTestHelper helper) {
        var p = challenger(helper, 2, 2);
        BlockPos at = new BlockPos(4, 2, 4);
        helper.setBlock(at, PillFurnace.BLOCK.get());
        var furnace = (PillFurnace.Furnace) helper.getLevel().getBlockEntity(helper.absolutePos(at));
        for (var item : List.of(Wild.DEW_GRASS.get().asItem(), Wild.DEW_GRASS.get().asItem(), Items.SUGAR, Items.COAL)) {
            furnace.offer(p, new ItemStack(item));
        }
        helper.assertTrue(furnace.refining(), "the fire is lit");
        for (int i = 0; i < PillFurnace.REFINE_TICKS; i++) furnace.tick(helper.getLevel());
        helper.assertFalse(furnace.refining(), "and burns out");
        int xp = Cultivation.of(p).alchemyXp;
        helper.assertTrue(xp == 6, "a quarter more than the table's five, got " + xp);
        var made = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(at)).inflate(2),
                e -> e.getItem().is(Wild.QI_PILL.get()));
        helper.assertTrue(!made.isEmpty(), "a pill comes out");
        made.forEach(ItemEntity::discard);
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPureGradeLastsLonger(GameTestHelper helper) {
        var p = challenger(helper, 2, 2);
        ItemStack pill = new ItemStack(MortalWares.BONE_PILL.get());
        PillFurnace.reward(p, pill, 0);
        helper.assertTrue(PillFurnace.pure(pill), "a low roll is a pure grade");
        MortalWares.BONE_PILL.get().swallow(p, true);
        int ticks = p.getEffect(MortalWares.BONE_REFINED).getDuration();
        helper.assertTrue(ticks == 180 * 20 * 3 / 2, "half again as long, got " + ticks);
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void threeElementsOpenTheFiveEnergies(GameTestHelper helper) {
        var p = challenger(helper, 4, 4);
        Cultivation c = Cultivation.of(p);
        Progression.setRealm(p, RealmTier.THREE_FLOWERS);
        c.training = RealmTier.THREE_FLOWERS.comprehension;
        c.insight = RealmTier.THREE_FLOWERS.insight;
        helper.assertFalse(Progression.SCROLL.get().apply(p), "no scroll without the rite");
        helper.setBlock(new BlockPos(3, 2, 4), Blocks.IRON_BLOCK);
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.OAK_LOG);
        helper.setBlock(new BlockPos(4, 2, 6), Blocks.MAGMA_BLOCK);
        ElementalRite.attune(p);
        helper.assertTrue(ElementalRite.lit(c, ElementalRite.Element.METAL)
                && ElementalRite.lit(c, ElementalRite.Element.WOOD)
                && ElementalRite.lit(c, ElementalRite.Element.FIRE), "metal, wood and fire answer");
        helper.assertTrue(Progression.SCROLL.get().apply(p) && c.realm() == RealmTier.FIVE_ENERGIES, "the way opens");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aTokenCallsASlainMasterBack(GameTestHelper helper) {
        var p = challenger(helper, 2, 2);
        BlockPos at = new BlockPos(6, 2, 6), where = helper.absolutePos(at);
        helper.setBlock(at, SectCourt.HEART_BLOCK.get());
        var heart = (SectCourt.Heart) helper.getLevel().getBlockEntity(where);
        CompoundTag slain = new CompoundTag();
        slain.putBoolean("boss_spawned", true);
        slain.putBoolean("boss_dead", true);
        heart.loadCustomOnly(slain, helper.getLevel().registryAccess());
        var hit = new BlockHitResult(Vec3.atCenterOf(where), net.minecraft.core.Direction.UP, where, false);
        var token = new ItemStack(RematchTokens.THUNDER.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, token);
        helper.getLevel().getBlockState(where).useItemOn(token, helper.getLevel(), p, InteractionHand.MAIN_HAND, hit);
        boolean called = !heart.bossDead() && token.isEmpty();
        helper.setBlock(at, Blocks.AIR);
        helper.assertTrue(called, "the token is spent and the master returns");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theMirrorWearsCopiesThatNeverDrop(GameTestHelper helper) {
        var p = challenger(helper, 2, 2);
        Cultivation c = Cultivation.of(p);
        c.learned |= 1 << Skills.Skill.VOID_ECLIPSE.ordinal() | 1 << Skills.Skill.GALE_THRUST.ordinal();
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        var mirror = HeartDemonEntity.raise(helper.getLevel(), p, helper.absolutePos(new BlockPos(6, 2, 2)), false);
        helper.assertTrue(mirror != null, "it rises");
        for (var slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.CHEST)) {
            helper.assertTrue(mirror.getItemBySlot(slot).getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .contains(HeartDemonEntity.COPY), "a marked copy in " + slot);
        }
        helper.assertFalse(p.getMainHandItem().has(DataComponents.CUSTOM_DATA), "the real sword is untouched");
        double ratio = mirror.getMaxHealth() / p.getMaxHealth();
        helper.assertTrue(ratio >= 1.25, "tougher than its owner, got " + ratio);
        var names = mirror.moveSet().moves().stream().map(Moves.Move::name).toList();
        helper.assertTrue(names.contains("echo_thrust") && !names.contains("echo_star"), "only the arts learned: " + names);
        helper.assertTrue(mirror.moveSet().ultimate().name().equals("echo_eclipse"), "the Eclipse is its ultimate");
        mirror.hurt(p.damageSources().playerAttack(p), 100000);
        var dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, mirror.getBoundingBox().inflate(3),
                e -> e.getItem().is(Items.IRON_SWORD) || e.getItem().is(Items.SHIELD) || e.getItem().is(Items.IRON_CHESTPLATE));
        helper.assertTrue(dropped.isEmpty(), "nothing it wears falls");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theMirrorScarsTheLandButSparesWhatHoldsThings(GameTestHelper helper) {
        var p = challenger(helper, 1, 1);
        var mirror = HeartDemonEntity.raise(helper.getLevel(), p, helper.absolutePos(new BlockPos(5, 2, 5)), false);
        BlockPos plain = new BlockPos(6, 2, 5), chest = new BlockPos(4, 2, 5);
        helper.setBlock(plain, Blocks.DIRT);
        helper.setBlock(chest, Blocks.CHEST);
        mirror.ruin("echo_eclipse", new Vec3(1, 0, 0), 6, List.of());
        helper.assertBlockNotPresent(Blocks.DIRT, plain);
        helper.assertBlockPresent(Blocks.CHEST, chest);
        mirror.discard();
        helper.setBlock(chest, Blocks.AIR);
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theTribulationRaisesAPinnacle(GameTestHelper helper) {
        var p = challenger(helper, 4, 4);
        Cultivation c = Cultivation.of(p);
        Progression.setRealm(p, RealmTier.PINNACLE);
        helper.assertTrue(Tribulation.start(p, false), "heaven answers under open sky");
        helper.assertTrue(Tribulation.wave(p) == 1 && !c.awakened, "no realm yet");
        int reached = 1;
        for (int i = 0; i < 3000 && Tribulation.undergoing(p); i++) {
            p.setHealth(p.getMaxHealth());
            Tribulation.tick(p);
            int wave = Tribulation.wave(p);
            helper.assertTrue(wave == 0 || wave == reached || wave == reached + 1, "one wave at a time");
            if (wave > 0) reached = wave;
            if (wave == 3) {
                for (var shadow : shadows(helper, p)) shadow.hurt(p.damageSources().playerAttack(p), 100000);
            }
        }
        helper.assertTrue(reached == 4 && c.awakened, "four waves and Qi Condensation, reached " + reached);
        leave(p);
        helper.succeed();
    }

    /** Goes through the event bus, not the rules directly: a handler nobody registered does nothing in the game. */
    @GameTest(template = "empty")
    public static void theTribulationAndBoneRefiningAreWiredUp(GameTestHelper helper) {
        var p = challenger(helper, 4, 4);
        Progression.setRealm(p, RealmTier.PINNACLE);
        Tribulation.start(p, false);
        for (int i = 0; i < 170; i++) {
            p.setHealth(p.getMaxHealth());
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(p));
        }
        int wave = Tribulation.wave(p);
        Tribulation.fail(p);
        helper.assertTrue(wave == 2, "player ticks drive the trial, wave " + wave);
        // a beast, not the mock player, whose blows Epic Fight's handlers may call off first
        var struck = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        struck.addEffect(new MobEffectInstance(MortalWares.BONE_REFINED, 200));
        var blow = new LivingIncomingDamageEvent(struck, new DamageContainer(p.damageSources().generic(), 10));
        NeoForge.EVENT_BUS.post(blow);
        struck.discard();
        helper.assertTrue(blow.getAmount() < 10, "refined bone takes less, got " + blow.getAmount());
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aFailedTribulationGivesNothing(GameTestHelper helper) {
        var p = challenger(helper, 4, 4);
        Progression.setRealm(p, RealmTier.PINNACLE);
        Tribulation.start(p, false);
        Tribulation.fail(p);
        helper.assertTrue(!Tribulation.undergoing(p) && !Cultivation.of(p).awakened, "over, and nothing gained");
        leave(p);
        helper.succeed();
    }
}

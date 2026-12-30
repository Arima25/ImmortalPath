package com.immortalpath;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class QiTests {
    private static BlockState east(Block block) {
        return block.defaultBlockState().setValue(QiSignal.FACE, Direction.EAST);
    }

    private static void pressure(GameTestHelper h, BlockPos pos, int expected) {
        int actual = h.getBlockState(pos).getValue(QiSignal.POWER);
        h.assertTrue(actual == expected, "Expected " + expected + " Qi at " + pos + ", got " + actual);
    }

    @GameTest(template = "empty")
    public static void leyLinesCrossWallsAndDrain(GameTestHelper h) {
        BlockPos flag = new BlockPos(2, 55, 2);
        BlockPos upper = flag.above(18);
        h.setBlock(flag, Formations.FLAG.get());
        h.setBlock(flag.above(9), Blocks.STONE);
        h.setBlock(upper, Formations.FLAG.get());
        h.setBlock(flag.west(), east(QiSignal.INVERTER.get()));
        h.runAfterDelay(8, () -> {
            pressure(h, flag, 15);
            pressure(h, upper, 14);
            h.setBlock(flag.west(), Blocks.AIR);
        });
        h.runAfterDelay(31, () -> {
            pressure(h, upper, 0);
            pressure(h, flag, 0);
            h.setBlock(flag, Blocks.AIR);
            h.setBlock(flag.above(9), Blocks.AIR);
            h.setBlock(upper, Blocks.AIR);
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void controlledArraySleepsWithoutFuelLoss(GameTestHelper h) {
        var level = h.getLevel();
        var player = Tests.serverPlayer(h);
        player.getAbilities().instabuild = true;
        BlockPos pos = h.absolutePos(new BlockPos(4, 110, 4));
        List<BlockPos> members = List.of(pos, pos.south(3), pos.east(4));
        for (BlockPos flag : members) level.setBlockAndUpdate(flag, Formations.FLAG.get().defaultBlockState());
        h.assertTrue(Formations.activate(player, pos, Formations.Type.ILLUSION), "array raised");
        var core = (Formations.Core) level.getBlockEntity(pos);
        float full = core.reach();
        level.setBlockAndUpdate(pos.west(), QiSignal.WIRE.get().defaultBlockState().setValue(QiSignal.POWER, 5));
        core.propagate(level, core.getBlockState());
        h.assertTrue(core.pressure == 4 && core.reach() < full, "incoming pressure scales reach");
        level.setBlockAndUpdate(pos.west(), Blocks.AIR.defaultBlockState());
        core.propagate(level, core.getBlockState());
        float remaining = core.fuel;
        core.tick(level);
        h.assertTrue(core.pressure == 0 && remaining == core.fuel, "disconnected array stays dormant");
        for (BlockPos flag : members) level.setBlockAndUpdate(flag, Blocks.AIR.defaultBlockState());
        player.getServer().getPlayerList().remove(player);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rotateAndBalanceSpiritSoil(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos bed = h.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(bed, SpiritSoil.SOIL.get().defaultBlockState());
        SpiritSoil.exhaust(level, bed, ElementalRite.Element.WOOD);
        SpiritSoil.exhaust(level, bed, ElementalRite.Element.WOOD);
        h.assertTrue(level.getBlockState(bed).getValue(SpiritSoil.PURITY) == 5, "repeated wood depletes the bed");
        level.setBlockAndUpdate(bed.east(), Blocks.IRON_BLOCK.defaultBlockState());
        SpiritSoil.SOIL.get().randomTick(level.getBlockState(bed), level, bed, level.random);
        h.assertTrue(level.getBlockState(bed).getValue(SpiritSoil.PURITY) == 6, "metal balances wood");
        SpiritSoil.exhaust(level, bed, ElementalRite.Element.WATER);
        h.assertTrue(level.getBlockState(bed).getValue(SpiritSoil.PURITY) == 7, "rotation restores purity");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void welcomeExtendsAboveTheFloor(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos heart = h.absolutePos(new BlockPos(4, 75, 4));
        level.setBlockAndUpdate(heart, SectCourt.HEART_BLOCK.get().defaultBlockState());
        var court = (SectCourt.Heart) level.getBlockEntity(heart);
        court.onLoad();
        var player = Tests.serverPlayer(h, false);
        h.assertTrue(SectCourt.forbidsDevice(level, heart.above().east(5), player), "peace covers air over the floor");
        h.assertFalse(SectCourt.forbidsDevice(level, heart.above().east(35), player), "outside is open");
        level.setBlockAndUpdate(heart, Blocks.AIR.defaultBlockState());
        player.getServer().getPlayerList().remove(player);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void inkDecaysAndRelayBoosts(GameTestHelper h) {
        BlockPos start = new BlockPos(1, 2, 1);
        h.setBlock(start, east(QiSignal.INVERTER.get()));
        List<BlockPos> path = new ArrayList<>();
        for (int i = 1; i <= 6; i++) path.add(start.east(i));
        path.add(start.east(6).south());
        for (int i = 6; i >= 0; i--) path.add(start.east(i).south(2));
        path.add(start.south(3));
        path.add(start.south(4));
        for (BlockPos pos : path) h.setBlock(pos, QiSignal.WIRE.get());
        BlockPos relay = start.east(2).south(3);
        h.setBlock(relay, QiSignal.RELAY.get().defaultBlockState().setValue(QiSignal.FACE, Direction.SOUTH));
        h.setBlock(relay.south(), QiSignal.WIRE.get());
        h.runAfterDelay(23, () -> {
            for (int i = 0; i < path.size(); i++) pressure(h, path.get(i), 15 - i);
            pressure(h, relay, 15);
            pressure(h, relay.south(), 15);
            h.setBlock(start, Blocks.AIR);
        });
        h.runAfterDelay(64, () -> {
            for (BlockPos pos : path) pressure(h, pos, 0);
            pressure(h, relay, 0);
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void sealsFilterAndInvert(GameTestHelper h) {
        BlockPos at = new BlockPos(4, 2, 4);
        h.setBlock(at, QiSignal.TRIGGER.get());
        h.setBlock(at.east(), east(QiSignal.INVERTER.get()));
        var foe = h.spawn(EntityType.HUSK, at);
        foe.setNoAi(true);
        var player = Tests.serverPlayer(h, false);
        h.assertTrue(QiSignal.Trigger.accepts(0, foe) && !QiSignal.Trigger.accepts(0, player), "hostile filter");
        h.assertTrue(!QiSignal.Trigger.accepts(1, foe) && QiSignal.Trigger.accepts(1, player), "player filter");
        h.assertFalse(QiSignal.Trigger.accepts(2, foe), "common husks are not elite");
        player.getServer().getPlayerList().remove(player);
        h.runAfterDelay(6, () -> {
            pressure(h, at, 15);
            pressure(h, at.east(), 0);
            h.setBlock(at, QiSignal.TRIGGER.get().defaultBlockState().setValue(QiSignal.FILTER, 1));
        });
        h.runAfterDelay(12, () -> {
            pressure(h, at, 0);
            pressure(h, at.east(), 15);
            foe.discard();
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void herbFeedsInkAndGleaner(GameTestHelper h) {
        BlockPos herb = new BlockPos(3, 2, 3);
        BlockPos node = herb.east(2);
        h.setBlock(herb.below(), SpiritSoil.SOIL.get());
        h.setBlock(herb, Wild.DEW_GRASS.get());
        h.setBlock(herb.west(), QiSignal.WIRE.get());
        h.setBlock(herb.east(), east(QiSignal.COMPARATOR.get()));
        h.setBlock(node.south(), Blocks.HOPPER);
        h.runAfterDelay(4, () -> {
            pressure(h, herb.west(), 4 + ElementalRite.Element.WATER.ordinal());
            pressure(h, herb.east(), 15);
            h.setBlock(node, QiSignal.GLEANER.get());
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(h.getBlockState(herb).is(Wild.DEW_GRASS.get())
                    && !SpiritHerb.mature(h.getBlockState(herb)), "cutting replanted");
            var hopper = (HopperBlockEntity) h.getBlockEntity(node.south());
            h.assertTrue(hopper.getItem(0).is(Wild.DEW_GRASS.get().asItem()), "harvest reached hopper");
            pressure(h, herb.west(), 0);
            h.assertTrue(h.getBlockState(herb.below()).getValue(SpiritSoil.LAST) > 0, "soil remembers harvest");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void projectorFiresOncePerEdge(GameTestHelper h) {
        BlockPos pos = new BlockPos(3, 2, 3);
        var owner = Tests.serverPlayer(h, false);
        owner.getAbilities().instabuild = false;
        h.setBlock(pos, east(QiSignal.PROJECTOR.get()));
        var device = (QiSignal.Device) h.getBlockEntity(pos);
        ItemStack ammo = new ItemStack(Talismans.item(Talismans.Kind.SWORD_LIGHT, 0).get(), 2);
        h.assertTrue(device.load(owner, ammo) && device.load(owner, ammo), "loaded two shots");
        var target = h.spawn(EntityType.HUSK, pos.east(3));
        target.setNoAi(true);
        float health = target.getHealth();
        h.setBlock(pos.west(), east(QiSignal.INVERTER.get()));
        h.runAfterDelay(6, () -> {
            h.assertTrue(target.getHealth() < health && device.ammo.getCount() == 1, "first shot struck ahead");
            h.setBlock(pos.south(), Blocks.STONE);
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(device.ammo.getCount() == 1, "held input did not fire twice");
            h.setBlock(pos.west(), Blocks.AIR);
        });
        h.runAfterDelay(14, () -> h.setBlock(pos.west(), east(QiSignal.INVERTER.get())));
        h.runAfterDelay(20, () -> {
            h.assertTrue(device.ammo.isEmpty(), "second rising edge");
            owner.getServer().getPlayerList().remove(owner);
            target.discard();
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void vanillaBridgeIsDirectional(GameTestHelper h) {
        BlockPos pos = new BlockPos(3, 2, 4);
        h.setBlock(pos, east(QiSignal.RELAY.get()).setValue(QiSignal.BRIDGE, QiSignal.READ)
                .setValue(QiSignal.DELAY, 4));
        h.setBlock(pos.east(), east(QiSignal.COMPARATOR.get()).setValue(QiSignal.BRIDGE, QiSignal.EMIT));
        h.setBlock(pos.west(), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(4, () -> pressure(h, pos, 0));
        h.runAfterDelay(13, () -> {
            pressure(h, pos, 15);
            BlockPos out = h.absolutePos(pos.east());
            h.assertTrue(h.getLevel().getSignal(out, Direction.WEST) == 15, "front emits");
            h.assertTrue(h.getLevel().getSignal(out, Direction.EAST) == 0, "rear isolated");
            h.setBlock(pos.west(), Blocks.AIR);
        });
        h.runAfterDelay(30, () -> {
            pressure(h, pos, 0);
            pressure(h, pos.east(), 0);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void hoppersFeedAndCollectPills(GameTestHelper h) {
        BlockPos pos = new BlockPos(4, 3, 4);
        h.setBlock(pos, PillFurnace.BLOCK.get());
        h.setBlock(pos.above(), Blocks.HOPPER);
        h.setBlock(pos.below(), Blocks.HOPPER);
        var top = (HopperBlockEntity) h.getBlockEntity(pos.above());
        var bottom = (HopperBlockEntity) h.getBlockEntity(pos.below());
        top.setItem(0, new ItemStack(Items.COAL));
        top.setItem(1, new ItemStack(Wild.DEW_GRASS.get(), 2));
        top.setItem(2, new ItemStack(Items.SUGAR));
        h.runAfterDelay(220, () -> {
            h.assertTrue(top.isEmpty(), "input hopper emptied");
            h.assertTrue(bottom.getItem(0).is(Wild.QI_PILL.get()), "output hopper received the pill");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void comparatorTracksItsChosenTarget(GameTestHelper h) {
        BlockPos pos = new BlockPos(5, 2, 3);
        var target = h.spawn(EntityType.HUSK, pos.west(2));
        target.setNoAi(true);
        target.setHealth(target.getMaxHealth() / 2);
        h.setBlock(pos, east(QiSignal.COMPARATOR.get()).setValue(QiSignal.MODE, 2));
        h.runAfterDelay(7, () -> {
            pressure(h, pos, 8);
            target.setHealth(target.getMaxHealth());
        });
        h.runAfterDelay(13, () -> {
            pressure(h, pos, 15);
            target.discard();
        });
        h.runAfterDelay(20, () -> {
            pressure(h, pos, 0);
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void pureAutomaticBatchSignalsCompletion(GameTestHelper h) {
        BlockPos pos = new BlockPos(3, 2, 3);
        h.setBlock(pos, PillFurnace.BLOCK.get());
        h.setBlock(pos.east(), east(QiSignal.COMPARATOR.get()).setValue(QiSignal.MODE, 3));
        var furnace = (PillFurnace.Furnace) h.getBlockEntity(pos);
        var port = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(pos), Direction.NORTH);
        ItemStack crop = new ItemStack(Wild.DEW_GRASS.get(), 3);
        PillFurnace.purify(crop);
        for (ItemStack stack : List.of(new ItemStack(Items.COAL), crop, new ItemStack(Items.SUGAR))) {
            h.assertTrue(ItemHandlerHelper.insertItemStacked(port, stack, false).isEmpty(), "hopper insertion");
        }
        for (int i = 0; i <= PillFurnace.REFINE_TICKS; i++) furnace.tick(h.getLevel());
        ItemStack pill = port.extractItem(5, 1, false);
        h.assertTrue(pill.is(Wild.QI_PILL.get()) && PillFurnace.pure(pill), "pure ingredient upgraded pill");
        h.assertTrue(port.getStackInSlot(0).getCount() == 1, "kept unused herb");
        h.runAfterDelay(3, () -> pressure(h, pos.east(), 15));
        h.runAfterDelay(10, () -> {
            pressure(h, pos.east(), 0);
            h.succeed();
        });
    }
}

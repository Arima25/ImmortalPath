package com.immortalpath;

import com.immortalpath.ElementalRite.Element;
import com.immortalpath.TeaDao.Grade;
import com.immortalpath.TeaDao.Pot;
import com.immortalpath.TeaDao.Tea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public final class TeaTests {
    private static void leave(ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
    }

    private static final BlockPos AT = new BlockPos(4, 2, 4);

    private static TeaStoveBlock.Kettle mist(GameTestHelper h, ServerPlayer p) {
        h.setBlock(AT, TeaStoveBlock.STOVE.get());
        var kettle = (TeaStoveBlock.Kettle) h.getBlockEntity(AT);
        kettle.offer(p, MortalFarming.SPRING.toStack());
        kettle.offer(p, new ItemStack(MortalFarming.LEAF.get()));
        kettle.offer(p, MortalFarming.RICE.toStack());
        kettle.offer(p, new ItemStack(Items.CHARCOAL));
        kettle.start(p);
        return kettle;
    }

    @GameTest(template = "empty")
    public static void hiddenTeaIsLearnedAtPeakAndRemembered(GameTestHelper h) {
        var p = Tests.serverPlayer(h);
        try {
            var c = Cultivation.of(p);
            var kettle = mist(h, p);
            h.assertFalse(c.tea.knows(Tea.MIST), "ingredients alone reveal nothing");
            for (int i = 0; i < TeaStoveBlock.STEEP; i += 5) kettle.step(h.getLevel());
            h.assertTrue(kettle.pot.tea() == Tea.MIST && c.tea.knows(Tea.MIST), "discovered Morning Mist");
            var tag = Cultivation.CODEC.encodeStart(NbtOps.INSTANCE, c).getOrThrow();
            var saved = Cultivation.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
            h.assertTrue(saved.regressed().tea.knows(Tea.MIST), "ledger survives save and regression");
            for (int i = 0; i < TeaStoveBlock.GRACE; i += 5) kettle.step(h.getLevel());
            h.assertTrue(kettle.pot.grade() == Grade.BITTER, "unattended charcoal steep turns bitter");
        } finally {
            leave(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rootsAndRitesMustAgree(GameTestHelper h) {
        var c = new Cultivation();
        c.awakened = true;
        c.root = Element.FIRE.ordinal() + 1;
        c.social.rites = ElementalRite.bit(Element.FIRE) | ElementalRite.bit(Element.WATER);
        c.energy = 31;
        h.assertTrue(TeaDao.infuse(c, Element.WATER).grade() == Grade.ASH, "wrong root curdles");
        h.assertTrue(TeaDao.infuse(c, null).tea() == Tea.SPARK && c.energy == 11, "own root costs twenty");
        h.assertTrue(TeaDao.infuse(c, Element.FIRE).grade() == Grade.ASH, "not enough Qi");
        c.energy = 40;
        c.social.rites = 0;
        h.assertTrue(TeaDao.infuse(c, null).grade() == Grade.ASH, "missing rite");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void daoTeaChecksKnowledgeAndFirstTaste(GameTestHelper h) {
        var p = Tests.serverPlayer(h);
        try {
            var c = Cultivation.of(p);
            var a = new ItemStack(MortalWares.MOON_LOTUS.get());
            var b = new ItemStack(Items.AMETHYST_SHARD);
            h.assertTrue(TeaDao.blend(c, false, a, b).grade() == Grade.CLOUDED, "unready");
            c.realm = RealmTier.THREE_FLOWERS.ordinal();
            c.alchemyXp = Mastery.xpFor(1);
            Pot pot = TeaDao.blend(c, false, b, a);
            h.assertTrue(pot.grade() == Grade.DAO, "order independent");
            int before = c.training;
            TeaDao.drink(p, pot, false);
            int after = c.training;
            TeaDao.drink(p, pot, false);
            h.assertTrue(after > before && c.training == after, "one spark per tea");
        } finally {
            leave(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 220)
    public static void comparatorTracksRealSteep(GameTestHelper h) {
        var p = Tests.serverPlayer(h);
        var kettle = mist(h, p);
        h.setBlock(AT.east(), QiSignal.COMPARATOR.get().defaultBlockState().setValue(QiSignal.FACE, Direction.EAST));
        h.assertTrue(kettle.signal() == 0, "starts at zero");
        h.runAfterDelay(78, () -> {
            int reading = h.getBlockState(AT.east()).getValue(QiSignal.POWER);
            h.assertTrue(reading >= 6 && reading <= 9, "partway through steep");
        });
        h.runAfterDelay(148, () -> {
            h.assertTrue(h.getBlockState(AT.east()).getValue(QiSignal.POWER) == 15, "peak");
            kettle.collect(p);
            leave(p);
        });
        h.runAfterDelay(155, () -> {
            h.assertTrue(h.getBlockState(AT.east()).getValue(QiSignal.POWER) == 0, "empty");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void gentleQiKeepsSpringTeaAtPeak(GameTestHelper h) {
        var p = Tests.serverPlayer(h);
        try {
            h.setBlock(AT, TeaStoveBlock.STOVE.get());
            h.setBlock(AT.west(), CourtyardBlocks.AQUEDUCT.get());
            h.setBlock(AT.west(2), Blocks.WATER);
            h.setBlock(AT.south(), QiSignal.WIRE.get().defaultBlockState().setValue(QiSignal.POWER, 4));
            var kettle = (TeaStoveBlock.Kettle) h.getBlockEntity(AT);
            kettle.offer(p, new ItemStack(MortalFarming.LEAF.get()));
            kettle.offer(p, MortalFarming.RICE.toStack());
            kettle.start(p);
            for (int i = 0; i < 240; i += 5) kettle.step(h.getLevel());
            h.assertTrue(kettle.signal() == 15 && kettle.pot.tea() == Tea.MIST, "aqueduct supplies water, low Qi preserves peak");
        } finally {
            leave(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void seatedPlayersShareOneSteep(GameTestHelper h) {
        var level = h.getLevel();
        h.setBlock(AT, TeaStoveBlock.TABLE.get());
        var service = (TeaSetBlock.Service) h.getBlockEntity(AT);
        var host = Tests.serverPlayer(h);
        var guest = Tests.serverPlayer(h);
        BlockPos pos = h.absolutePos(AT);
        try {
            for (ServerPlayer diner : java.util.List.of(host, guest)) {
                var seat = new TeaSetBlock.Seat(TeaSetBlock.SEAT.get(), level);
                seat.table = pos;
                seat.setPos((diner == host ? pos.west() : pos.east()).getCenter());
                level.addFreshEntity(seat);
                diner.startRiding(seat, true);
            }
            service.pour(TeaStoveBlock.filled(new Pot(Tea.EVERGREEN, Grade.PURE)));
            service.serve(level, host);
            h.assertTrue(TeaDao.has(host, Tea.EVERGREEN) && TeaDao.has(guest, Tea.EVERGREEN), "both drink");
            h.assertTrue(h.getBlockState(AT).getValue(TeaSetBlock.CUPS) == 1, "two cups used");
        } finally {
            if (host.getVehicle() instanceof TeaSetBlock.Seat seat) seat.discard();
            if (guest.getVehicle() instanceof TeaSetBlock.Seat seat) seat.discard();
            leave(host);
            leave(guest);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void pavilionSharesCupsWithWanderer(GameTestHelper h) {
        var p = Tests.serverPlayer(h);
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(AT);
        h.setBlock(AT, TeaStoveBlock.TABLE.get());
        var service = (TeaSetBlock.Service) h.getBlockEntity(AT);
        var pot = TeaStoveBlock.filled(new Pot(Tea.MIST, Grade.PURE));
        h.assertTrue(service.pour(pot) && !service.pour(pot), "one pot at a time");
        h.assertTrue(h.getBlockState(AT).getValue(TeaSetBlock.CUPS) == 3, "three cups");
        h.setBlock(AT.north(2), WuxiaDecor.FENCE.get());
        h.assertTrue(service.serene(level), "bamboo garden");
        var guest = Folk.spawn(level, pos.east(), Folk.Role.ROGUE, "");
        var seat = new TeaSetBlock.Seat(TeaSetBlock.SEAT.get(), level);
        seat.table = pos;
        seat.setPos(pos.south().getCenter());
        level.addFreshEntity(seat);
        p.startRiding(seat, true);
        try {
            service.serve(level, p);
            h.assertTrue(Cultivation.of(p).tea.seconds() > 90, "serene bonus");
            h.assertTrue(h.getBlockState(AT).getValue(TeaSetBlock.CUPS) == 1 && !guest.getActiveEffects().isEmpty(),
                    "each guest drinks a cup");
        } finally {
            guest.discard();
            seat.discard();
            leave(p);
        }
        h.succeed();
    }
}

package com.immortalpath;

import com.google.gson.JsonParser;
import com.immortalpath.BrightColdDimension.Column;
import com.immortalpath.BrightColdDimension.Island;
import com.immortalpath.BrightColdDimension.Kind;
import com.immortalpath.BrightColdDimension.Zone;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Bright Cold Realm: that it is registered, that its zones lie where they should, and that travellers land on stone. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class BrightColdTests {
    /** The test server makes no mod dimensions, so its files are read against the server's own registries. */
    private static LevelStem stem(GameTestHelper helper) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().getServer().registryAccess());
        try (var in = BrightColdTests.class.getResourceAsStream("/data/immortalpath/dimension/bright_cold.json")) {
            return LevelStem.CODEC.parse(ops, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))).getOrThrow();
        } catch (Exception e) {
            helper.fail("bright cold dimension: " + e.getMessage());
            return null;
        }
    }

    @GameTest(template = "empty")
    public static void theBrightColdRealmIsRegistered(GameTestHelper helper) {
        helper.assertTrue(BrightColdDimension.LEVEL.location().toString().equals("immortalpath:bright_cold"), "its name");
        helper.assertTrue(RealmFork.Shore.BRIGHT_COLD.level == BrightColdDimension.LEVEL, "its gate on the platform leads to it");
        LevelStem stem = stem(helper);
        DimensionType type = stem.type().value();
        helper.assertTrue(type.minY() == -64 && type.height() == 384 && type.hasSkyLight(), "tall enough for its peaks");
        helper.assertTrue(stem.generator() instanceof BrightColdDimension.Generator made && made.getMinY() == type.minY() && made.getGenDepth() == type.height(), "its own generator");
        helper.assertTrue(stem.generator().getBiomeSource().possibleBiomes().size() == Zone.values().length, "five biomes, all of them known");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theStableRealmAndTheChaosRimAreApart(GameTestHelper helper) {
        var biomes = stem(helper).generator().getBiomeSource();
        for (int turn = 0; turn < 360; turn += 5) {
            double a = Math.toRadians(turn);
            for (int r = 0; r <= 3000; r += 50) {
                int x = (int) (Math.cos(a) * r), z = (int) (Math.sin(a) * r);
                Zone zone = BrightColdDimension.zone(x, 150, z);
                if (r <= 1700) helper.assertTrue(zone != Zone.CHAOS_RIM, "no storm at " + r);
                if (r >= 1900) helper.assertTrue(zone == Zone.CHAOS_RIM, "nothing but storm at " + r);
                if (r >= 1900) helper.assertTrue(new BrightColdDimension.Ground(x, z).height < -900, "and nothing underfoot");
                if (r <= 1600) helper.assertTrue(BrightColdDimension.height(x, z) > 10, "solid ground at " + r + ", " + turn);
            }
        }
        Object[][] places = {{0, 150, 0, Zone.SPIRE_PEAKS}, {-1200, 150, 0, Zone.SPIRE_PEAKS}, {0, 60, 200, Zone.TEMPLE_ABYSS},
                {BrightColdLandmarks.SWORD.getX(), 150, BrightColdLandmarks.SWORD.getZ(), Zone.SWORD_RIFT},
                {0, 150, 1200, Zone.DRAGON_RIDGE}, {1200, 150, 0, Zone.DRAGON_RIDGE}, {0, 150, 2200, Zone.CHAOS_RIM}};
        for (Object[] place : places) {
            int x = (int) place[0], y = (int) place[1], z = (int) place[2];
            Zone zone = (Zone) place[3];
            helper.assertTrue(BrightColdDimension.zone(x, y, z) == zone, zone + " at " + x + ", " + z + ", got " + BrightColdDimension.zone(x, y, z));
            helper.assertTrue(biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, null).is(zone.biome()), "and its biome agrees");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void travellersArriveOnStoneAboveTheClouds(GameTestHelper helper) {
        BlockPos at = BrightColdDimension.ARRIVAL;
        helper.assertTrue(at.getY() > BrightColdDimension.CLOUD_HIGH + 40, "above the cloud sea");
        Map<BlockPos, BlockState> built = furnished(at.getX() >> 4, at.getZ() >> 4);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockState floor = new Column(at.getX() + dx, at.getZ() + dz).at(at.getY() - 1);
                helper.assertTrue(floor != null && floor.isCollisionShapeFullBlock(helper.getLevel(), BlockPos.ZERO), "stone underfoot");
                for (int dy = 0; dy < 3; dy++) {
                    helper.assertTrue(new Column(at.getX() + dx, at.getZ() + dz).at(at.getY() + dy) == null, "room to stand");
                    helper.assertTrue(built.getOrDefault(at.offset(dx, dy, dz), Blocks.AIR.defaultBlockState()).isAir(), "and nothing built there");
                }
            }
        }
        // the ledge down to the valley never drops or climbs by more than a step
        double last = BrightColdDimension.PEAK;
        for (double a = 0.62; a < 0.6 + Math.PI * 2 - 0.02; a += 0.02) {
            double now = BrightColdDimension.ledge((int) Math.round(Math.cos(a) * 41), (int) Math.round(Math.sin(a) * 41));
            helper.assertTrue(last - now >= -0.5 && last - now <= 1.5, "a walkable way down at " + a + ": " + last + " to " + now);
            last = now;
        }
        helper.assertTrue(last < 66, "that ends in the valley");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void whoeverFallsOutOfTheRimIsSetDownOnSolidGround(GameTestHelper helper) {
        for (int turn = 0; turn < 360; turn += 20) {
            double a = Math.toRadians(turn);
            BlockPos back = BrightColdDimension.rescue(Math.cos(a) * 2300, Math.sin(a) * 2300);
            double r = Math.hypot(back.getX(), back.getZ());
            helper.assertTrue(r > 1500 && r < 1800, "at the near edge, not at " + r);
            helper.assertTrue(new Column(back.getX(), back.getZ()).at(back.getY() - 1) != null, "with ground under it");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void itsLandmarksStand(GameTestHelper helper) {
        BlockPos sword = BrightColdLandmarks.SWORD;
        helper.assertTrue(BrightColdDimension.height(sword.getX(), sword.getZ()) < BrightColdLandmarks.TIP - 25, "the sword hangs clear of the ground");
        helper.assertTrue(BrightColdLandmarks.sword(0, 150, 0).is(Blocks.SEA_LANTERN) && BrightColdLandmarks.sword(0, BrightColdLandmarks.TIP - 1, 0) == null, "lit, and touching nothing");
        helper.assertTrue(BrightColdDimension.height(sword.getX() + 170, sword.getZ()) > 120 && BrightColdDimension.height(sword.getX() - 170, sword.getZ()) > 120, "between the walls of its canyon");

        for (var dragon : BrightColdLandmarks.DRAGONS) {
            int arches = 0;
            for (double along = 0; along < dragon.length(); along += dragon.period()) {
                double[] at = dragon.point(along);
                int x = (int) at[0], z = (int) at[2];
                helper.assertTrue(BrightColdDimension.zone(x, 150, z) == Zone.DRAGON_RIDGE, "a dragon keeps to its ridge at " + x + ", " + z);
                if (new Column(x, z).at((int) at[1]) != null && BrightColdDimension.height(x, z) < at[1] - dragon.girth() - 4) arches++;
            }
            helper.assertTrue(arches >= 2, "it stands clear of the ground in arches, got " + arches);
        }

        EnumSet<Kind> kinds = EnumSet.noneOf(Kind.class);
        for (Island island : BrightColdDimension.islands(0, 2300, 700)) {
            if (Math.hypot(island.x(), island.z()) < 1750) continue;
            kinds.add(island.kind());
            int y = island.kind() == Kind.SHARD ? island.y() : island.top(island.x(), island.z());
            helper.assertTrue(new Column(island.x(), island.z()).at(y) != null, "an island is where it says it is");
        }
        helper.assertTrue(kinds.containsAll(EnumSet.of(Kind.BROKEN, Kind.SHARD, Kind.MIRROR)), "monoliths, shards and still sanctuaries: " + kinds);
        helper.succeed();
    }

    /** What the landmarks put into one chunk. */
    private static Map<BlockPos, BlockState> furnished(int chunkX, int chunkZ) {
        Map<BlockPos, BlockState> built = new HashMap<>();
        BrightColdLandmarks.furnish(new BrightColdLandmarks.Pen() {
            @Override
            public void set(int x, int y, int z, BlockState state) {
                if (x >> 4 == chunkX && z >> 4 == chunkZ) built.put(new BlockPos(x, y, z), state);
            }

            @Override
            public boolean air(int x, int y, int z) {
                return x >> 4 == chunkX && z >> 4 == chunkZ && !built.containsKey(new BlockPos(x, y, z));
            }
        }, chunkX * 16, chunkZ * 16);
        return built;
    }
}

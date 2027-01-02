package com.immortalpath;

import static com.immortalpath.BrightColdDimension.height;
import static com.immortalpath.BrightColdDimension.s;

import com.immortalpath.BrightColdFolk.Race;
import com.immortalpath.BrightColdFolk.Role;
import com.immortalpath.BrightColdLandmarks.Pen;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

import javax.annotation.Nullable;

/**
 * Where the tribes live: the Heaven-Earth Palace on the court of arrival, the seats of the Heaven and Earth tribes, and
 * the lanterns of the Heart Tribe on the still islands of the storm. The buildings are part of the land, placed by
 * position alone; their people are raised when a traveller comes near and are never saved.
 */
public class BrightColdOutposts {
    // ---- the palace's own stones ----

    public static final DeferredBlock<Block> STELE = SectContent.BLOCKS.registerBlock("ascender_registry_stele", Stele::new,
            BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.AMETHYST).lightLevel(s -> 9).noLootTable());
    public static final DeferredBlock<Block> BEACON = SectContent.BLOCKS.registerBlock("wayfinder_beacon", Beacon::new,
            BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.AMETHYST).lightLevel(s -> 15).noLootTable());
    public static final DeferredBlock<Block> AMBER = SectContent.BLOCKS.registerSimpleBlock("amber_vein_stone",
            BlockBehaviour.Properties.of().strength(1.8f, 6).requiresCorrectToolForDrops().sound(SoundType.AMETHYST).lightLevel(s -> 10));

    static void register() {
        SectContent.ITEMS.registerSimpleBlockItem(STELE);
        SectContent.ITEMS.registerSimpleBlockItem(BEACON);
        SectContent.ITEMS.registerSimpleBlockItem(AMBER);
    }

    private static final int FLOOR = BrightColdDimension.PEAK + 1;
    static final BlockPos STELE_AT = new BlockPos(0, FLOOR + 1, -14);
    /** The three beacons of the court: toward Heaven, toward Earth, toward the storm. */
    static final List<BlockPos> BEACONS = List.of(new BlockPos(-21, FLOOR + 2, -21), new BlockPos(21, FLOOR + 2, 21), new BlockPos(-21, FLOOR + 2, 21));

    /** The four points of the outer rim that the Inspectors walk between. */
    static BlockPos axis(int i) {
        int turn = Math.floorMod(i, 4);
        return new BlockPos(turn == 1 ? 30 : turn == 3 ? -30 : 0, FLOOR, turn == 0 ? -30 : turn == 2 ? 30 : 0);
    }

    // ---- where the seats stand ----

    /** One seat of a tribe: its middle, on ground found near where it was wanted. */
    enum Seat {
        TALL_TREE(-620, 40), CLOUD_SPIRES(-520, -520), ASURA_FORTRESS(-300, -760), BEAST_CITADEL(-180, 900), SHARK_TRENCH(780, 240);

        private final int x, z;
        private BlockPos found;

        Seat(int x, int z) {
            this.x = x;
            this.z = z;
        }

        /** The nearest spot round the wanted one that no great pillar or cliff stands on. */
        synchronized BlockPos at() {
            if (found != null) return found;
            int best = Integer.MAX_VALUE;
            for (int i = 0; i < 160 && best > 12; i++) {
                double a = i * 2.4, out = i * 1.4;
                int px = x + (int) (Math.cos(a) * out), pz = z + (int) (Math.sin(a) * out);
                double low = 999, high = -999;
                for (int dx = -16; dx <= 16; dx += 8) {
                    for (int dz = -16; dz <= 16; dz += 8) {
                        double h = height(px + dx, pz + dz);
                        low = Math.min(low, h);
                        high = Math.max(high, h);
                    }
                }
                if (low < 20) continue;
                // the fortress is glad of high ground; the others want the valley floor
                int cost = (int) (high - low) + (this == ASURA_FORTRESS ? 0 : (int) Math.max(0, high - 110));
                if (cost < best) {
                    best = cost;
                    double[] sorted = {height(px, pz), height(px - 12, pz), height(px + 12, pz), height(px, pz - 12), height(px, pz + 12)};
                    java.util.Arrays.sort(sorted);
                    found = new BlockPos(px, (int) sorted[2] + 1, pz);
                }
            }
            if (found == null) found = new BlockPos(x, (int) Math.max(60, height(x, z)) + 1, z);
            return found;
        }
    }

    // ---- building ----

    private static final int HALF = 18;

    static void furnish(Pen pen, int left, int back) {
        if (Math.hypot(left + 8, back + 8) < 56) palace(pen);
        for (Seat seat : Seat.values()) {
            // the cheap test first: finding a seat's ground costs far more
            if (Math.abs(seat.x - left - 8) > 300 || Math.abs(seat.z - back - 8) > 300) continue;
            BlockPos at = seat.at();
            if (Math.abs(at.getX() - left - 8) > HALF + 12 || Math.abs(at.getZ() - back - 8) > HALF + 12) continue;
            switch (seat) {
                case TALL_TREE -> tree(pen, at);
                case CLOUD_SPIRES -> spires(pen, at);
                case ASURA_FORTRESS -> fortress(pen, at);
                case BEAST_CITADEL -> citadel(pen, at);
                case SHARK_TRENCH -> trench(pen, at);
            }
        }
        for (var island : BrightColdDimension.islands(left + 8, back + 8, 48)) {
            if (island.kind() == BrightColdDimension.Kind.MIRROR) lanterns(pen, island);
        }
    }

    private static void palace(Pen pen) {
        // the registry stele: a tablet of pale jade on a rune dais
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -1; dz <= 1; dz++) pen.set(dx, FLOOR, STELE_AT.getZ() + dz, s(Math.abs(dx) == 2 ? Blocks.QUARTZ_SLAB : Blocks.CHISELED_QUARTZ_BLOCK));
        }
        for (int dy = 0; dy < 3; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                pen.set(dx, FLOOR + 1 + dy, STELE_AT.getZ(), dx == 0 && dy == 0 ? s(STELE.get()) : s(dy == 2 ? BrightColdDimension.RUNE.get() : BrightColdDimension.JADE.get()));
            }
        }
        for (int i = 0; i < BEACONS.size(); i++) {
            BlockPos at = BEACONS.get(i);
            Block foot = i == 0 ? Blocks.GOLD_BLOCK : i == 1 ? Blocks.WAXED_COPPER_BLOCK : Blocks.AMETHYST_BLOCK;
            pen.set(at.getX(), at.getY() - 2, at.getZ(), s(foot));
            pen.set(at.getX(), at.getY() - 1, at.getZ(), s(Blocks.QUARTZ_PILLAR));
            pen.set(at.getX(), at.getY(), at.getZ(), s(BEACON.get()));
        }
    }

    /** A round floor with a solid footing down to the ground, and the air over it cleared. */
    private static void floor(Pen pen, BlockPos at, int radius, Block face, Block under) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int x = at.getX() + dx, z = at.getZ() + dz;
                for (int dy = 0; dy < 24; dy++) pen.set(x, at.getY() + dy, z, Blocks.AIR.defaultBlockState());
                pen.set(x, at.getY() - 1, z, s(face));
                for (int dy = 2; dy < 40 && pen.air(x, at.getY() - dy, z); dy++) pen.set(x, at.getY() - dy, z, s(under));
            }
        }
    }

    /** The Tall Tree Race: one vast spirit tree with terraces round its trunk. */
    private static void tree(Pen pen, BlockPos at) {
        floor(pen, at, HALF, Blocks.CALCITE, BrightColdDimension.SLATE.get());
        int x = at.getX(), y = at.getY(), z = at.getZ();
        BlockState leaf = s(Blocks.AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
        for (int dy = 0; dy < 34; dy++) {
            int r = dy < 3 ? 4 : 3;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) if (dx * dx + dz * dz <= r * r - 1) pen.set(x + dx, y + dy, z + dz, s(Blocks.CHERRY_WOOD));
            }
        }
        for (int k = 0; k < 2; k++) {
            int up = 11 + k * 11, wide = 12 - k * 3;
            for (int dx = -wide; dx <= wide; dx++) {
                for (int dz = -wide; dz <= wide; dz++) {
                    double r = Math.hypot(dx, dz);
                    if (r > wide || r < 3) continue;
                    pen.set(x + dx, y + up, z + dz, s(r > wide - 1.2 ? Blocks.STRIPPED_CHERRY_WOOD : Blocks.CHERRY_PLANKS));
                    if (r > wide - 1.2 && ((dx + dz) & 3) == 0) pen.set(x + dx, y + up + 1, z + dz, s(BrightColdDimension.LANTERN.get()));
                }
            }
        }
        // a stair of half steps wound round the trunk
        for (int i = 0; i < 88; i++) {
            double a = i * 0.29;
            for (double r = 4.2; r < 6.4; r += 0.9) {
                int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r), py = y + i / 4;
                pen.set(px, py, pz, s(Blocks.CHERRY_SLAB).setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                        i % 4 < 2 ? net.minecraft.world.level.block.state.properties.SlabType.BOTTOM : net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
                for (int over = 1; over <= 3; over++) pen.set(px, py + over, pz, Blocks.AIR.defaultBlockState());
            }
        }
        for (int dx = -15; dx <= 15; dx++) {
            for (int dy = -4; dy <= 9; dy++) {
                for (int dz = -15; dz <= 15; dz++) {
                    double r = Math.sqrt(dx * dx + dz * dz + dy * dy * 3.2);
                    if (r < 15 && r > 8 && ImmortalShores.hash(x + dx, y + dy, z + dz) % 3 > 0 && pen.air(x + dx, y + 36 + dy, z + dz)) {
                        pen.set(x + dx, y + 36 + dy, z + dz, leaf);
                    }
                }
            }
        }
    }

    /** The Paired Wings Race: thin white spires with swept pinions, carved by the wind. */
    private static void spires(Pen pen, BlockPos at) {
        floor(pen, at, HALF, Blocks.SMOOTH_QUARTZ, Blocks.CALCITE);
        int[][] where = {{0, -6, 38}, {-11, 6, 28}, {11, 6, 28}};
        for (int[] one : where) {
            int x = at.getX() + one[0], z = at.getZ() + one[1], tall = one[2];
            for (int dy = 0; dy < tall; dy++) {
                int r = dy < tall / 3 ? 2 : dy < tall * 2 / 3 ? 1 : 0;
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) if (Math.abs(dx) + Math.abs(dz) <= r + 1) pen.set(x + dx, at.getY() + dy, z + dz, s(Blocks.CALCITE));
                }
            }
            pen.set(x, at.getY() + tall, z, s(BrightColdDimension.LANTERN.get()));
            // two wings, each feathering upward and out
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 1; i <= 9; i++) {
                    for (int feather = 0; feather < 5 - i / 3; feather++) {
                        pen.set(x + side * i, at.getY() + tall / 2 + i - feather, z, s(feather == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.WHITE_STAINED_GLASS));
                    }
                }
            }
        }
    }

    /** The Human and Fighting Ghost Races, the Asura: a square war-fort with gold and crimson banners. */
    private static void fortress(Pen pen, BlockPos at) {
        floor(pen, at, HALF + 4, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS);
        int wall = 13;
        for (int dx = -wall; dx <= wall; dx++) {
            for (int dz = -wall; dz <= wall; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz)), near = Math.min(Math.abs(dx), Math.abs(dz));
                boolean tower = near >= wall - 2;
                if (far != wall && !(tower && near == wall - 2)) continue;
                boolean gate = dz == wall && Math.abs(dx) <= 2;
                int tall = tower ? 13 : 7;
                for (int dy = 0; dy < tall; dy++) {
                    if (gate && dy < 5) continue;
                    pen.set(at.getX() + dx, at.getY() + dy, at.getZ() + dz, s(dy % 5 == 4 ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS));
                }
                if ((dx + dz) % 2 == 0) pen.set(at.getX() + dx, at.getY() + tall, at.getZ() + dz, s(Blocks.POLISHED_BLACKSTONE_BRICK_WALL));
                // banners hang down the outer face
                if (far == wall && !tower && !gate && Math.floorMod(near, 6) < 2) {
                    int ox = Math.abs(dx) == wall ? Integer.signum(dx) : 0, oz = Math.abs(dz) == wall ? Integer.signum(dz) : 0;
                    for (int dy = 2; dy <= 6; dy++) {
                        pen.set(at.getX() + dx + ox, at.getY() + dy, at.getZ() + dz + oz, s(dy == 6 || Math.floorMod(near, 6) == 0 ? Blocks.YELLOW_WOOL : Blocks.RED_WOOL));
                    }
                }
            }
        }
        for (int[] corner : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            pen.set(at.getX() + corner[0] * wall, at.getY() + 14, at.getZ() + corner[1] * wall, s(Blocks.SHROOMLIGHT));
        }
    }

    /** The Beast Alliance citadel: a ring of stepped sandstone and bronze about its arena, ribbed with dragon bone. */
    private static void citadel(Pen pen, BlockPos at) {
        floor(pen, at, HALF + 4, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE);
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                double r = Math.hypot(dx, dz);
                int x = at.getX() + dx, z = at.getZ() + dz;
                if (r < 11) {
                    pen.set(x, at.getY() - 1, z, s(r > 10 ? Blocks.WAXED_CUT_COPPER : ImmortalShores.hash(x, 2, z) % 9 == 0 ? Blocks.BONE_BLOCK : Blocks.CUT_SANDSTONE));
                } else if (r >= 13 && r < 18 && Math.abs(dx) > 2) {
                    int tall = 2 + (int) (r - 13);
                    for (int dy = 0; dy < tall; dy++) pen.set(x, at.getY() + dy, z, s(dy == tall - 1 ? Blocks.WAXED_CUT_COPPER : Blocks.CUT_SANDSTONE));
                }
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + Math.PI / 8;
            // ribs that bow in over the sand
            for (int k = 0; k <= 12; k++) {
                double r = 17 - Math.pow(k / 12.0, 2) * 7;
                int px = at.getX() + (int) Math.round(Math.cos(a) * r), pz = at.getZ() + (int) Math.round(Math.sin(a) * r);
                pen.set(px, at.getY() + 4 + k, pz, s(Blocks.BONE_BLOCK));
            }
            pen.set(at.getX() + (int) Math.round(Math.cos(a) * 12), at.getY(), at.getZ() + (int) Math.round(Math.sin(a) * 12), s(AMBER.get()));
        }
    }

    /** The Blood Shark deeps: a long sunken channel, walled and lit, with a pier across it. */
    private static void trench(Pen pen, BlockPos at) {
        floor(pen, at, HALF, Blocks.SANDSTONE, Blocks.SANDSTONE);
        for (int dx = -15; dx <= 15; dx++) {
            int half = 6 - Math.abs(dx) / 5;
            for (int dz = -half - 1; dz <= half + 1; dz++) {
                boolean wall = Math.abs(dz) > half || Math.abs(dx) == 15;
                for (int dy = 1; dy <= 13; dy++) {
                    Block block = wall ? dy % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.PRISMARINE_BRICKS : dy == 13 ? Blocks.DARK_PRISMARINE : Blocks.WATER;
                    pen.set(at.getX() + dx, at.getY() - dy, at.getZ() + dz, s(block));
                }
            }
        }
        for (int dz = -7; dz <= 7; dz++) for (int dx = -1; dx <= 1; dx++) pen.set(at.getX() + dx, at.getY() - 1, at.getZ() + dz, s(Blocks.CUT_SANDSTONE));
    }

    /** Tattered silk lanterns that drift about a still island. */
    private static void lanterns(Pen pen, BrightColdDimension.Island island) {
        for (int i = 0; i < 6; i++) {
            int seed = ImmortalShores.hash(island.x(), i, island.z());
            double a = i * Math.PI / 3 + seed % 10 / 10.0, r = island.radius() * (1.05 + seed / 7 % 20 / 100.0);
            int x = island.x() + (int) Math.round(Math.cos(a) * r), z = island.z() + (int) Math.round(Math.sin(a) * r);
            int y = island.y() + 5 + seed / 13 % 8;
            pen.set(x, y + 2, z, s(Blocks.CHAIN));
            pen.set(x, y + 1, z, s(Blocks.RED_WOOL));
            pen.set(x, y, z, s(Blocks.SHROOMLIGHT));
            pen.set(x, y - 1, z, s(Blocks.CHAIN));
        }
    }

    // ---- their people ----

    /** A place that should have someone at it. */
    private record Post(int id, BlockPos at, Race race, Role role) {}

    private static final Map<Integer, BrightColdFolk> STANDING = new HashMap<>();
    /** Game time at which a post's keeper last fell. */
    private static final Map<Integer, Long> FALLEN = new HashMap<>();
    private static final Map<UUID, Long> SKIRMISHED = new HashMap<>();
    private static final List<BrightColdFolk> ROVERS = new ArrayList<>();

    private static List<Post> palacePosts() {
        List<Post> posts = new ArrayList<>();
        for (int i = 0; i < 4; i++) posts.add(new Post(i, axis(i), i % 2 == 0 ? Race.HUMAN : Race.PAIRED_WINGS, Role.INSPECTOR));
        posts.add(new Post(4, new BlockPos(12, FLOOR, -12), Race.HUMAN, Role.ELDER));
        posts.add(new Post(5, new BlockPos(-12, FLOOR, -12), Race.HUMAN, Role.GUARDIAN));
        return posts;
    }

    private static List<Post> seatPosts(Seat seat) {
        BlockPos at = seat.at();
        int id = 10 + seat.ordinal() * 10;
        return switch (seat) {
            case TALL_TREE -> List.of(new Post(id, at.offset(0, 0, 9), Race.TALL_TREE, Role.ELDER),
                    new Post(id + 1, at.offset(9, 0, 0), Race.TALL_TREE, Role.GUARD), new Post(id + 2, at.offset(-9, 0, 0), Race.FUNGAL_BONE, Role.GUARD));
            case CLOUD_SPIRES -> List.of(new Post(id, at.offset(0, 0, 6), Race.PAIRED_WINGS, Role.ELDER),
                    new Post(id + 1, at.offset(6, 0, -6), Race.PAIRED_WINGS, Role.GUARD), new Post(id + 2, at.offset(-6, 0, -6), Race.ROTTING_OWL, Role.GUARD));
            case ASURA_FORTRESS -> List.of(new Post(id, at, Race.ASURA, Role.ELDER),
                    new Post(id + 1, at.offset(3, 0, 16), Race.ASURA, Role.GUARD), new Post(id + 2, at.offset(-3, 0, 16), Race.HUMAN, Role.GUARD),
                    new Post(id + 3, at.offset(8, 0, -6), Race.ASURA, Role.GUARD));
            case BEAST_CITADEL -> List.of(new Post(id, at, Race.DRAGON, Role.CHAMPION),
                    new Post(id + 1, at.offset(0, 0, 20), Race.PEACOCK, Role.ELDER), new Post(id + 2, at.offset(4, 0, 20), Race.PENG, Role.GUARD),
                    new Post(id + 3, at.offset(-4, 0, -20), Race.INSECT, Role.GUARD));
            case SHARK_TRENCH -> List.of(new Post(id, at.offset(0, 0, 9), Race.BLOOD_SHARK, Role.ELDER),
                    new Post(id + 1, at.offset(10, 0, -8), Race.BLOOD_SHARK, Role.GUARD), new Post(id + 2, at.offset(-10, 0, -8), Race.BLOOD_SHARK, Role.GUARD));
        };
    }

    private static List<Post> heartPosts(BrightColdDimension.Island island) {
        int id = 1000 + (ImmortalShores.hash(island.x(), 3, island.z()) % 100000) * 4;
        BlockPos at = new BlockPos(island.x(), island.y() + 1, island.z());
        return List.of(new Post(id, at.offset(5, 0, 2), Race.HEART, Role.ELDER), new Post(id + 1, at.offset(-6, 0, 4), Race.HUMAN, Role.REFUGEE),
                new Post(id + 2, at.offset(-4, 0, -6), Race.INSECT, Role.REFUGEE));
    }

    static void fell(BrightColdFolk folk) {
        if (folk.site >= 0) FALLEN.put(folk.site, folk.level().getGameTime());
    }

    private static void muster(ServerLevel level, ServerPlayer player, List<Post> posts) {
        for (Post post : posts) {
            if (player.distanceToSqr(post.at.getCenter()) > 64 * 64 || !level.isLoaded(post.at)) continue;
            BrightColdFolk there = STANDING.get(post.id);
            if (there != null && there.isAlive() && there.level() == level) continue;
            Long fell = FALLEN.get(post.id);
            if (fell != null && level.getGameTime() - fell < (post.role == Role.CHAMPION ? 24000 : 6000)) continue;
            BlockPos at = footing(level, post.at);
            if (at == null) continue;
            BrightColdFolk folk = BrightColdFolk.spawn(level, at, post.race, post.role);
            if (folk == null) continue;
            folk.site = post.id;
            STANDING.put(post.id, folk);
        }
    }

    /** Room to stand at or near this height; null if there is none, for a post never puts anyone inside a wall. */
    @Nullable
    private static BlockPos footing(ServerLevel level, BlockPos at) {
        for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3, 4}) {
            BlockPos here = at.above(dy);
            if (!level.getBlockState(here.below()).getCollisionShape(level, here.below()).isEmpty()
                    && level.getBlockState(here).getCollisionShape(level, here).isEmpty()
                    && level.getBlockState(here.above()).getCollisionShape(level, here.above()).isEmpty()) return here;
        }
        return null;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0
                || player.level().dimension() != BrightColdDimension.LEVEL || player.isSpectator()) return;
        ServerLevel level = player.serverLevel();
        boolean atPalace = Math.hypot(player.getX(), player.getZ()) < 80 && player.getY() > FLOOR - 16;
        if (atPalace) muster(level, player, palacePosts());
        for (Seat seat : Seat.values()) {
            if (Math.abs(seat.x - player.getX()) < 320 && Math.abs(seat.z - player.getZ()) < 320
                    && player.distanceToSqr(seat.at().getCenter()) < 90 * 90) muster(level, player, seatPosts(seat));
        }
        if (DragonVeinZone.at(player.getX(), player.getZ()) == DragonVeinZone.Type.CHAOS_HEART) {
            for (var island : BrightColdDimension.islands((int) player.getX(), (int) player.getZ(), 64)) {
                // the Sealed Celestial keeps his own mirror
                if (island.kind() != BrightColdDimension.Kind.MIRROR
                        || MirrorSanctuaryReset.home().equals(island)) continue;
                muster(level, player, heartPosts(island));
            }
        }
        // the Palace looks at whoever stands on its court; patience runs only inside Heaven's vein
        if (atPalace && !player.isCreative()) BrightColdFactions.inspect(player);
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (DragonVeinZone.at(player.getX(), player.getZ()) == DragonVeinZone.Type.CELESTIAL) BrightColdFactions.patience(player);
        if (player.tickCount % 200 == 0) skirmish(level, player);
    }

    /** Whether this spot is near enough the border of the two blocs for their patrols to meet. */
    static boolean borderland(double x, double z) {
        if (BrightColdDimension.reach(x, z) >= BrightColdDimension.RIM - 120) return false;
        return Math.abs(BrightColdDimension.share(x, z)[1] - 0.5) < 0.42;
    }

    private static void skirmish(ServerLevel level, ServerPlayer player) {
        ROVERS.removeIf(f -> !f.isAlive());
        if (!borderland(player.getX(), player.getZ()) || level.getGameTime() - SKIRMISHED.getOrDefault(player.getUUID(), -10000L) < 3600) return;
        if (ROVERS.size() >= 12 || ROVERS.stream().anyMatch(f -> f.level() == level && f.distanceToSqr(player) < 96 * 96)) return;
        double a = level.random.nextDouble() * Math.PI * 2;
        int came = 0;
        Race[] races = {Race.ASURA, Race.PAIRED_WINGS, Race.BLOOD_SHARK, Race.INSECT};
        for (int i = 0; i < 4; i++) {
            double side = a + (i < 2 ? -0.3 : 0.3) + i * 0.03;
            BlockPos at = new BlockPos(Mth.floor(player.getX() + Math.cos(side) * 26), 0, Mth.floor(player.getZ() + Math.sin(side) * 26));
            if (!level.isLoaded(at)) continue;
            at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            if (Math.abs(at.getY() - player.getY()) > 20) continue;
            BrightColdFolk folk = BrightColdFolk.spawn(level, at, races[i], i < 2 ? Role.SCOUT : Role.RAIDER);
            if (folk == null) continue;
            folk.roving = 2400;
            ROVERS.add(folk);
            came++;
        }
        if (came > 0) {
            SKIRMISHED.put(player.getUUID(), level.getGameTime());
            player.displayClientMessage(Component.translatable("msg.immortalpath.skirmish"), false);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        STANDING.clear();
        FALLEN.clear();
        SKIRMISHED.clear();
        ROVERS.clear();
    }

    // ---- the stele and the beacons ----

    private static class Stele extends Block {
        Stele(Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                var tribes = Cultivation.of(player).tribes;
                player.displayClientMessage(Component.translatable("msg.immortalpath.registry_head"), false);
                for (var tribe : BrightColdFactions.Tribe.values()) {
                    player.displayClientMessage(Component.translatable("msg.immortalpath.registry_line", tribe.title(),
                            Component.translatable("tribe_rank.immortalpath." + BrightColdFactions.rank(tribes.standing(tribe))), tribes.standing(tribe)), false);
                }
                player.displayClientMessage(Component.translatable("msg.immortalpath.registry_state_" + tribes.inspection), false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    private static class Beacon extends Block {
        Beacon(Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                int which = pos.getX() < 0 && pos.getZ() < 0 ? 0 : pos.getX() >= 0 && pos.getZ() >= 0 ? 1 : 2;
                if (which == 2) {
                    player.displayClientMessage(Component.translatable("msg.immortalpath.beacon_storm", BrightColdDimension.RIM), false);
                } else {
                    for (Seat seat : Seat.values()) {
                        if ((seat.ordinal() < 3) != (which == 0)) continue;
                        BlockPos at = seat.at();
                        player.displayClientMessage(Component.translatable("msg.immortalpath.beacon_seat",
                                Component.translatable("seat.immortalpath." + seat.name().toLowerCase(java.util.Locale.ROOT)),
                                (int) Math.hypot(at.getX() - pos.getX(), at.getZ() - pos.getZ()),
                                Component.translatable("compass.immortalpath." + compass(at.getX() - pos.getX(), at.getZ() - pos.getZ()))), false);
                    }
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static String compass(double dx, double dz) {
        String[] names = {"east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast"};
        return names[Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8)];
    }
}

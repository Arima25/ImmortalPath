package com.immortalpath;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/**
 * The sanctuary the Sealed Celestial keeps, and everything his fight does to the land. Each block he removes or raises
 * is written down first, and the whole list is put back when the fight is over, won or lost. The work is spread over
 * ticks and capped, and the list is saved, so that a server stopped in mid fight still mends the sky.
 */
public class MirrorSanctuaryReset extends SavedData {
    /** Whether his fight may break blocks at all. Only ever asked out in the Chaos Rim. */
    public static final GameRules.Key<GameRules.BooleanValue> GRIEFING = GameRules.register(
            "immortalpath:boss_griefing", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));

    /** What his seat stands on. Nothing breaks it. */
    public static final DeferredBlock<Block> CORE = SectContent.BLOCKS.registerSimpleBlock("celestial_core_slab",
            BlockBehaviour.Properties.of().strength(-1f, 3600000f).noLootTable().sound(SoundType.AMETHYST).lightLevel(s -> 9));

    /** Blocks changed in a tick, blocks one fight may change, and how long he is gone once beaten. */
    static final int PER_TICK = 900, MOST = 60000, GONE = 24000 * 7;
    private static final int AHEAD = 60000;
    private static final Factory<MirrorSanctuaryReset> KIND =
            new Factory<>(MirrorSanctuaryReset::new, MirrorSanctuaryReset::load, null);
    private static final String FILE = "immortalpath_mirror_sanctuary";

    /** Loading this class registers the block and the rule. */
    static void register() {
        SectContent.ITEMS.registerSimpleBlockItem(CORE);
    }

    private static BrightColdDimension.Island home;

    /** The one frozen mirror he sits in; the others are empty. */
    static BrightColdDimension.Island home() {
        if (home == null) {
            home = BrightColdDimension.islands(-2300, 0, 500).stream()
                    .filter(i -> i.kind() == BrightColdDimension.Kind.MIRROR).findFirst().orElseThrow();
        }
        return home;
    }

    /** Where he sits: on the floor of the pavilion. */
    static Vec3 seat() {
        return new Vec3(home().x() + 0.5, home().y() + 1, home().z() + 0.5);
    }

    // ---- the record ----

    /** A block to be emptied, or with {@code to} filled. {@code anywhere} is for the tests, which have no Chaos Rim. */
    private record Change(long at, @Nullable BlockState to, boolean anywhere) {}

    private final Long2ObjectLinkedOpenHashMap<BlockState> journal = new Long2ObjectLinkedOpenHashMap<>();
    private final Deque<Change> work = new ArrayDeque<>();
    private boolean mending;
    @Nullable
    UUID keeper;
    long returns;

    static MirrorSanctuaryReset of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(KIND, FILE);
    }

    /** Drops the whole record. For tests, whose world is kept from one run to the next while they move about in it. */
    static void forget(ServerLevel level) {
        MirrorSanctuaryReset data = of(level);
        data.journal.clear();
        data.work.clear();
        data.mending = false;
        data.setDirty();
    }

    /** How many blocks are still to be put back. */
    public int broken() {
        return journal.size();
    }

    public boolean mending() {
        return mending;
    }

    private static MirrorSanctuaryReset load(CompoundTag tag, HolderLookup.Provider registries) {
        MirrorSanctuaryReset data = new MirrorSanctuaryReset();
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        for (Tag each : tag.getList("broken", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            BlockState state = NbtUtils.readBlockState(blocks, one.getCompound("state"));
            for (long at : one.getLongArray("at")) data.journal.put(at, state);
        }
        if (tag.hasUUID("keeper")) data.keeper = tag.getUUID("keeper");
        data.returns = tag.getLong("returns");
        // whatever was going on when the world was closed, it is over
        data.mending = !data.journal.isEmpty();
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var byState = new LinkedHashMap<BlockState, List<Long>>();
        journal.long2ObjectEntrySet().fastForEach(e -> byState.computeIfAbsent(e.getValue(), s -> new ArrayList<>()).add(e.getLongKey()));
        ListTag list = new ListTag();
        byState.forEach((state, at) -> {
            CompoundTag one = new CompoundTag();
            one.put("state", NbtUtils.writeBlockState(state));
            one.put("at", new LongArrayTag(at));
            list.add(one);
        });
        tag.put("broken", list);
        if (keeper != null) tag.putUUID("keeper", keeper);
        tag.putLong("returns", returns);
        return tag;
    }

    // ---- breaking ----

    /** Nothing that cannot be broken, holds something, belongs to someone or lies outside the storm. */
    static boolean breakable(ServerLevel level, BlockPos pos, BlockState state, @Nullable LivingEntity by, boolean anywhere) {
        if (state.isAir() || !level.getGameRules().getBoolean(GRIEFING)) return false;
        if (state.getDestroySpeed(level, pos) < 0 || state.hasBlockEntity() || state.is(BlockTags.WITHER_IMMUNE)) return false;
        if (!anywhere && !inTheStorm(level, pos)) return false;
        return by == null || state.canEntityDestroy(level, pos, by) && EventHooks.onEntityDestroyBlock(by, pos, state);
    }

    private static boolean inTheStorm(ServerLevel level, BlockPos pos) {
        return level.dimension() == BrightColdDimension.LEVEL
                && BrightColdDimension.reach(pos.getX(), pos.getZ()) >= BrightColdDimension.RIM - 40;
    }

    void change(BlockPos pos, @Nullable BlockState to, boolean anywhere) {
        if (work.size() < AHEAD) work.add(new Change(pos.asLong(), to, anywhere));
    }

    /** Empties a ball, ragged at its edge. */
    void crater(Vec3 at, double radius, boolean anywhere) {
        int r = (int) Math.ceil(radius);
        BlockPos middle = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-r, -r, -r), middle.offset(r, r, r))) {
            double away = Vec3.atCenterOf(pos).distanceTo(at) + ImmortalShores.hash(pos.getX(), pos.getY(), pos.getZ()) % 100 / 100.0;
            if (away <= radius) change(pos, null, anywhere);
        }
    }

    /** A furrow along a line, dug only where there is ground. */
    void trench(ServerLevel level, Vec3 from, Vec3 to, double wide, boolean anywhere) {
        double length = Math.max(0.1, from.distanceTo(to));
        for (double d = 0; d <= length; d += 1.4) {
            Vec3 at = from.lerp(to, d / length);
            if (level.isLoaded(BlockPos.containing(at)) && !level.getBlockState(BlockPos.containing(at)).isAir()) crater(at, wide, anywhere);
        }
    }

    /** Everything in an upright cylinder, from the middle outward. */
    void column(ServerLevel level, Vec3 at, double radius, boolean anywhere) {
        int r = (int) radius;
        List<BlockPos> feet = new ArrayList<>();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) if (x * x + z * z <= radius * radius) feet.add(BlockPos.containing(at.x + x, 0, at.z + z));
        }
        BlockPos middle = BlockPos.containing(at.x, 0, at.z);
        feet.sort(Comparator.comparingDouble(p -> p.distSqr(middle)));
        for (BlockPos foot : feet) {
            if (!level.isLoaded(foot)) continue;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, foot.getX(), foot.getZ());
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(foot.getX(), top, foot.getZ());
            // islands hang over one another: go on down through the air between them, but not for ever
            for (int y = top; y >= Math.max(level.getMinBuildHeight(), top - 130); y--) {
                pos.setY(y);
                if (!level.getBlockState(pos).isAir()) change(pos, null, anywhere);
            }
        }
    }

    /** A leaning spire of ice and black glass thrown up out of the ground. */
    void raise(ServerLevel level, Vec3 foot, int tall, int seed, boolean anywhere) {
        BlockPos base = ground(level, foot, 14);
        if (base == null) return;
        double leanX = CelestialSpells.chance(seed, 1) * 0.5 - 0.25, leanZ = CelestialSpells.chance(seed, 2) * 0.5 - 0.25;
        for (int y = 1; y < tall; y++) {
            double r = 2.6 * (1 - y / (double) tall) + 0.35;
            int k = (int) Math.ceil(r);
            for (int x = -k; x <= k; x++) {
                for (int z = -k; z <= k; z++) {
                    if (Math.hypot(x, z) > r) continue;
                    BlockPos pos = base.offset((int) Math.round(x + leanX * y), y, (int) Math.round(z + leanZ * y));
                    int pick = ImmortalShores.hash(pos.getX(), pos.getY(), pos.getZ()) % 100;
                    change(pos, (pick < 45 ? Blocks.OBSIDIAN : pick < 60 ? Blocks.CRYING_OBSIDIAN : pick < 85 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE)
                            .defaultBlockState(), anywhere);
                }
            }
        }
    }

    /** A shell of ice closed round someone two blocks tall: hard to wait out, quick to break. */
    void freeze(BlockPos feet, boolean anywhere) {
        for (int y = -1; y <= 2; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    int side = Math.abs(x) + Math.abs(z);
                    boolean shell = y == -1 || y == 2 ? side == 0 : side == 1 || side == 2 && y == 0;
                    if (shell) change(feet.offset(x, y, z), Blocks.PACKED_ICE.defaultBlockState(), anywhere);
                }
            }
        }
    }

    /** The highest solid block within this many blocks above or below, or null. */
    @Nullable
    static BlockPos ground(ServerLevel level, Vec3 at, int within) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable().move(0, within, 0);
        if (!level.isLoaded(pos)) return null;
        for (int i = 0; i <= within * 2; i++, pos.move(0, -1, 0)) {
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return pos.immutable();
        }
        return null;
    }

    /** Does what has been asked for, a bounded part of it each tick. */
    void work(ServerLevel level, @Nullable LivingEntity by) {
        int done = 0;
        // looking at a place costs little, changing it much more
        for (int i = 0; i < PER_TICK * 5 && done < PER_TICK && !work.isEmpty(); i++) {
            Change c = work.poll();
            BlockPos pos = BlockPos.of(c.at);
            if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) continue;
            BlockState now = level.getBlockState(pos);
            if (c.to != null) {
                if (!now.canBeReplaced() || !level.getGameRules().getBoolean(GRIEFING) || !c.anywhere && !inTheStorm(level, pos)) continue;
            } else if (!breakable(level, pos, now, by, c.anywhere)) {
                continue;
            }
            if (!journal.containsKey(c.at)) {
                if (journal.size() >= MOST) continue;
                journal.put(c.at, now);
                setDirty();
            }
            // no drops, and no neighbour told: it is all going to be put back
            level.setBlock(pos, c.to == null ? Blocks.AIR.defaultBlockState() : c.to, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            done++;
        }
    }

    /** The fight is over: from now on the land is put back as it was. */
    void mend() {
        work.clear();
        mending = !journal.isEmpty();
        setDirty();
    }

    /** Puts back a part of it. True once nothing is left to do. */
    boolean restore(ServerLevel level) {
        if (journal.isEmpty()) {
            mending = false;
            return true;
        }
        List<AABB> people = level.players().stream().map(p -> p.getBoundingBox().inflate(0.05)).toList();
        for (int i = Math.min(journal.size(), PER_TICK * 2); i > 0; i--) {
            long at = journal.firstLongKey();
            BlockState was = journal.removeFirst();
            BlockPos pos = BlockPos.of(at);
            boolean blocked = false;
            if (!was.isAir()) for (AABB one : people) blocked |= one.intersects(new AABB(pos));
            // far away, or somebody stands where it should go: ask again later
            if (!level.isLoaded(pos) || blocked) journal.put(at, was);
            else level.setBlock(pos, was, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        setDirty();
        if (journal.isEmpty()) mending = false;
        return journal.isEmpty();
    }

    // ---- keeping the place ----

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != BrightColdDimension.LEVEL) return;
        MirrorSanctuaryReset data = of(level);
        if (data.mending) data.restore(level);
        if (level.getGameTime() % 40 == 0) data.seatHim(level);
    }

    /** He is there for whoever comes near enough to see him, unless he has lately been beaten. */
    private void seatHim(ServerLevel level) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || level.getGameTime() < returns) return;
        Vec3 seat = seat();
        boolean near = false;
        for (ServerPlayer player : level.players()) near |= Math.hypot(player.getX() - seat.x, player.getZ() - seat.z) < 170;
        BlockPos at = BlockPos.containing(seat);
        if (!near || !level.isLoaded(at) || !level.isPositionEntityTicking(at)) return;
        if (keeper != null && level.getEntity(keeper) instanceof NirvanaBossEntity boss && boss.isAlive()) return;
        NirvanaBossEntity boss = NirvanaBossEntity.TYPE.get().create(level);
        if (boss == null) return;
        // land made before there was a core to it
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) level.setBlock(at.offset(x, -2, z), CORE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        boss.enthrone(seat);
        keeper = boss.getUUID();
        setDirty();
        level.addFreshEntity(boss);
    }

    /** Whether this one is the keeper, and not a copy left behind in a chunk that slept through his replacement. */
    boolean keeps(NirvanaBossEntity boss) {
        return keeper == null || keeper.equals(boss.getUUID());
    }

    void beaten(ServerLevel level) {
        keeper = null;
        returns = level.getGameTime() + GONE;
        mend();
    }
}

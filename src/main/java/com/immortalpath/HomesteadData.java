package com.immortalpath;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Loaded plaques and bells only. Positions are reconstructed as chunks load. */
final class HomesteadData extends BlockEntity {
    private static final Map<ServerLevel, Map<Long, Set<BlockPos>>> INDEX = new WeakHashMap<>();

    HomesteadData(BlockPos pos, BlockState state) {
        super(CourtyardBlocks.MARKER.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) INDEX.computeIfAbsent(server, k -> new HashMap<>())
                .computeIfAbsent(ChunkPos.asLong(worldPosition), k -> new HashSet<>()).add(worldPosition);
    }

    @Override
    public void setRemoved() {
        onChunkUnloaded();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (!(level instanceof ServerLevel server)) return;
        var chunks = INDEX.get(server);
        if (chunks == null) return;
        long key = ChunkPos.asLong(worldPosition);
        var values = chunks.get(key);
        if (values != null && values.remove(worldPosition) && values.isEmpty()) chunks.remove(key);
    }

    static List<BlockPos> near(ServerLevel level, BlockPos at, Block block, int range) {
        var chunks = INDEX.get(level);
        if (chunks == null) return List.of();
        List<BlockPos> nearby = new ArrayList<>();
        for (int x = (at.getX() - range) >> 4; x <= (at.getX() + range) >> 4; x++) {
            for (int z = (at.getZ() - range) >> 4; z <= (at.getZ() + range) >> 4; z++) {
                for (BlockPos pos : chunks.getOrDefault(ChunkPos.asLong(x, z), Set.of())) {
                    if (at.distSqr(pos) <= range * range && level.isLoaded(pos) && level.getBlockState(pos).is(block)) {
                        nearby.add(pos);
                    }
                }
            }
        }
        return nearby;
    }

    static boolean resting(Player player) {
        return Artifact.inside(player) || player.level() instanceof ServerLevel server
                && !near(server, player.blockPosition(), CourtyardBlocks.PLAQUE.get(), 8).isEmpty();
    }
}

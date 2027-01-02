package io.github.brainage04.brainagelib.blocks;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

public final class ConnectedBlocks {
    public enum EnumAdjacency {
        FACES,
        FACES_EDGES,
        FACES_EDGES_CORNERS;

        public boolean includes(final int dx, final int dy, final int dz) {
            if (dx < -1 || dx > 1 || dy < -1 || dy > 1 || dz < -1 || dz > 1) {
                return false;
            }
            final int axes = (dx == 0 ? 0 : 1) + (dy == 0 ? 0 : 1) + (dz == 0 ? 0 : 1);
            if (axes == 0) {
                return false;
            }
            return switch (this) {
                case FACES -> axes == 1;
                case FACES_EDGES -> axes <= 2;
                case FACES_EDGES_CORNERS -> true;
            };
        }
    }

    private ConnectedBlocks() {}

    public static List<BlockPos> find(
            final BlockPos origin,
            final int limit,
            final EnumAdjacency adjacency,
            final Predicate<BlockPos> member) {
        final List<BlockPos> found = new ArrayList<>();
        if (limit <= 0) {
            return found;
        }
        final LongOpenHashSet seen = new LongOpenHashSet();
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(origin.asLong());
        queue.add(origin);
        while (!queue.isEmpty()) {
            final BlockPos current = queue.removeFirst();
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        if (!adjacency.includes(x, y, z)) {
                            continue;
                        }
                        final BlockPos next = current.offset(x, y, z);
                        if (!seen.add(next.asLong()) || !member.test(next)) {
                            continue;
                        }
                        found.add(next);
                        if (found.size() >= limit) {
                            return found;
                        }
                        queue.addLast(next);
                    }
                }
            }
        }
        return found;
    }

    // Server thread only: getChunkNow returns null off-thread (ServerChunkCache.java:176-178).
    public static Predicate<BlockPos> loaded(
            final ServerLevel level, final Predicate<BlockState> state) {
        return new Predicate<>() {
            private @Nullable LevelChunk chunk;

            @Override
            public boolean test(final BlockPos pos) {
                if (level.isOutsideBuildHeight(pos)) {
                    return false;
                }
                final int chunkX = SectionPos.blockToSectionCoord(pos.getX());
                final int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
                if (this.chunk == null
                        || this.chunk.getPos().x() != chunkX
                        || this.chunk.getPos().z() != chunkZ) {
                    this.chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                    if (this.chunk == null) {
                        return false;
                    }
                }
                return state.test(this.chunk.getBlockState(pos));
            }
        };
    }
}

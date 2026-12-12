package io.github.brainage04.brainagelib.drops;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class LeafOwners {
    private static final int REACH = LeavesBlock.DECAY_DISTANCE - 1;

    private static final int WINDOW = 1_200;

    private static final int LIMIT = 65_536;

    private record Fall(UUID feller, long expires) {}

    private static final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Fall>> FELLINGS =
            new HashMap<>();

    private LeafOwners() {}

    public static void felled(
            final ServerPlayer player, final ServerLevel level, final List<BlockPos> logs) {
        if (logs.isEmpty()) {
            return;
        }
        final long expires = level.getGameTime() + WINDOW;
        final UUID feller = player.getUUID();
        final Long2ObjectOpenHashMap<Fall> leaves =
                FELLINGS.computeIfAbsent(level.dimension(), key -> new Long2ObjectOpenHashMap<>());
        final Fall fall = new Fall(feller, expires);
        for (long leaf : leavesOf(level, logs)) {
            leaves.put(leaf, fall);
        }
        if (leaves.size() > LIMIT) {
            prune(leaves, level.getGameTime());
        }
    }

    public static void clear() {
        FELLINGS.clear();
    }

    public static @Nullable ServerPlayer owner(final ServerLevel level, final BlockPos pos) {
        final Long2ObjectOpenHashMap<Fall> leaves = FELLINGS.get(level.dimension());
        if (leaves == null) {
            return null;
        }
        final Fall fall = leaves.get(pos.asLong());
        if (fall == null) {
            return null;
        }
        if (fall.expires() < level.getGameTime()) {
            leaves.remove(pos.asLong());
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(fall.feller());
    }

    private static LongList leavesOf(final ServerLevel level, final List<BlockPos> logs) {
        final LongOpenHashSet seen = new LongOpenHashSet();
        final LongArrayList found = new LongArrayList();
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos log : logs) {
            for (Direction direction : Direction.values()) {
                final BlockPos next = log.relative(direction);
                if (found.size() >= LIMIT) {
                    return found;
                }
                if (leaf(level, next) && seen.add(next.asLong())) {
                    found.add(next.asLong());
                    queue.addLast(next.immutable());
                }
            }
        }
        for (int step = 1; step < REACH && !queue.isEmpty(); step++) {
            for (int left = queue.size(); left > 0; left--) {
                final BlockPos current = queue.removeFirst();
                for (Direction direction : Direction.values()) {
                    final BlockPos next = current.relative(direction);
                    if (!leaf(level, next) || !seen.add(next.asLong())) {
                        continue;
                    }
                    if (found.size() >= LIMIT) {
                        return found;
                    }
                    found.add(next.asLong());
                    queue.addLast(next.immutable());
                }
            }
        }
        return found;
    }

    private static boolean leaf(final ServerLevel level, final BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) {
            return false;
        }
        final BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof LeavesBlock;
    }

    private static void prune(final Long2ObjectOpenHashMap<Fall> leaves, final long now) {
        final LongIterator keys = leaves.keySet().iterator();
        while (keys.hasNext()) {
            if (leaves.get(keys.nextLong()).expires() < now) {
                keys.remove();
            }
        }
    }
}

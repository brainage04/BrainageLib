package io.github.brainage04.brainagelib.drops;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.ticks.LevelTicks;
import org.jetbrains.annotations.Nullable;

// Support-broken blocks schedule a 1-tick destroy (SugarCaneBlock.java:75, LevelTicks:107-119).
public final class SupportTicks {
    private static final int WINDOW = 100;

    private static final int LIMIT = 65_536;

    private record Owner(UUID player, Block type, long expires) {}

    private static final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Owner>> TICKS =
            new HashMap<>();

    private static final ThreadLocal<ArrayDeque<ServerPlayer>> BREAKERS = new ThreadLocal<>();

    private SupportTicks() {}

    public static void enter(final ServerPlayer player) {
        ArrayDeque<ServerPlayer> breakers = BREAKERS.get();
        if (breakers == null) {
            breakers = new ArrayDeque<>();
            BREAKERS.set(breakers);
        }
        breakers.addLast(player);
        DropCapture.begin(player);
    }

    public static void exit() {
        DropCapture.end();
        final ArrayDeque<ServerPlayer> breakers = BREAKERS.get();
        if (breakers == null) {
            return;
        }
        breakers.removeLast();
        if (breakers.isEmpty()) {
            BREAKERS.remove();
        }
    }

    public static void record(final LevelTicks<Block> ticks, final BlockPos pos, final Block type) {
        final ArrayDeque<ServerPlayer> breakers = BREAKERS.get();
        if (breakers == null) {
            return;
        }
        final ServerPlayer player = breakers.getLast();
        if (!(player.level() instanceof ServerLevel level)
                || level.getBlockTicks() != ticks
                || !player.isAlive()
                || player.preventsBlockDrops()) {
            return;
        }
        final BlockState state = level.getBlockState(pos);
        if (!state.is(type) || state.canSurvive(level, pos)) {
            return;
        }
        final Long2ObjectOpenHashMap<Owner> records =
                TICKS.computeIfAbsent(level.dimension(), key -> new Long2ObjectOpenHashMap<>());
        records.put(pos.asLong(), new Owner(player.getUUID(), type, level.getGameTime() + WINDOW));
        if (records.size() > LIMIT) {
            prune(records, level.getGameTime());
        }
    }

    public static @Nullable ServerPlayer owner(
            final ServerLevel level, final BlockPos pos, final Block type) {
        final Long2ObjectOpenHashMap<Owner> records = TICKS.get(level.dimension());
        if (records == null) {
            return null;
        }
        final Owner owner = records.get(pos.asLong());
        if (owner == null || owner.type() != type) {
            return null;
        }
        records.remove(pos.asLong());
        if (owner.expires() < level.getGameTime()) {
            return null;
        }
        final ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner.player());
        return player != null && player.level() == level && player.isAlive() ? player : null;
    }

    public static void clear() {
        TICKS.clear();
    }

    private static void prune(final Long2ObjectOpenHashMap<Owner> records, final long now) {
        final LongIterator keys = records.keySet().iterator();
        while (keys.hasNext()) {
            if (records.get(keys.nextLong()).expires() < now) {
                keys.remove();
            }
        }
    }
}

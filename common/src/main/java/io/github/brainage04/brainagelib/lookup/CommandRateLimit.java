package io.github.brainage04.brainagelib.lookup;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;
import net.minecraft.server.MinecraftServer;

public final class CommandRateLimit {
    private static final long SECOND = 1_000_000_000L;
    private static final long MINUTE = 60 * SECOND;
    private static final long HOUR = 60 * MINUTE;
    private static final int COMMANDS_PER_MINUTE = 20;
    private static final int COMMANDS_PER_HOUR = 400;

    private static final Map<MinecraftServer, Map<String, CommandRateLimit>> INSTANCES =
            new WeakHashMap<>();

    private final LongSupplier clock;
    private final Map<UUID, Deque<Long>> used = new HashMap<>();

    public CommandRateLimit(final LongSupplier clock) {
        this.clock = clock;
    }

    public static CommandRateLimit of(final MinecraftServer server) {
        return allowance(server, "");
    }

    public static CommandRateLimit of(final MinecraftServer server, final String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "A named allowance needs a name; use of(server) for the main one");
        }
        return allowance(server, name);
    }

    private static CommandRateLimit allowance(final MinecraftServer server, final String name) {
        synchronized (INSTANCES) {
            return INSTANCES
                    .computeIfAbsent(server, ignored -> new HashMap<>())
                    .computeIfAbsent(name, ignored -> new CommandRateLimit(System::nanoTime));
        }
    }

    public long refuse(final UUID player) {
        final long now = this.clock.getAsLong();
        final Deque<Long> uses = this.used.computeIfAbsent(player, ignored -> new ArrayDeque<>());
        while (!uses.isEmpty() && now - uses.peekFirst() >= HOUR) {
            uses.removeFirst();
        }
        long wait = 0;
        wait = Math.max(wait, waitFor(uses, 1, SECOND, now));
        wait = Math.max(wait, waitFor(uses, COMMANDS_PER_MINUTE, MINUTE, now));
        wait = Math.max(wait, waitFor(uses, COMMANDS_PER_HOUR, HOUR, now));
        if (wait == 0) {
            uses.addLast(now);
        }
        return wait;
    }

    private static long waitFor(
            final Deque<Long> uses, final int limit, final long window, final long now) {
        if (uses.size() < limit) {
            return 0;
        }
        int skip = uses.size() - limit;
        long blockUntil = 0;
        for (long use : uses) {
            if (skip-- > 0) {
                continue;
            }
            blockUntil = use + window;
            break;
        }
        return Math.max(0, blockUntil - now);
    }

    public static String describe(final long nanos) {
        final long seconds = (nanos + SECOND - 1) / SECOND;
        return seconds == 1 ? "1 second" : seconds + " seconds";
    }

    public void clear() {
        this.used.clear();
    }

    public static void clearAll(final MinecraftServer server) {
        synchronized (INSTANCES) {
            final Map<String, CommandRateLimit> allowances = INSTANCES.get(server);
            if (allowances == null) {
                return;
            }
            for (CommandRateLimit allowance : allowances.values()) {
                allowance.clear();
            }
        }
    }
}

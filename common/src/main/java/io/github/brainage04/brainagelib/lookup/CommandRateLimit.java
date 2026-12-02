package io.github.brainage04.brainagelib.lookup;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;
import net.minecraft.server.MinecraftServer;

/**
 * How often one player may use a command: once a second, 20 a minute, 400 an hour.
 *
 * <p>Server-wide rather than per instance, because a reload must not hand a player a fresh
 * allowance. Only read and written on the server thread.
 */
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

    /** The allowance a mod's main command uses. */
    public static CommandRateLimit of(final MinecraftServer server) {
        return allowance(server, "");
    }

    /**
     * A further allowance for {@code server}, kept apart from {@link #of} and from every other
     * name. A mod that charges one command and also prints a list of candidates gives the list its
     * own name, so the list cannot spend the click its own buttons need and is still bounded.
     *
     * <p>The name is shared by every mod on the server, so prefix it with the mod id: two mods that
     * both pass {@code "listing"} would share one allowance.
     */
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

    /**
     * The time the player must wait before this use, or zero when the use is allowed and counted. A
     * refused use is not counted, so a player who keeps trying is not pushed further out.
     */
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
        // The newest uses sit at the end; the one that has to expire is the limit-th from the end.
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

    /** Forgets every use, for a GameTest whose steps all run within one second. */
    public void clear() {
        this.used.clear();
    }

    /** Clears every allowance for {@code server}, whatever name it was asked for under. */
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

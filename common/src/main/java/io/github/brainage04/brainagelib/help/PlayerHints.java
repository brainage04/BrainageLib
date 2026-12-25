package io.github.brainage04.brainagelib.help;

import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import io.github.brainage04.brainagelib.storage.WorldPlayerStore;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Sends a mod's one-sentence hint to a player once, across worlds and restarts. Seen hints live in
 * the server's config folder, one entry per player UUID. At most one hint per player goes out every
 * few seconds, so two mods never talk at once; hints of the same mod triggered on the same tick
 * share one line.
 */
public final class PlayerHints {
    /** Two hints for one player are at least this many ticks apart. */
    public static final int SPACING_TICKS = 3 * SharedConstants.TICKS_PER_SECOND;

    private static final String FILE_NAME = "brainagelib-hints.json";

    private static final WorldPlayerStore<SeenHints> STORE =
            WorldPlayerStore.builder(FILE_NAME, SeenHints.class, SeenHints::new)
                    .normalizer(SeenHints::normalize)
                    .description("player hints")
                    .build();
    private static final Map<UUID, Deque<PendingHint>> PENDING = new HashMap<>();
    private static final Map<UUID, Integer> NEXT_SEND_TICK = new HashMap<>();
    private static boolean loaded;

    private PlayerHints() {}

    public static synchronized void serverStarted() {
        ensureLoaded();
    }

    public static synchronized void serverStopping() {
        if (loaded) {
            STORE.save();
        }
    }

    public static synchronized void serverStopped() {
        if (loaded) {
            STORE.close();
        }
        loaded = false;
        PENDING.clear();
        NEXT_SEND_TICK.clear();
    }

    /**
     * Queues {@code message}, prefixed with the mod's name, if the player has not seen {@code
     * hintId} from {@code modName} yet. Returns whether it was queued.
     */
    public static synchronized boolean showOnce(
            final ServerPlayer player,
            final String modName,
            final String hintId,
            final Component message) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(message, "message");
        final String mod = requireText(modName, "modName");
        final String key = mod + ":" + requireText(hintId, "hintId");
        ensureLoaded();
        final UUID playerId = player.getUUID();
        if (seen(playerId, key)) {
            return false;
        }
        final Deque<PendingHint> queue =
                PENDING.computeIfAbsent(playerId, ignored -> new ArrayDeque<>());
        for (final PendingHint pending : queue) {
            if (pending.key().equals(key)) {
                return false;
            }
        }
        final int tick = player.level().getServer().getTickCount();
        queue.addLast(new PendingHint(mod, key, message.copy(), tick));
        return true;
    }

    /** Marks {@code hintId} as seen without showing it, such as when the player acted first. */
    public static synchronized void markSeen(
            final ServerPlayer player, final String modName, final String hintId) {
        Objects.requireNonNull(player, "player");
        final String mod = requireText(modName, "modName");
        final String key = mod + ":" + requireText(hintId, "hintId");
        ensureLoaded();
        final UUID playerId = player.getUUID();
        recordSeen(playerId, key);
        final Deque<PendingHint> queue = PENDING.get(playerId);
        if (queue != null) {
            queue.removeIf(pending -> pending.key().equals(key));
            if (queue.isEmpty()) {
                PENDING.remove(playerId);
            }
        }
    }

    public static synchronized void tick(final MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        if (!loaded || PENDING.isEmpty()) {
            return;
        }
        final int now = server.getTickCount();
        final Iterator<Map.Entry<UUID, Deque<PendingHint>>> players = PENDING.entrySet().iterator();
        while (players.hasNext()) {
            final Map.Entry<UUID, Deque<PendingHint>> entry = players.next();
            final UUID playerId = entry.getKey();
            final Integer nextTick = NEXT_SEND_TICK.get(playerId);
            if (nextTick != null && now < nextTick) {
                continue;
            }
            final ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            final Deque<PendingHint> queue = entry.getValue();
            if (player == null) {
                players.remove();
                NEXT_SEND_TICK.remove(playerId);
                continue;
            }
            final PendingHint first = queue.pollFirst();
            if (first == null) {
                players.remove();
                continue;
            }
            final List<String> keys = new ArrayList<>();
            keys.add(first.key());
            Component body = first.message();
            PendingHint candidate = queue.peekFirst();
            while (candidate != null
                    && candidate.modName().equals(first.modName())
                    && candidate.queuedTick() == first.queuedTick()) {
                queue.pollFirst();
                keys.add(candidate.key());
                body = Component.empty().append(body).append(" ").append(candidate.message());
                candidate = queue.peekFirst();
            }
            ModFeedback.create(first.modName()).neutral(player, body);
            recordSeen(playerId, keys);
            NEXT_SEND_TICK.put(playerId, now + SPACING_TICKS);
            if (queue.isEmpty()) {
                players.remove();
            }
        }
        NEXT_SEND_TICK
                .entrySet()
                .removeIf(entry -> now >= entry.getValue() && !PENDING.containsKey(entry.getKey()));
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        STORE.load(IServerPlatform.get().configDirectory().resolve(FILE_NAME));
        loaded = true;
    }

    private static boolean seen(final UUID playerId, final String key) {
        final SeenHints seen = STORE.get(playerId);
        return seen.hints != null && seen.hints.contains(key);
    }

    private static void recordSeen(final UUID playerId, final String key) {
        recordSeen(playerId, List.of(key));
    }

    private static void recordSeen(final UUID playerId, final List<String> keys) {
        final SeenHints seen = STORE.getOrCreate(playerId);
        if (seen.hints == null) {
            seen.hints = new LinkedHashSet<>();
        }
        boolean added = false;
        for (final String key : keys) {
            added |= seen.hints.add(key);
        }
        if (added) {
            STORE.save();
        }
    }

    private static String requireText(final String value, final String name) {
        Objects.requireNonNull(value, name);
        final String normalized = value.strip();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return normalized;
    }

    private record PendingHint(String modName, String key, Component message, int queuedTick) {}

    private static final class SeenHints {
        private Set<String> hints = new LinkedHashSet<>();

        private static void normalize(final SeenHints seen) {
            if (seen.hints == null) {
                seen.hints = new LinkedHashSet<>();
            } else {
                seen.hints.removeIf(Objects::isNull);
            }
        }
    }
}

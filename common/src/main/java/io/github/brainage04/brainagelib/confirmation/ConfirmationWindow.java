package io.github.brainage04.brainagelib.confirmation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * "Run it again to confirm" for one action, measured in server ticks.
 *
 * <p>The first {@link #requestOrConfirm} for a key records a request; a second one while the
 * request is still open confirms and consumes it. A request made at tick {@code r} is open at tick
 * {@code t} when {@code t - r} is at most the window ({@link EnumBoundary#INCLUSIVE}) or below it
 * ({@link EnumBoundary#EXCLUSIVE}); a run after it closed records a new request. Use one instance
 * per action and server, and {@link #clear} it when the server stops. Callers send every message
 * themselves. Instances are thread-safe.
 */
public final class ConfirmationWindow<K> {
    private final long windowTicks;
    private final EnumBoundary boundary;
    private final Map<K, Long> requestedAt = new HashMap<>();

    public ConfirmationWindow(final long windowTicks, final EnumBoundary boundary) {
        if (windowTicks <= 0) {
            throw new IllegalArgumentException("windowTicks must be positive: " + windowTicks);
        }
        this.windowTicks = windowTicks;
        this.boundary = Objects.requireNonNull(boundary, "boundary");
    }

    /**
     * Confirms and consumes an open request for {@code key}, or records a new request at {@code
     * nowTick}.
     */
    public synchronized EnumOutcome requestOrConfirm(final K key, final long nowTick) {
        Objects.requireNonNull(key, "key");
        final Long requested = this.requestedAt.remove(key);
        if (requested != null && this.isOpen(requested, nowTick)) {
            return EnumOutcome.CONFIRMED;
        }
        this.requestedAt.put(key, nowTick);
        return EnumOutcome.REQUESTED;
    }

    /** Drops the request for {@code key}, if any. */
    public synchronized void cancel(final K key) {
        this.requestedAt.remove(key);
    }

    /** Drops every request, for example when the server stops. */
    public synchronized void clear() {
        this.requestedAt.clear();
    }

    /**
     * Drops every request that is closed at {@code nowTick}, passing each key to {@code onExpired}.
     */
    public synchronized void expire(final long nowTick, final Consumer<? super K> onExpired) {
        Objects.requireNonNull(onExpired, "onExpired");
        final Iterator<Map.Entry<K, Long>> iterator = this.requestedAt.entrySet().iterator();
        while (iterator.hasNext()) {
            final Map.Entry<K, Long> entry = iterator.next();
            if (!this.isOpen(entry.getValue(), nowTick)) {
                iterator.remove();
                onExpired.accept(entry.getKey());
            }
        }
    }

    private boolean isOpen(final long requested, final long nowTick) {
        final long elapsed = nowTick - requested;
        return this.boundary == EnumBoundary.INCLUSIVE
                ? elapsed <= this.windowTicks
                : elapsed < this.windowTicks;
    }

    /** Whether a run exactly {@code windowTicks} after the request still confirms. */
    public enum EnumBoundary {
        INCLUSIVE,
        EXCLUSIVE
    }

    public enum EnumOutcome {
        /** A request was recorded; ask the player to run the command again. */
        REQUESTED,
        /** An open request was confirmed and consumed; perform the action. */
        CONFIRMED
    }
}

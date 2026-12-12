package io.github.brainage04.brainagelib.confirmation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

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

    public synchronized EnumOutcome requestOrConfirm(final K key, final long nowTick) {
        Objects.requireNonNull(key, "key");
        final Long requested = this.requestedAt.remove(key);
        if (requested != null && this.isOpen(requested, nowTick)) {
            return EnumOutcome.CONFIRMED;
        }
        this.requestedAt.put(key, nowTick);
        return EnumOutcome.REQUESTED;
    }

    public synchronized void cancel(final K key) {
        this.requestedAt.remove(key);
    }

    public synchronized void clear() {
        this.requestedAt.clear();
    }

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

    public enum EnumBoundary {
        INCLUSIVE,
        EXCLUSIVE
    }

    public enum EnumOutcome {
        REQUESTED,
        CONFIRMED
    }
}

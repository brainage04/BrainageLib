package io.github.brainage04.brainagelib.server;

import org.jetbrains.annotations.Nullable;

/** The one running server of {@link CurrentServer}, generic so that it can be tested alone. */
final class ServerSlot<S> {
    private volatile @Nullable S server;

    @Nullable
    S get() {
        return this.server;
    }

    void start(final S starting) {
        this.server = starting;
    }

    void stop(final S stopped) {
        if (this.server == stopped) {
            this.server = null;
        }
    }
}

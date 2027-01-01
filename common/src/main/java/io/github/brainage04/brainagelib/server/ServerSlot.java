package io.github.brainage04.brainagelib.server;

import org.jetbrains.annotations.Nullable;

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

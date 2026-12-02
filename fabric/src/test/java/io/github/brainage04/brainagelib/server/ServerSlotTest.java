package io.github.brainage04.brainagelib.server;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class ServerSlotTest {
    private final ServerSlot<Object> slot = new ServerSlot<>();
    private final Object first = new Object();
    private final Object second = new Object();

    @Test
    void emptyUntilAServerStarts() {
        assertNull(this.slot.get());
        this.slot.start(this.first);
        assertSame(this.first, this.slot.get());
    }

    @Test
    void theServerThatEndsLeavesTheSlotEmpty() {
        this.slot.start(this.first);
        this.slot.stop(this.first);
        assertNull(this.slot.get());
    }

    @Test
    void anOlderServerEndingLeavesTheNewOneCurrent() {
        this.slot.start(this.first);
        this.slot.start(this.second);
        this.slot.stop(this.first);
        assertSame(this.second, this.slot.get());
        this.slot.stop(this.second);
        assertNull(this.slot.get());
    }
}

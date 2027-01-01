package io.github.brainage04.brainagelib.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CommandRateLimitTest {
    @Test
    void aSecondUseInTheSameSecondIsRefused() {
        final long[] now = {0};
        final CommandRateLimit limit = new CommandRateLimit(() -> now[0]);
        final UUID player = UUID.randomUUID();
        assertEquals(0, limit.refuse(player));
        assertEquals(1_000_000_000L, limit.refuse(player));
        assertEquals(0, limit.refuse(UUID.randomUUID()), "another player has their own allowance");
        now[0] = 1_000_000_000L;
        assertEquals(0, limit.refuse(player));
    }

    @Test
    void theMinuteLimitCountsTwenty() {
        final long[] now = {0};
        final CommandRateLimit limit = new CommandRateLimit(() -> now[0]);
        final UUID player = UUID.randomUUID();
        for (int use = 0; use < 20; use++) {
            assertEquals(0, limit.refuse(player), "use " + use);
            now[0] += 1_000_000_000L;
        }
        assertEquals(40_000_000_000L, limit.refuse(player), "the first use leaves the minute");
        // A refused use is not counted, so trying again does not push the wait further out.
        assertEquals(40_000_000_000L, limit.refuse(player));
    }

    @Test
    void theHourLimitRefusesUseAfterFourHundredUntilTheOldestExpires() {
        final long[] now = {0};
        final CommandRateLimit limit = new CommandRateLimit(() -> now[0]);
        final UUID player = UUID.randomUUID();
        for (int use = 0; use < 400; use++) {
            assertEquals(0, limit.refuse(player), "use " + use);
            now[0] += 4_000_000_000L;
        }
        assertEquals(2_000_000_000_000L, limit.refuse(player), "the hour is full");
        now[0] += 2_000_000_000_000L;
        assertEquals(0, limit.refuse(player), "the oldest use has left the hour");
    }

    @Test
    void theWaitIsDescribedInWholeSeconds() {
        assertEquals("1 second", CommandRateLimit.describe(1));
        assertEquals("1 second", CommandRateLimit.describe(1_000_000_000L));
        assertEquals("2 seconds", CommandRateLimit.describe(1_500_000_000L));
    }

    /** A blank name would silently share the main allowance, so it is refused. */
    @Test
    void aBlankNameIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> CommandRateLimit.of(null, ""));
        assertThrows(IllegalArgumentException.class, () -> CommandRateLimit.of(null, " "));
        assertThrows(IllegalArgumentException.class, () -> CommandRateLimit.of(null, null));
    }

    /**
     * Clearing a server frees every name it was asked for. Each allowance is charged twice first,
     * so a clear that did nothing would leave the use after it refused.
     */
    @Test
    void clearAllFreesEveryNameOfAServer() {
        final CommandRateLimit main = CommandRateLimit.of(null);
        final CommandRateLimit listing = CommandRateLimit.of(null, "listing");
        final UUID player = UUID.randomUUID();
        try {
            assertEquals(0, main.refuse(player));
            assertEquals(0, listing.refuse(player));
            assertTrue(main.refuse(player) > 0, "the main allowance must be charged");
            assertTrue(listing.refuse(player) > 0, "the named allowance must be charged");
            CommandRateLimit.clearAll(null);
            assertEquals(0, main.refuse(player), "the main allowance must be freed");
            assertEquals(0, listing.refuse(player), "the named allowance must be freed");
        } finally {
            CommandRateLimit.clearAll(null);
        }
    }
}

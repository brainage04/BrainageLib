package io.github.brainage04.brainagelib.help;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ServerModHelpRegistryTest {
    @Test
    void unregisterRemovesOnlyTheExactRegisteredEntry() {
        final ServerModHelpEntry entry =
                ServerModHelpEntry.playerOnly(
                        "registry_test_removal",
                        "Removal Mod",
                        "Removal description.",
                        "/removal help");
        ServerModHelpRegistry.register(entry);
        assertTrue(ServerModHelpRegistry.unregister(entry));
        assertFalse(ServerModHelpRegistry.entries().contains(entry));
        assertFalse(ServerModHelpRegistry.unregister(entry));
    }
}

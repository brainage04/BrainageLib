package io.github.brainage04.brainagelib.help;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ServerModHelpRegistryTest {
    @Test
    void aggregatesAndSortsInstalledModHelp() {
        final ServerModHelpEntry zeta =
                new ServerModHelpEntry(
                        "registry_test_zeta",
                        "Zeta Mod",
                        "Zeta description.",
                        "/zeta help",
                        "/zeta config");
        final ServerModHelpEntry alpha =
                ServerModHelpEntry.playerOnly(
                        "registry_test_alpha", "Alpha Mod", "Alpha description.", "/alpha help");
        ServerModHelpRegistry.register(zeta);
        ServerModHelpRegistry.register(alpha);
        final List<ServerModHelpEntry> testEntries =
                ServerModHelpRegistry.entries().stream()
                        .filter(entry -> entry.modId().startsWith("registry_test_"))
                        .toList();
        assertEquals(List.of(alpha, zeta), testEntries);
        final String playerMessage = ServerModHelpRegistry.firstJoinMessage(false).getString();
        assertTrue(playerMessage.contains("Alpha Mod and Zeta Mod"));
        assertTrue(playerMessage.contains("/brainagelib help"));
        assertTrue(
                ServerModHelpRegistry.firstJoinMessage(true)
                        .getString()
                        .contains("/brainagelib config"));
    }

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

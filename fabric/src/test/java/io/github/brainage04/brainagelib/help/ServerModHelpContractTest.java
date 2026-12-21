package io.github.brainage04.brainagelib.help;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ServerModHelpContractTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void duplicateRegistrationIsIdempotentButConflictsDoNotReplaceHelp() {
        final ServerModHelpEntry entry =
                ServerModHelpEntry.playerOnly(
                        "contract_duplicate", "Original", "Description", "/original help");
        final ServerModHelpEntry conflict =
                ServerModHelpEntry.playerOnly(
                        "contract_duplicate", "Replacement", "Description", "/replacement help");
        ServerModHelpRegistry.register(entry);
        try {
            ServerModHelpRegistry.register(entry);
            assertThrows(
                    IllegalStateException.class, () -> ServerModHelpRegistry.register(conflict));
            assertFalse(ServerModHelpRegistry.unregister(conflict));
            assertEquals(1, ServerModHelpRegistry.entries().stream().filter(entry::equals).count());
            assertFalse(ServerModHelpRegistry.entries().contains(conflict));
            assertThrows(
                    UnsupportedOperationException.class,
                    () -> ServerModHelpRegistry.entries().clear());
        } finally {
            ServerModHelpRegistry.unregister(entry);
        }
    }

    @Test
    void firstJoinNoticeShowsConfigOnlyToOperatorsWhenAvailable() {
        final ServerModHelpEntry entry =
                new ServerModHelpEntry(
                        "contract_notice",
                        "Contract Tools",
                        "Description",
                        "/contract help",
                        "/contract config");
        ServerModHelpRegistry.register(entry);
        try {
            final String player = ServerModHelpRegistry.firstJoinMessage(false).getString();
            final String operator = ServerModHelpRegistry.firstJoinMessage(true).getString();
            assertTrue(player.contains("Contract Tools"));
            assertTrue(player.contains("/brainagelib help"));
            assertFalse(player.contains("/brainagelib config"));
            assertTrue(operator.contains("/brainagelib config"));
        } finally {
            ServerModHelpRegistry.unregister(entry);
        }
    }

    @Test
    void entriesNormalizeTextAndRejectUnusableCommandsAndIds() {
        final ServerModHelpEntry entry =
                ServerModHelpEntry.playerOnly(
                        " contract_normalized ", " Tools ", " Description ", " /tools help ");
        assertEquals("contract_normalized", entry.modId());
        assertEquals("Tools", entry.displayName());
        assertEquals("Description", entry.description());
        assertEquals("/tools help", entry.helpCommand());
        assertNull(entry.adminConfigCommand());
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        ServerModHelpEntry.playerOnly(
                                "Invalid ID", "Tools", "Description", "/tools"));
        assertThrows(
                IllegalArgumentException.class,
                () -> ServerModHelpEntry.playerOnly("valid", " ", "Description", "/tools"));
        assertThrows(
                IllegalArgumentException.class,
                () -> ServerModHelpEntry.playerOnly("valid", "Tools", "Description", "tools"));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ServerModHelpEntry("valid", "Tools", "Description", "/tools", "config"));
    }
}

package io.github.brainage04.brainagelib.help;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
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
            assertTrue(player.contains("[Show commands]"));
            assertFalse(player.contains("[Server settings]"));
            assertTrue(operator.contains("[Server settings]"));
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
                () ->
                        new ServerModHelpEntry(
                                "valid", "Tools", "Description", "/tools help", "config"));
    }

    @Test
    void helpAndConfigCommandsMustNameTheirSubcommand() {
        final ServerModHelpEntry valid =
                new ServerModHelpEntry(
                        "vein_miner",
                        "VeinMiner",
                        "Mines connected blocks.",
                        "/veinminer help",
                        "/veinminer config");
        assertEquals("/veinminer help", valid.helpCommand());
        assertEquals("/veinminer config", valid.adminConfigCommand());
        final ServerModHelpEntry descriptionOnly =
                ServerModHelpEntry.descriptionOnly("flooded_end", "FloodedEnd", "Floods the End.");
        assertNull(descriptionOnly.helpCommand());
        assertNull(descriptionOnly.adminConfigCommand());
        assertNull(
                ServerModHelpEntry.playerOnly("plain", "Plain", "Description", null).helpCommand());
        for (String invalid :
                List.of(
                        "/veinminer",
                        "/veinminer help me",
                        "/VeinMiner help",
                        "/vein-miner help",
                        "veinminer help",
                        "/help")) {
            assertThrows(
                    IllegalArgumentException.class,
                    () ->
                            ServerModHelpEntry.playerOnly(
                                    "vein_miner", "VeinMiner", "Description", invalid),
                    invalid);
        }
        for (String invalid :
                List.of(
                        "/veinminer",
                        "/veinminer config now",
                        "/VeinMiner config",
                        "veinminer config")) {
            assertThrows(
                    IllegalArgumentException.class,
                    () ->
                            new ServerModHelpEntry(
                                    "vein_miner",
                                    "VeinMiner",
                                    "Description",
                                    "/veinminer help",
                                    invalid),
                    invalid);
        }
    }

    @Test
    void registeredCommandsMustExistInTheServerCommandTree() {
        final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.register(
                Commands.literal("tools")
                        .then(Commands.literal("help").executes(_ -> 1))
                        .then(Commands.literal("config").executes(_ -> 1)));
        final ServerModHelpEntry valid =
                new ServerModHelpEntry(
                        "tools_mod", "Tools", "Tools.", "/tools help", "/tools config");
        assertDoesNotThrow(
                () -> ServerModHelpRegistry.validateCommands(dispatcher, List.of(valid)));
        final ServerModHelpEntry missingHelp =
                ServerModHelpEntry.playerOnly(
                        "missing_mod", "Missing", "Missing.", "/missing help");
        final IllegalStateException helpError =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                ServerModHelpRegistry.validateCommands(
                                        dispatcher, List.of(missingHelp)));
        assertTrue(
                helpError.getMessage().contains("missing_mod")
                        && helpError.getMessage().contains("/missing"),
                helpError.getMessage());
        final ServerModHelpEntry missingConfig =
                new ServerModHelpEntry(
                        "tools_mod", "Tools", "Tools.", "/tools help", "/other config");
        final IllegalStateException configError =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                ServerModHelpRegistry.validateCommands(
                                        dispatcher, List.of(missingConfig)));
        assertTrue(
                configError.getMessage().contains("tools_mod")
                        && configError.getMessage().contains("/other"),
                configError.getMessage());
        final CommandDispatcher<CommandSourceStack> nonExecutable = new CommandDispatcher<>();
        nonExecutable.register(
                Commands.literal("tools")
                        .then(Commands.literal("help").executes(_ -> 1))
                        .then(Commands.literal("config")));
        final IllegalStateException executableError =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                ServerModHelpRegistry.validateCommands(
                                        nonExecutable, List.of(valid)));
        assertTrue(
                executableError.getMessage().contains("does not execute")
                        && executableError.getMessage().contains("/tools config"),
                executableError.getMessage());
        final CommandDispatcher<CommandSourceStack> redirected = new CommandDispatcher<>();
        redirected.register(
                Commands.literal("tools")
                        .then(Commands.literal("help").executes(_ -> 1))
                        .then(Commands.literal("config").executes(_ -> 1)));
        redirected.register(
                Commands.literal("alias").redirect(redirected.getRoot().getChild("tools")));
        final ServerModHelpEntry alias =
                new ServerModHelpEntry(
                        "alias_mod", "Alias", "Alias.", "/alias help", "/alias config");
        assertDoesNotThrow(
                () -> ServerModHelpRegistry.validateCommands(redirected, List.of(alias)));
    }
}

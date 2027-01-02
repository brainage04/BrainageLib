package io.github.brainage04.brainagelib;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.github.brainage04.brainagelib.command.ConfigCommand;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.help.FirstJoinHelpState;
import io.github.brainage04.brainagelib.help.ServerModHelpEntry;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import io.github.brainage04.brainagelib.server.CurrentServer;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import io.github.brainage04.brainagelib.teleport.SafeTeleport;
import io.github.brainage04.brainagelib.teleport.TeleportTarget;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.server.commands.FunctionCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.GameType;

@SuppressWarnings("UnstableApiUsage")
public final class BrainageLibClientGameTest implements FabricClientGameTest {
    private static final ServerModHelpEntry PLAYER_HELP =
            ServerModHelpEntry.playerOnly(
                    "brainagelib_client_player",
                    "Client Player Tools",
                    "Client player commands.",
                    "/clientplayer help");
    private static final ServerModHelpEntry OPERATOR_CONFIG =
            new ServerModHelpEntry(
                    "brainagelib_client_operator",
                    "Client Operator Tools",
                    "Client operator commands.",
                    "/clientoperator help",
                    "/clientoperator config");

    private static final int STEP_VISIBLE_TICKS = 50;

    @Override
    public void runTest(final ClientGameTestContext context) {
        ServerModHelpRegistry.register(PLAYER_HELP);
        ServerModHelpRegistry.register(OPERATOR_CONFIG);
        try {
            ClientGameTestServers.withDedicatedServer(
                    context,
                    ClientGameTestServers.flatServerProperties(),
                    "BrainageLib client chat behavior",
                    server -> {
                        awaitChat(
                                context,
                                "This server uses",
                                "Client Player Tools",
                                "Client Operator Tools");
                        server.runOnServer(
                                minecraftServer -> {
                                    final var player =
                                            minecraftServer.getPlayerList().getPlayers().getFirst();
                                    FirstJoinHelpState.playerJoined(player, minecraftServer);
                                    FirstJoinHelpState.playerJoined(player, minecraftServer);
                                });
                        // Synchronize a later response before checking that no duplicate notice
                        // arrived.
                        sendCommand(context, "brainagelib help");
                        awaitChat(
                                context,
                                "Client Player Tools: Client player commands. /clientplayer help",
                                "Client Operator Tools: Client operator commands. /clientoperator help");
                        final long notices =
                                chat(context).stream()
                                        .filter(line -> line.contains("This server uses"))
                                        .count();
                        if (notices != 1) {
                            throw new AssertionError(
                                    "Expected exactly one first-join notice, got " + notices);
                        }
                        showStep(
                                context,
                                "brainagelib.help",
                                "One notice, one help list",
                                "The first-join notice names every mod once; /brainagelib help lists them");

                        clearChat(context);
                        sendCommand(context, "brainagelib config");
                        awaitChat(context, "Incorrect argument for command", "config<--[HERE]");
                        if (chat(context).stream()
                                .anyMatch(line -> line.contains("/clientoperator config"))) {
                            throw new AssertionError(
                                    "Non-operator received configuration commands");
                        }
                        showStep(
                                context,
                                "brainagelib.config.denied",
                                "Configuration needs operator",
                                "/brainagelib config is refused for a player without operator permission");

                        server.runOnServer(
                                minecraftServer ->
                                        minecraftServer
                                                .getPlayerList()
                                                .op(
                                                        new NameAndId(
                                                                minecraftServer
                                                                        .getPlayerList()
                                                                        .getPlayers()
                                                                        .getFirst()
                                                                        .getGameProfile())));
                        clearChat(context);
                        sendCommand(context, "brainagelib config");
                        awaitChat(context, "Client Operator Tools: /clientoperator config");
                        if (chat(context).stream()
                                .anyMatch(line -> line.contains("Client Player Tools"))) {
                            throw new AssertionError(
                                    "Player-only entry leaked into configuration listing");
                        }
                        showStep(
                                context,
                                "brainagelib.config",
                                "Operator configuration commands",
                                "/brainagelib config lists only the mods that have configuration commands");

                        clearChat(context);
                        server.runOnServer(
                                minecraftServer -> {
                                    final var player =
                                            minecraftServer.getPlayerList().getPlayers().getFirst();
                                    final var feedback = ModFeedback.create("Client Test");
                                    feedback.neutral(player, "Mode: %s", "safe");
                                    feedback.success(player, "Settings saved");
                                    feedback.error(player, "Settings rejected");
                                });
                        awaitChat(
                                context,
                                "[Client Test] Mode: safe",
                                "[Client Test] Settings saved",
                                "[Client Test] Settings rejected");
                        showStep(
                                context,
                                "brainagelib.feedback",
                                "Consistent feedback",
                                "ModFeedback adds the gray mod-name prefix and colors neutral, success and error messages");

                        clearChat(context);
                        server.runOnServer(
                                minecraftServer -> {
                                    final ServerPlayer player =
                                            minecraftServer.getPlayerList().getPlayers().getFirst();
                                    final TeleportTarget target =
                                            TeleportTarget.at(
                                                    player.level(),
                                                    player.position().add(0, 12, 0),
                                                    0,
                                                    0);
                                    final ModFeedback feedback = ModFeedback.create("Client Test");
                                    player.setGameMode(GameType.SURVIVAL);
                                    SafeTeleport.teleport(feedback, player, target, "the cliff");
                                    player.setGameMode(GameType.CREATIVE);
                                    SafeTeleport.teleport(feedback, player, target, "the lookout");
                                });
                        awaitChat(
                                context,
                                "[Client Test] Could not teleport to the cliff because it is above a dangerous drop.",
                                "[Client Test] Teleported to the lookout.");

                        if (!server.computeOnServer(
                                minecraftServer -> CurrentServer.get() == minecraftServer)) {
                            throw new AssertionError("The running dedicated server is not current");
                        }
                    });
            // The test's dedicated server runs in this game instance, so its end must clear it.
            context.waitFor(client -> CurrentServer.get() == null);
            theOwnerChangesSettingsWithCheatsOff(context);
        } finally {
            ServerModHelpRegistry.unregister(OPERATOR_CONFIG);
            ServerModHelpRegistry.unregister(PLAYER_HELP);
        }
    }

    private static void theOwnerChangesSettingsWithCheatsOff(final ClientGameTestContext context) {
        final Path path;
        try {
            path = Files.createTempDirectory("brainagelib-owner").resolve("owner.json");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        final AtomicBoolean enabled = new AtomicBoolean();
        final ConfigFile<JsonObject> file =
                ConfigFile.builder(path, new Gson(), JsonObject.class, new JsonObject()).build();
        file.loadOrCreate();
        IServerPlatform.get()
                .onRegisterCommands(
                        (dispatcher, buildContext, selection) ->
                                dispatcher.register(
                                        Commands.literal("ownertest")
                                                .then(
                                                        ConfigCommand.create(
                                                                        ModFeedback.create(
                                                                                "Owner Test"),
                                                                        BrainageLib.MOD_ID,
                                                                        BrainageLibClientGameTest
                                                                                .class,
                                                                        file)
                                                                .toggle(
                                                                        "enabled",
                                                                        enabled::get,
                                                                        enabled::set)
                                                                .node())));
        try (var world =
                context.worldBuilder()
                        .adjustSettings(settings -> settings.setAllowCommands(false))
                        .create()) {
            sendCommand(context, "ownertest config enabled enable");
            awaitChat(context, "[Owner Test] Test Switch is now On.");
            world.getServer()
                    .runOnServer(
                            server -> {
                                final var owner = server.getPlayerList().getPlayers().getFirst();
                                final var source = owner.createCommandSourceStack();
                                if (Commands.hasPermission(
                                                CommandPermissionLevels.LEVEL_GAMEMASTERS)
                                        .test(source)) {
                                    throw new AssertionError("Cheats must be off");
                                }
                                // "execute as" the owner in a command block.
                                if (ConfigCommand.mayChangeSettings(
                                        server.createCommandSourceStack()
                                                .withPermission(LevelBasedPermissionSet.GAMEMASTER)
                                                .withEntity(owner))) {
                                    throw new AssertionError(
                                            "A command block must not act as the owner");
                                }
                                if (ConfigCommand.mayChangeSettings(
                                        FunctionCommand.modifySenderForExecution(source))) {
                                    throw new AssertionError(
                                            "A function must not act as the owner");
                                }
                                try (GameTestPlayer guest =
                                        GameTestPlayer.join(
                                                server.overworld(),
                                                new GameProfile(UUID.randomUUID(), "LanGuest"))) {
                                    if (ConfigCommand.mayChangeSettings(
                                            guest.player().createCommandSourceStack())) {
                                        throw new AssertionError(
                                                "A LAN guest must not change settings");
                                    }
                                }
                            });
        } finally {
            try {
                Files.deleteIfExists(path);
                Files.deleteIfExists(path.getParent());
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    private static void showStep(
            final ClientGameTestContext context,
            final String id,
            final String title,
            final String description) {
        ClientGameTestRecorder.showStep(context, id, title, description);
        context.waitTicks(STEP_VISIBLE_TICKS);
    }

    private static void sendCommand(final ClientGameTestContext context, final String command) {
        context.runOnClient(
                client -> {
                    if (client.getConnection() == null) {
                        throw new AssertionError("Client is not connected");
                    }
                    client.getConnection().sendCommand(command);
                });
    }

    private static void clearChat(final ClientGameTestContext context) {
        context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
    }

    private static void awaitChat(final ClientGameTestContext context, final String... expected) {
        for (int tick = 0; tick < 200; tick++) {
            final List<String> messages = chat(context);
            if (List.of(expected).stream()
                    .allMatch(text -> messages.stream().anyMatch(line -> line.contains(text)))) {
                return;
            }
            context.waitTicks(1);
        }
        throw new AssertionError(
                "Missing chat " + List.of(expected) + "; received " + chat(context));
    }

    private static List<String> chat(final ClientGameTestContext context) {
        return ClientGameTestCommands.chatLines(context);
    }
}

package io.github.brainage04.brainagelib;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.gametest.CapturedCommandOutput;
import io.github.brainage04.brainagelib.gametest.CommandAnswers;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.help.FirstJoinHelpState;
import io.github.brainage04.brainagelib.help.HelpPage;
import io.github.brainage04.brainagelib.help.ServerModHelpEntry;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

public final class BrainageLibGameTests {
    private BrainageLibGameTests() {}

    public static void helpCommandsExecuteAndRestrictConfiguration(final GameTestHelper context) {
        final var server = context.getLevel().getServer();
        final var playerOnly =
                ServerModHelpEntry.playerOnly(
                        "gametest_player", "Alpha Test Tools", "Player tools.", "/alpha help");
        final var configurable =
                new ServerModHelpEntry(
                        "gametest_operator",
                        "Zeta Test Tools",
                        "Operator tools.",
                        "/zeta help",
                        "/zeta config");
        ServerModHelpRegistry.register(configurable);
        ServerModHelpRegistry.register(playerOnly);
        try {
            final var output = new CapturedCommandOutput();
            final var source = output.source(server).withPermission(PermissionSet.NO_PERMISSIONS);
            final var dispatcher = server.getCommands().getDispatcher();
            context.assertValueEqual(
                    dispatcher.execute("brainagelib", source), 1, "Root command result");
            final var rootMessages = output.text();
            context.assertTrue(
                    rootMessages.contains("Alpha Test Tools: Player tools. /alpha help"),
                    "Player help must include description and command");
            context.assertTrue(
                    rootMessages.indexOf("Alpha Test Tools")
                            < rootMessages.indexOf("Zeta Test Tools"),
                    "Help must be sorted by display name");
            output.clear();
            dispatcher.execute("brainagelib help", source);
            context.assertValueEqual(
                    output.text(), rootMessages, "Root and help must produce the same output");
            output.clear();
            try {
                dispatcher.execute("brainagelib config", source);
                context.fail("Non-operators must not execute the config command");
            } catch (CommandSyntaxException expected) {
                context.assertTrue(
                        output.messages().isEmpty(),
                        "Denied config must not leak command listings");
            }
            dispatcher.execute(
                    "brainagelib config", source.withPermission(PermissionSet.ALL_PERMISSIONS));
            context.assertTrue(
                    output.text().contains("Zeta Test Tools: /zeta config"),
                    "Operators must see configuration commands");
            context.assertFalse(
                    output.text().contains("Alpha Test Tools"),
                    "Player-only mods must not appear in config output");
            final var helpPage = new CommandDispatcher<CommandSourceStack>();
            HelpPage.create(ModFeedback.create("Help Tools"), "helppagetest")
                    .line("/helppagetest - show this page")
                    .line("You can have up to %d lines.", 2)
                    .register(helpPage);
            final List<String> page =
                    List.of(
                            "[Help Tools] Player commands:",
                            "/helppagetest - show this page",
                            "You can have up to 2 lines.");
            output.clear();
            context.assertValueEqual(
                    helpPage.execute("helppagetest", source), 1, "Help page root result");
            context.assertValueEqual(
                    output.messageTexts(), page, "The help page must print its heading and lines");
            output.clear();
            context.assertValueEqual(
                    helpPage.execute("helppagetest help", source), 1, "Help page help result");
            context.assertValueEqual(
                    output.messageTexts(), page, "The help child must print the same page");
        } catch (CommandSyntaxException exception) {
            throw new AssertionError("Expected a valid help command", exception);
        } finally {
            ServerModHelpRegistry.unregister(configurable);
            ServerModHelpRegistry.unregister(playerOnly);
        }
        context.succeed();
    }

    public static void feedbackDeliversFormattedMessagesAndResults(final GameTestHelper context) {
        final var output = new CapturedCommandOutput();
        final var source = output.source(context.getLevel().getServer());
        final var feedback = ModFeedback.create("Test Tools");
        context.assertValueEqual(feedback.neutral(source, "Mode: %s", "safe"), 1, "Neutral result");
        context.assertValueEqual(
                feedback.success(source, "Saved %s", false, "settings"), 1, "Success result");
        context.assertValueEqual(
                feedback.failure(source, "Cannot save %s", "settings"), 0, "Failure result");
        context.assertValueEqual(
                output.messages().size(), 3, "Each feedback call must send one message");
        assertFormatted(context, output.messages());
        output.clear();
        context.assertTrue(
                feedback.requirePlayer(source) == null,
                "A console source must not satisfy a player-only command");
        context.assertValueEqual(
                output.messageTexts(),
                List.of("[Test Tools] " + ModFeedback.PLAYERS_ONLY_MESSAGE),
                "The player-only failure states who can run the command");
        try (var player = GameTestPlayer.join(context, "FeedbackTest")) {
            player.clearMessages();
            feedback.neutral(player.player(), "Mode: %s", "safe");
            feedback.success(player.player(), "Saved %s", "settings");
            feedback.error(player.player(), "Cannot save %s", "settings");
            assertFormatted(context, player.messages());
            player.clearMessages();
            context.assertValueEqual(
                    feedback.requirePlayer(player.player().createCommandSourceStack()),
                    player.player(),
                    "A joined player satisfies a player-only command");
            context.assertValueEqual(
                    player.messageTexts().size(),
                    0,
                    "The click sound is a packet, not a chat message");
            context.assertValueEqual(player.clicks(), 1, "A player-only command clicks");
            assertOneClickPerCommand(context, feedback, player);
            CommandAnswers.check(
                    player,
                    Set.of("brainagelib"),
                    List.of("brainagelib", "brainagelib help", "brainagelib config"));
        }
        context.succeed();
    }

    private static void assertOneClickPerCommand(
            final GameTestHelper context,
            final ModFeedback feedback,
            final GameTestPlayer player) {
        final Map<String, Consumer<CommandSourceStack>> answers =
                Map.of(
                        "neutral", source -> feedback.neutral(source, "Mode: safe"),
                        "success", source -> feedback.success(source, "Saved", false),
                        "failure", source -> feedback.failure(source, "Cannot save"),
                        "two lines",
                                source -> {
                                    feedback.failure(source, "Cannot save");
                                    feedback.neutral(source, "Mode: safe");
                                },
                        "player-only",
                                source ->
                                        feedback.success(
                                                feedback.requirePlayer(source), "Saved"));
        answers.forEach(
                (name, answer) -> {
                    player.clearMessages();
                    answer.accept(player.player().createCommandSourceStack());
                    context.assertValueEqual(player.clicks(), 1, "Clicks of " + name);
                });
        final CommandSourceStack source = player.player().createCommandSourceStack();
        try (var other = GameTestPlayer.join(context, "FeedbackOther")) {
            player.clearMessages();
            other.clearMessages();
            feedback.neutral(source.withEntity(other.player()), "Mode: safe");
            context.assertValueEqual(player.clicks(), 1, "The player who typed execute as clicks");
            player.clearMessages();
            feedback.neutral(other.player(), "Mode: safe");
            feedback.success(source, "Saved", true);
            feedback.neutral(context.getLevel().getServer().createCommandSourceStack(), "Safe");
            feedback.neutral(
                    player.player().createCommandSourceStack().withSuppressedOutput(), "Safe");
            context.assertValueEqual(other.clicks(), 0, "Nobody else hears an answer");
            context.assertValueEqual(player.clicks(), 1, "Only the player's own command clicks");
            feedback.notificationSound(other.player());
            context.assertValueEqual(other.clicks(), 1, "A notification has its own sound");
        }
    }

    public static void gameTestPlayerJoinsRunsCommandsAndCleansUp(final GameTestHelper context) {
        final var server = context.getLevel().getServer();
        final var entry =
                ServerModHelpEntry.playerOnly(
                        "gametest_fixture",
                        "Fixture Test Tools",
                        "Fixture tools.",
                        "/fixture help");
        ServerModHelpRegistry.register(entry);
        final GameTestPlayer fixture = GameTestPlayer.join(context, "FixtureTest");
        final ServerPlayer player = fixture.player();
        try {
            context.assertTrue(
                    server.getPlayerList().getPlayer(player.getUUID()) == player,
                    "The player must be on the server's player list");
            context.assertTrue(fixture.channel().isOpen(), "The connection's channel must be open");
            fixture.gameMode(GameType.SPECTATOR);
            context.assertTrue(
                    player.gameMode() == GameType.SPECTATOR,
                    "Game mode changes go through the server");
            fixture.clearMessages();
            fixture.command("brainagelib");
            context.assertTrue(
                    fixture.messageTexts().stream()
                            .anyMatch(
                                    text ->
                                            text.contains(
                                                    "Fixture Test Tools: Fixture tools. /fixture"
                                                            + " help")),
                    "A command run through the chat-command packet must answer the player, got "
                            + fixture.messageTexts());
        } finally {
            fixture.close();
            ServerModHelpRegistry.unregister(entry);
        }
        context.assertTrue(
                server.getPlayerList().getPlayer(player.getUUID()) == null,
                "Closing must remove the player");
        context.assertFalse(fixture.channel().isOpen(), "Closing must close the channel");
        context.assertFalse(
                fixture.connection().isConnected(), "Closing must disconnect the listener");
        fixture.close();
        final ServerPlayer mocked;
        try (GameTestPlayer mock = GameTestPlayer.mock(context)) {
            mocked = mock.player();
            context.assertValueEqual(
                    mocked.getScoreboardName(), "test-mock-player", "A mocked player's name");
            context.assertTrue(
                    mocked.gameMode() == GameType.CREATIVE, "A mocked player starts in creative");
            context.assertTrue(
                    server.getPlayerList().getPlayer(mocked.getUUID()) == mocked,
                    "A mocked player joins the server");
        }
        context.assertTrue(
                server.getPlayerList().getPlayer(mocked.getUUID()) == null,
                "Closing a mocked player must remove it");
        final ServerLevel end = server.getLevel(Level.END);
        context.assertTrue(end != null, "The test server must have an End");
        final ServerPlayer joinedInLevel;
        try (GameTestPlayer inLevel =
                GameTestPlayer.join(end, new GameProfile(UUID.randomUUID(), "LevelJoinTest"))) {
            joinedInLevel = inLevel.player();
            context.assertTrue(
                    joinedInLevel.level() == end, "A player joined in a level must be in it");
            context.assertTrue(
                    server.getPlayerList().getPlayer(joinedInLevel.getUUID()) == joinedInLevel,
                    "A player joined in a level joins the server");
        }
        context.assertTrue(
                server.getPlayerList().getPlayer(joinedInLevel.getUUID()) == null,
                "Closing a player joined in a level must remove it");
        context.succeed();
    }

    public static void firstJoinAcknowledgementSurvivesReload(final GameTestHelper context) {
        final var server = context.getLevel().getServer();
        final var path =
                server.getWorldPath(LevelResource.ROOT).resolve("brainagelib-first-join-help.json");
        final var entry =
                ServerModHelpEntry.playerOnly(
                        "gametest_join", "Join Test Tools", "Join tools.", "/join help");
        final byte[] original;
        try {
            original = Files.exists(path) ? Files.readAllBytes(path) : null;
        } catch (IOException exception) {
            throw new AssertionError("Cannot preserve first-join state", exception);
        }
        ServerModHelpRegistry.register(entry);
        try {
            Files.deleteIfExists(path);
            FirstJoinHelpState.serverStopped();
            FirstJoinHelpState.serverStarted(server);
            try (var fixture = GameTestPlayer.join(context, "JoinTest")) {
                final var player = fixture.player();
                FirstJoinHelpState.playerJoined(player, server);
                context.assertValueEqual(
                        notices(fixture, "Join Test Tools"),
                        1,
                        "First join must send exactly one notice");
                context.assertTrue(
                        Files.readString(path).contains(player.getUUID().toString()),
                        "Acknowledgement must be written immediately");
                FirstJoinHelpState.serverStopping(server);
                FirstJoinHelpState.serverStopped();
                FirstJoinHelpState.serverStarted(server);
                FirstJoinHelpState.playerJoined(player, server);
                context.assertValueEqual(
                        notices(fixture, "Join Test Tools"),
                        1,
                        "Reload must not repeat an acknowledged notice");
                FirstJoinHelpState.serverStopped();
                // A server that fails to start reaches stopping without ever reaching started.
                FirstJoinHelpState.serverStopping(server);
                context.assertTrue(
                        Files.readString(path).contains(player.getUUID().toString()),
                        "A failed start must keep the acknowledged players");
                Files.delete(path);
                FirstJoinHelpState.serverStopped();
                FirstJoinHelpState.serverStarted(server);
                FirstJoinHelpState.playerJoined(player, server);
                context.assertValueEqual(
                        notices(fixture, "Join Test Tools"),
                        2,
                        "A fresh world's state must not retain previous acknowledgements");
            }
        } catch (IOException exception) {
            throw new AssertionError("First-join persistence failed", exception);
        } finally {
            ServerModHelpRegistry.unregister(entry);
            restore(server, path, original);
        }
        context.succeed();
    }

    public static void firstJoinStateFromPreviousVersionLoads(final GameTestHelper context) {
        final var server = context.getLevel().getServer();
        final var path =
                server.getWorldPath(LevelResource.ROOT).resolve("brainagelib-first-join-help.json");
        final var entry =
                ServerModHelpEntry.playerOnly(
                        "gametest_legacy", "Legacy Test Tools", "Legacy tools.", "/legacy help");
        final byte[] original;
        try {
            original = Files.exists(path) ? Files.readAllBytes(path) : null;
        } catch (IOException exception) {
            throw new AssertionError("Cannot preserve first-join state", exception);
        }
        ServerModHelpRegistry.register(entry);
        try {
            FirstJoinHelpState.serverStopped();
            Files.deleteIfExists(path);
            try (var fixture = GameTestPlayer.join(context, "LegacyJoinTest")) {
                final var id = fixture.player().getUUID().toString();
                // Byte for byte what 1.0.1 wrote: pretty-printed, sorted UUIDs, no trailing
                // newline.
                final String previous =
                        "{\n  \"schemaVersion\": 1,\n  \"notifiedPlayers\": [\n    \""
                                + id
                                + "\"\n  ]\n}";
                Files.writeString(path, previous);
                FirstJoinHelpState.serverStarted(server);
                fixture.clearMessages();
                FirstJoinHelpState.playerJoined(fixture.player(), server);
                context.assertValueEqual(
                        notices(fixture, "Legacy Test Tools"),
                        0,
                        "A player acknowledged by the previous version must not be notified again");
                FirstJoinHelpState.serverStopping(server);
                context.assertValueEqual(
                        Files.readString(path),
                        previous,
                        "Saving unchanged state must write the same bytes");
            }
        } catch (IOException exception) {
            throw new AssertionError("First-join persistence failed", exception);
        } finally {
            ServerModHelpRegistry.unregister(entry);
            restore(server, path, original);
        }
        context.succeed();
    }

    public static void unreadableFirstJoinStateIsNotOverwritten(final GameTestHelper context) {
        final var server = context.getLevel().getServer();
        final var path =
                server.getWorldPath(LevelResource.ROOT).resolve("brainagelib-first-join-help.json");
        final var entry =
                ServerModHelpEntry.playerOnly(
                        "gametest_unreadable",
                        "Unreadable Test Tools",
                        "Unreadable tools.",
                        "/unreadable help");
        final byte[] original;
        try {
            original = Files.exists(path) ? Files.readAllBytes(path) : null;
        } catch (IOException exception) {
            throw new AssertionError("Cannot preserve first-join state", exception);
        }
        ServerModHelpRegistry.register(entry);
        try {
            for (String document :
                    List.of(
                            "{\"schemaVersion\": 1, \"notifiedPlayers\": [",
                            "{\"schemaVersion\": 2, \"notifiedPlayers\": []}")) {
                final byte[] bytes = document.getBytes(StandardCharsets.UTF_8);
                Files.write(path, bytes);
                FirstJoinHelpState.serverStopped();
                FirstJoinHelpState.serverStarted(server);
                try (var fixture = GameTestPlayer.join(context, "UnreadableTest")) {
                    FirstJoinHelpState.playerJoined(fixture.player(), server);
                    context.assertValueEqual(
                            notices(fixture, "Unreadable Test Tools"),
                            1,
                            "The notice still applies for the session: " + document);
                }
                FirstJoinHelpState.serverStopping(server);
                FirstJoinHelpState.serverStopped();
                context.assertTrue(
                        Arrays.equals(Files.readAllBytes(path), bytes),
                        "Unreadable state must survive a join and shutdown: " + document);
            }
        } catch (IOException exception) {
            throw new AssertionError("First-join persistence failed", exception);
        } finally {
            ServerModHelpRegistry.unregister(entry);
            restore(server, path, original);
        }
        context.succeed();
    }

    private static int notices(final GameTestPlayer player, final String modName) {
        return (int) player.messageTexts().stream().filter(text -> text.contains(modName)).count();
    }

    private static void restore(
            final net.minecraft.server.MinecraftServer server,
            final java.nio.file.Path path,
            final byte[] original) {
        try {
            if (original == null) {
                Files.deleteIfExists(path);
            } else {
                Files.write(path, original);
            }
        } catch (IOException exception) {
            throw new AssertionError("Cannot restore first-join state", exception);
        } finally {
            FirstJoinHelpState.serverStopped();
            FirstJoinHelpState.serverStarted(server);
        }
    }

    private static void assertFormatted(
            final GameTestHelper context, final List<Component> messages) {
        context.assertValueEqual(messages.size(), 3, "Each feedback call must send one message");
        final String[] text = {
            "[Test Tools] Mode: safe",
            "[Test Tools] Saved settings",
            "[Test Tools] Cannot save settings"
        };
        final int[] colors = {0xFFFF55, 0x55FF55, 0xFF5555};
        for (int index = 0; index < text.length; index++) {
            final Component message = messages.get(index);
            context.assertValueEqual(message.getString(), text[index], "Formatted feedback text");
            final List<Integer> visibleColors = new ArrayList<>();
            message.visit(
                    (style, segment) -> {
                        if (!segment.isEmpty()) {
                            visibleColors.add(style.getColor().getValue());
                        }
                        return Optional.empty();
                    },
                    Style.EMPTY);
            context.assertValueEqual(
                    visibleColors,
                    List.of(0xAAAAAA, colors[index]),
                    "Visible prefix and body colors");
        }
    }
}

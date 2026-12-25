package io.github.brainage04.brainagelib;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.command.ConfigCommand;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.gametest.CapturedCommandOutput;
import io.github.brainage04.brainagelib.gametest.CommandAnswers;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.help.FirstJoinHelpState;
import io.github.brainage04.brainagelib.help.HelpPage;
import io.github.brainage04.brainagelib.help.PlayerHints;
import io.github.brainage04.brainagelib.help.ServerModHelpEntry;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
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
            dispatcher.register(
                    Commands.literal("helppageargument")
                            .then(
                                    Commands.argument("page", IntegerArgumentType.integer())
                                            .requires(
                                                    Commands.hasPermission(
                                                            Commands.LEVEL_GAMEMASTERS))
                                            .executes(_ -> 1))
                            .then(Commands.literal("help").executes(_ -> 1))
                            .then(
                                    Commands.literal("list")
                                            .then(
                                                    Commands.argument(
                                                                    "size",
                                                                    IntegerArgumentType.integer())
                                                            .requires(
                                                                    Commands.hasPermission(
                                                                            Commands
                                                                                    .LEVEL_GAMEMASTERS))
                                                            .executes(_ -> 1))));
            HelpPage.create(ModFeedback.create("Help Tools"), "helppagetest")
                    .command("/helppagetest", "show this page")
                    .command("/helppagetest <page>", "show a page", "Pages count from 1.")
                    .line("You can have up to %d lines.", 2)
                    .operatorCommand("/brainagelib config", "show the settings")
                    .operatorCommand("/helppageargument <page>", "guarded by its argument")
                    .operatorCommand("/helppageargument <list> <size>", "guarded at the end")
                    .operatorCommand("/brainagelib <help|config>", "guarded in part")
                    .operatorCommand("/helppageargument [page]", "guarded and optional")
                    .operatorCommand("/helppageargument <help|number>", "guarded in part")
                    .operatorCommand("/brainagelib help [page]", "for everyone")
                    .register(helpPage);
            final List<String> page =
                    List.of(
                            "[Help Tools] Player commands:",
                            "/helppagetest - show this page",
                            "/helppagetest <page> - show a page",
                            "You can have up to 2 lines.",
                            "Operator commands:",
                            "/brainagelib help [page] - for everyone");
            output.clear();
            context.assertValueEqual(
                    helpPage.execute("helppagetest", source), 1, "Help page root result");
            context.assertValueEqual(
                    output.messageTexts(), page, "The help page must print its heading and lines");
            output.clear();
            helpPage.execute("helppagetest", source.withPermission(PermissionSet.ALL_PERMISSIONS));
            context.assertTrue(
                    output.text().contains("/helppageargument [page] - guarded and optional")
                            && output.text().contains("/brainagelib config - show the settings"),
                    "Operators must see their commands, got " + output.messageTexts());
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
            player.clearMessages();
            feedback.rows(
                    player.player(),
                    AnswerRows.create()
                            .heading("Trades")
                            .links(List.of(AnswerRows.Link.run("Stop", "/trades stop"))));
            context.assertValueEqual(
                    player.messageTexts(),
                    List.of("[Test Tools] Trades", "[Stop]"),
                    "A player gets the rows and the links without a command");
            context.assertValueEqual(player.clicks(), 0, "Rows without a command stay silent");
            assertOneClickPerCommand(context, feedback, player);
            CommandAnswers.check(
                    player,
                    Set.of("brainagelib"),
                    List.of("brainagelib", "brainagelib help", "brainagelib config"));
        }
        context.succeed();
    }

    private static void assertOneClickPerCommand(
            final GameTestHelper context, final ModFeedback feedback, final GameTestPlayer player) {
        final Map<String, Consumer<CommandSourceStack>> answers =
                Map.of(
                        "neutral", source -> feedback.neutral(source, "Mode: safe"),
                        "success", source -> feedback.success(source, "Saved", false),
                        "failure", source -> feedback.failure(source, "Cannot save"),
                        "two lines",
                                source -> {
                                    feedback.failure(source, "Cannot save");
                                    feedback.neutral(source, "Mode: safe");
                                    feedback.withoutPrefix().success(source, "Saved", false);
                                },
                        "player-only",
                                source ->
                                        feedback.success(feedback.requirePlayer(source), "Saved"));
        answers.forEach(
                (name, answer) -> {
                    player.clearMessages();
                    answer.accept(player.player().createCommandSourceStack());
                    context.assertValueEqual(player.clicks(), 1, "Clicks of " + name);
                });
        final CommandSourceStack source = player.player().createCommandSourceStack();
        player.clearMessages();
        player.command("brainagelib");
        player.command("brainagelib");
        context.assertValueEqual(player.clicks(), 2, "The same command clicks again");
        assertLinksFollowTheReader(context, feedback, player);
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
            final var thrown =
                    feedback.exception(player.player().createCommandSourceStack(), "Nothing held");
            context.assertValueEqual(player.clicks(), 2, "An error to throw clicks too");
            context.assertValueEqual(
                    thrown.getRawMessage().getString(), "[Test Tools] Nothing held", "Error text");
            feedback.notificationSound(other.player());
            context.assertValueEqual(other.clicks(), 1, "A notification has its own sound");
        }
    }

    private static void assertLinksFollowTheReader(
            final GameTestHelper context, final ModFeedback feedback, final GameTestPlayer player) {
        final AnswerRows rows =
                AnswerRows.create()
                        .row(AnswerRows.Cell.onOff(Component.literal("Vein Mining"), true))
                        .entry(Component.literal("Ore"), AnswerRows.Link.run("Remove", "/remove"))
                        .links(List.of(AnswerRows.Link.run("Turn off", "/off")));
        final List<String> all =
                List.of("[Test Tools] Vein Mining: On", "- Ore [Remove]", "[Turn off]");
        final CommandSourceStack own = player.player().createCommandSourceStack();
        player.clearMessages();
        feedback.rows(own.withEntity(context.spawn(EntityTypes.PIG, 1, 2, 1)), rows);
        context.assertValueEqual(player.messageTexts(), all, "A player reads the links");
        final var console = new CapturedCommandOutput();
        feedback.rows(
                console.source(context.getLevel().getServer()).withEntity(player.player()), rows);
        context.assertValueEqual(
                console.messageTexts(),
                List.of("[Test Tools] Vein Mining: On", "- Ore"),
                "The console gets no links");
    }

    private static Component enchantment(
            final GameTestHelper context, final ResourceKey<Enchantment> key, final int level) {
        return Enchantment.getFullname(
                context.getLevel()
                        .registryAccess()
                        .lookupOrThrow(Registries.ENCHANTMENT)
                        .getOrThrow(key),
                level);
    }

    private static Component white(final String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    private static final List<Component> LONG_LIST =
            Stream.of(
                            "Protection",
                            "Feather Falling",
                            "Unbreaking",
                            "Sharpness",
                            "Efficiency",
                            "Mending")
                    .<Component>map(Component::literal)
                    .toList();

    /** What a mod could write by hand, which the check has to refuse, beside the shared rows. */
    public static void theAnswerCheckKnowsTheSharedColours(final GameTestHelper context) {
        final Component name = Component.literal("Ore Limit");
        final Component grey = Component.literal("Ore Limit: ").withStyle(ChatFormatting.GRAY);
        final Map<String, Component> wrong =
                new HashMap<>(
                        Map.of(
                                "red On",
                                        grey.copy()
                                                .append(
                                                        AnswerRows.onOff(true)
                                                                .copy()
                                                                .withStyle(ChatFormatting.RED)),
                                "purple value",
                                        grey.copy()
                                                .append(
                                                        Component.literal("128")
                                                                .withStyle(
                                                                        ChatFormatting
                                                                                .LIGHT_PURPLE)),
                                "green row",
                                        Component.translatable("config.brainagelib.limit")
                                                .append(": 128 blocks")
                                                .withStyle(ChatFormatting.GREEN),
                                "grey entry",
                                        Component.literal("- ")
                                                .withStyle(ChatFormatting.GRAY)
                                                .append(
                                                        Component.literal("H")
                                                                .withStyle(ChatFormatting.WHITE))
                                                .append("ome: Base"),
                                "purple entry",
                                        Component.literal("- ")
                                                .withStyle(ChatFormatting.GRAY)
                                                .append(
                                                        Component.literal("Home: ")
                                                                .withStyle(ChatFormatting.WHITE))
                                                .append(
                                                        Component.literal("Base")
                                                                .withStyle(
                                                                        ChatFormatting
                                                                                .LIGHT_PURPLE)),
                                "red row",
                                        Component.translatable("config.brainagelib.limit")
                                                .append(": -1")
                                                .withStyle(ChatFormatting.RED),
                                "aqua row",
                                        Component.literal("Ore Limit: 128")
                                                .withStyle(ChatFormatting.AQUA),
                                "yellow row",
                                        Component.literal("Ore Limit: 128")
                                                .withStyle(ChatFormatting.YELLOW),
                                "yellow state",
                                        Component.literal("Ore Limit is 128.")
                                                .withStyle(ChatFormatting.YELLOW),
                                "second cell",
                                        grey.copy()
                                                .append(
                                                        Component.literal("128   ")
                                                                .withStyle(ChatFormatting.WHITE))
                                                .append(
                                                        Component.literal("Tree Limit: 256")
                                                                .withStyle(
                                                                        ChatFormatting.YELLOW))));
        wrong.put(
                "yellow sentence",
                Component.literal("Nothing changed.").withStyle(ChatFormatting.YELLOW));
        wrong.put("white state", white("Vein Mining is enabled."));
        wrong.put("white Off", white("Vein Mining is now Off."));
        wrong.put("white number", white("Ore Limit is 128."));
        wrong.put("white change", white("Dirt \u2192 Stone"));
        wrong.put(
                "white name", Component.literal("Ore Limit: 128").withStyle(ChatFormatting.WHITE));
        wrong.put(
                "white link",
                Component.literal("- ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(
                                Component.literal("Alex [Accept]")
                                        .withStyle(ChatFormatting.WHITE)));
        wrong.put(
                "white setting with a dot",
                Component.translatableWithFallback("config.brainagelib.distance", "Max. Distance")
                        .append(": 128")
                        .withStyle(ChatFormatting.WHITE));
        wrong.put(
                "sentence in other colours",
                Component.literal("Limit ")
                        .withStyle(ChatFormatting.GREEN)
                        .append(Component.literal("128").withStyle(ChatFormatting.LIGHT_PURPLE)));
        wrong.put(
                "sentence with grey text",
                Component.literal("S")
                        .withStyle(ChatFormatting.GREEN)
                        .append(Component.literal("et the limit").withStyle(ChatFormatting.GRAY)));
        wrong.put(
                "sentence with a coloured action",
                Component.literal("Saved ")
                        .withStyle(ChatFormatting.GREEN)
                        .append(Component.literal("[Undo]").withStyle(ChatFormatting.AQUA)));
        wrong.put(
                "green Off",
                Component.literal("Test Switch is now Off.").withStyle(ChatFormatting.GREEN));
        wrong.put(
                "red On in a sentence",
                Component.literal("Test Switch is On for this session.")
                        .withStyle(ChatFormatting.RED));
        wrong.put("old word", grey.copy().append(white("disabled")));
        wrong.put(
                "setting that is disabled",
                Component.translatable("config.brainagelib.enabled")
                        .append(" is now disabled.")
                        .withStyle(ChatFormatting.GREEN));
        wrong.put(
                "white heading",
                Component.literal("Operator commands:").withStyle(ChatFormatting.WHITE));
        wrong.put(
                "change with a green side",
                Component.literal("Dirt \u2192 ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal("Stone").withStyle(ChatFormatting.GREEN)));
        wrong.forEach(
                (what, line) ->
                        context.assertTrue(
                                !CommandAnswers.unsharedLines(List.of(line)).isEmpty(),
                                "The check must refuse a " + what));
        context.assertValueEqual(
                CommandAnswers.unsharedLines(
                        List.of(
                                Component.literal("Unknown player: Alex")
                                        .withStyle(ChatFormatting.RED),
                                white("Nothing changed."),
                                AnswerRows.nowOnOff(white("Vein Mining"), false)
                                        .withStyle(ChatFormatting.WHITE),
                                Component.literal("Teleported to: Alex")
                                        .withStyle(ChatFormatting.GREEN),
                                Component.literal("Enchanted ")
                                        .append(new ItemStack(Items.NETHER_STAR).getDisplayName())
                                        .withStyle(ChatFormatting.GREEN),
                                Component.literal("Enchanted ")
                                        .append(enchantment(context, Enchantments.KNOCKBACK, 2))
                                        .append(", ")
                                        .append(enchantment(context, Enchantments.LOOTING, 3))
                                        .withStyle(ChatFormatting.GREEN),
                                AnswerRows.nowOnOff(
                                                Component.translatable(
                                                        "config.brainagelib.enabled"),
                                                false)
                                        .withStyle(ChatFormatting.GREEN))),
                List.of(),
                "Sentences with a colon");
        try (var player = GameTestPlayer.join(context, "AnswerColours")) {
            player.clearMessages();
            ModFeedback.create("Test Tools")
                    .rows(
                            player.player().createCommandSourceStack(),
                            AnswerRows.create()
                                    .row(
                                            AnswerRows.Cell.of(name, 128).command("/limit "),
                                            AnswerRows.Cell.onOff(name, false).note("100x"))
                                    .row(AnswerRows.Cell.link(name, "/limit"))
                                    .row(
                                            AnswerRows.Cell.of(
                                                    name,
                                                    AnswerRows.withId(
                                                            Component.literal("Iron Ore"),
                                                            "minecraft:iron_ore")))
                                    .row(
                                            AnswerRows.Cell.of(name, "A limit. Of ores")
                                                    .link("/limit"))
                                    .heading(
                                            Component.translatable("config.brainagelib.limit")
                                                    .append(":"))
                                    .heading("Limits:")
                                    .entry(Component.literal("Ore"))
                                    .entry(
                                            Component.literal("Alex"),
                                            AnswerRows.Link.run("Accept", "/accept Alex"))
                                    .command("/limit <count>", "set it", "Counts blocks.")
                                    .entry(
                                            Component.literal("Home: Base")
                                                    .append(
                                                            Component.literal(" (home:base)")
                                                                    .withStyle(
                                                                            ChatFormatting.GRAY)))
                                    .change(
                                            Component.literal("Home: Base"),
                                            Component.literal("Home: Camp"))
                                    .change(
                                            Component.literal("Thorns III Book for 40 Emeralds"),
                                            Component.literal("Mending Book for 17 Emeralds"))
                                    .names(LONG_LIST)
                                    .text("Pick one.")
                                    .command("/limit [ore] <count>", "set it: at once")
                                    .links(List.of(AnswerRows.Link.run("Reset", "/reset"))));
            context.assertValueEqual(
                    CommandAnswers.unsharedLines(player.messages()),
                    List.of(),
                    "Lines that the check must accept");
            final List<String> lines =
                    player.messageTexts().stream().flatMap(String::lines).toList();
            context.assertTrue(
                    lines.containsAll(
                            List.of(
                                    "Home: Base \u2192 Home: Camp",
                                    "Thorns III Book for 40 Emeralds",
                                    "\u2192 Mending Book for 17 Emeralds",
                                    "Protection, Feather Falling, Unbreaking, Sharpness,",
                                    "Efficiency, Mending")),
                    "Long rows must break where the text does: " + lines);
            player.clearMessages();
            final ModFeedback named = ModFeedback.create("Test Tools");
            named.rows(player.player(), AnswerRows.create().names(LONG_LIST));
            named.rows(
                    player.player(),
                    AnswerRows.create()
                            .change(
                                    Component.literal("Home: Base in the Overworld hills"),
                                    Component.literal("Home: Camp")));
            context.assertValueEqual(
                    player.messageTexts().stream().flatMap(String::lines).toList(),
                    List.of(
                            "[Test Tools] Protection, Feather Falling,",
                            "Unbreaking, Sharpness, Efficiency, Mending",
                            "[Test Tools] Home: Base in the Overworld hills",
                            "\u2192 Home: Camp"),
                    "The first line has less room, because it names the mod");
            context.assertValueEqual(
                    CommandAnswers.unsharedLines(player.messages()),
                    List.of(),
                    "Broken lines that the check must accept");
        }
        context.succeed();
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
        final var configurable =
                new ServerModHelpEntry(
                        "gametest_settings",
                        "Join Settings Tools",
                        "Settings.",
                        "/settings help",
                        "/settings config");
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
                context.assertFalse(
                        ConfigCommand.mayChangeSettings(player.createCommandSourceStack()),
                        "A player without operator permission must not change settings");
                FirstJoinHelpState.playerJoined(player, server);
                context.assertValueEqual(
                        notices(fixture, "Join Test Tools"),
                        1,
                        "First join must send exactly one notice");
                context.assertValueEqual(
                        CommandAnswers.unsharedLines(fixture.messages()),
                        List.of(),
                        "The notice has the colours of every answer");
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
                context.assertTrue(
                        notices(fixture, "[Show commands]") == 1
                                && notices(fixture, "[Server settings]") == 0,
                        "A player gets no link to the settings, got " + fixture.messageTexts());
                ServerModHelpRegistry.register(configurable);
                // The GameTest server gives operators no level of their own.
                server.getPlayerList()
                        .op(
                                player.nameAndId(),
                                Optional.of(LevelBasedPermissionSet.GAMEMASTER),
                                Optional.empty());
                context.assertTrue(
                        ConfigCommand.mayChangeSettings(player.createCommandSourceStack()),
                        "An operator of level 2 must change settings");
                FirstJoinHelpState.playerJoined(player, server);
                context.assertValueEqual(
                        notices(fixture, "Join Test Tools"),
                        2,
                        "A fresh world's state must not retain previous acknowledgements");
                context.assertTrue(
                        notices(fixture, "Join Settings Tools and Join Test Tools.") == 1
                                && notices(fixture, "\n[Show commands] [Server settings]") == 1,
                        "An operator gets the link to the settings, got " + fixture.messageTexts());
                server.getPlayerList().deop(player.nameAndId());
            }
        } catch (IOException exception) {
            throw new AssertionError("First-join persistence failed", exception);
        } finally {
            ServerModHelpRegistry.unregister(entry);
            ServerModHelpRegistry.unregister(configurable);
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

    public static void helpEntriesRequireSubcommandsAndRegisteredCommands(
            final GameTestHelper context) {
        try {
            ServerModHelpEntry.playerOnly("gametest_bad", "Bad Tools", "Bad tools.", "/veinminer");
            context.fail("A bare command must be refused as a help command");
        } catch (IllegalArgumentException expected) {
            context.assertTrue(
                    expected.getMessage().contains("helpCommand"),
                    "The error must name helpCommand: " + expected.getMessage());
        }
        final ServerModHelpEntry valid =
                ServerModHelpEntry.playerOnly(
                        "gametest_valid", "Valid Tools", "Valid tools.", "/gametesthelp help");
        context.assertValueEqual(
                valid.helpCommand(), "/gametesthelp help", "A help subcommand is accepted");
        final ServerModHelpEntry descriptionOnly =
                ServerModHelpEntry.descriptionOnly(
                        "gametest_description", "Description Tools", "Description only.");
        context.assertTrue(
                descriptionOnly.helpCommand() == null,
                "A description-only entry must have no help command");
        final var server = context.getLevel().getServer();
        final var dispatcher = server.getCommands().getDispatcher();
        dispatcher.register(
                Commands.literal("gametesthelp").then(Commands.literal("help").executes(_ -> 1)));
        ServerModHelpRegistry.validateCommands(dispatcher, List.of(valid));
        final ServerModHelpEntry missing =
                ServerModHelpEntry.playerOnly(
                        "gametest_missing",
                        "Missing Tools",
                        "Missing tools.",
                        "/gametestmissing help");
        try {
            ServerModHelpRegistry.validateCommands(dispatcher, List.of(missing));
            context.fail("A help command missing from Brigadier must fail validation");
        } catch (IllegalStateException expected) {
            context.assertTrue(
                    expected.getMessage().contains("gametest_missing")
                            && expected.getMessage().contains("/gametestmissing help"),
                    "The error must name the mod and the missing command: "
                            + expected.getMessage());
        }
        context.succeed();
    }

    public static void configurationPermissionMatchesMayChangeSettings(
            final GameTestHelper context) {
        final var server = context.getLevel().getServer();
        final var dispatcher = server.getCommands().getDispatcher();
        final var output = new CapturedCommandOutput();
        final GameTestPlayer fixture = GameTestPlayer.join(context, "PermissionTest");
        try {
            final var unprivileged =
                    output.source(server).withPermission(PermissionSet.NO_PERMISSIONS);
            context.assertFalse(
                    ConfigCommand.mayChangeSettings(unprivileged),
                    "A source without permission must not change settings");
            assertRefused(context, dispatcher, "brainagelib config", unprivileged);
            final var function = Commands.createCompilationContext(LevelBasedPermissionSet.OWNER);
            context.assertFalse(
                    ConfigCommand.mayChangeSettings(function),
                    "A function compiled at level 4 must not change settings");
            assertRefused(context, dispatcher, "brainagelib config", function);
            final var owner = output.source(server).withPermission(PermissionSet.ALL_PERMISSIONS);
            context.assertTrue(
                    ConfigCommand.mayChangeSettings(owner),
                    "The console with owner permission may change settings");
            final var player = fixture.player();
            context.assertFalse(
                    ConfigCommand.mayChangeSettings(player.createCommandSourceStack()),
                    "A player without operator permission must not change settings");
            assertRefused(
                    context, dispatcher, "brainagelib config", player.createCommandSourceStack());
            server.getPlayerList()
                    .op(
                            player.nameAndId(),
                            Optional.of(LevelBasedPermissionSet.GAMEMASTER),
                            Optional.empty());
            context.assertTrue(
                    ConfigCommand.mayChangeSettings(player.createCommandSourceStack()),
                    "An operator of level 2 must change settings");
            context.assertValueEqual(
                    dispatcher.execute("brainagelib config", player.createCommandSourceStack()),
                    1,
                    "An operator of level 2 may run /brainagelib config");
        } catch (CommandSyntaxException exception) {
            throw new AssertionError(
                    "An operator must be allowed to run /brainagelib config", exception);
        } finally {
            server.getPlayerList().deop(fixture.player().nameAndId());
            fixture.close();
        }
        context.succeed();
    }

    public static void hintsShowOncePerPlayerAcrossWorlds(final GameTestHelper context) {
        final var server = context.getLevel().getServer();
        final Path configFile =
                IServerPlatform.get().configDirectory().resolve("brainagelib-hints.json");
        final Path worldFile =
                server.getWorldPath(LevelResource.ROOT).resolve("brainagelib-hints.json");
        final byte[] original;
        try {
            original = Files.exists(configFile) ? Files.readAllBytes(configFile) : null;
            Files.deleteIfExists(configFile);
        } catch (IOException exception) {
            throw new AssertionError("Cannot preserve hint state", exception);
        }
        PlayerHints.serverStopping();
        PlayerHints.serverStopped();
        PlayerHints.serverStarted();
        final ModFeedback feedback = ModFeedback.create("Hint Tools");
        final GameTestPlayer fixture = GameTestPlayer.join(context, "HintTest");
        try {
            final var player = fixture.player();
            context.assertTrue(
                    feedback.hintOnce(
                            player, "first", Component.literal("Sneak while mining an ore.")),
                    "A new hint must be queued");
            context.assertTrue(
                    hintMessages(fixture).isEmpty(),
                    "A hint must wait for the server tick that sends it");
            PlayerHints.tick(server);
            context.assertValueEqual(
                    hintTexts(fixture),
                    List.of("[Hint Tools] Sneak while mining an ore."),
                    "The hint must arrive once with the mod's name");
            final Component message = hintMessages(fixture).getFirst();
            context.assertValueEqual(
                    message.getStyle().getColor().getValue(),
                    0xAAAAAA,
                    "The mod name prefix must be grey");
            context.assertValueEqual(
                    message.getSiblings().getFirst().getStyle().getColor().getValue(),
                    0xFFFFFF,
                    "The hint body must be white");
            context.assertTrue(
                    Files.readString(configFile).contains(player.getUUID().toString()),
                    "The seen hint must be saved in the config folder");
            context.assertFalse(
                    Files.exists(worldFile), "Hint state must not be stored in the world folder");
            fixture.clearMessages();
            context.assertFalse(
                    feedback.hintOnce(
                            player, "first", Component.literal("Sneak while mining an ore.")),
                    "A hint already seen must not be queued again");
            PlayerHints.tick(server);
            context.assertTrue(
                    hintMessages(fixture).isEmpty(), "A hint already seen must not repeat");
            final ModFeedback other = ModFeedback.create("Other Tools");
            context.assertTrue(
                    feedback.hintOnce(player, "merged-one", Component.literal("Merged one.")),
                    "The first merged hint must be queued");
            context.assertTrue(
                    feedback.hintOnce(player, "merged-two", Component.literal("Merged two.")),
                    "The second merged hint must be queued");
            context.assertTrue(
                    other.hintOnce(player, "other", Component.literal("Other hint.")),
                    "Another mod's hint must be queued");
            PlayerHints.tick(server);
            context.assertTrue(
                    hintMessages(fixture).isEmpty(),
                    "Queued hints must wait behind the first, got " + hintTexts(fixture));
            feedback.markHintSeen(player, "acted");
            context.assertFalse(
                    feedback.hintOnce(player, "acted", Component.literal("Acted hint.")),
                    "A hint marked seen must not be shown");
            context.runAfterDelay(
                    PlayerHints.SPACING_TICKS + 2,
                    () -> {
                        try {
                            PlayerHints.tick(server);
                            context.assertValueEqual(
                                    hintTexts(fixture),
                                    List.of("[Hint Tools] Merged one. Merged two."),
                                    "Same-tick hints of one mod must share one line, and another"
                                            + " mod must wait");
                            fixture.clearMessages();
                            context.assertFalse(
                                    feedback.hintOnce(
                                            player, "merged-one", Component.literal("Merged one.")),
                                    "The first merged hint must be marked seen");
                            context.assertFalse(
                                    feedback.hintOnce(
                                            player, "merged-two", Component.literal("Merged two.")),
                                    "Every merged hint must be marked seen");
                            PlayerHints.tick(server);
                            context.assertTrue(
                                    hintMessages(fixture).isEmpty(),
                                    "Another mod must still wait for the spacing");
                            PlayerHints.serverStopping();
                            PlayerHints.serverStopped();
                            PlayerHints.serverStarted();
                            final ModFeedback restarted = ModFeedback.create("Hint Tools");
                            context.assertFalse(
                                    restarted.hintOnce(
                                            player,
                                            "first",
                                            Component.literal("Sneak while mining an ore.")),
                                    "A hint seen before a restart must stay seen");
                            context.assertFalse(
                                    restarted.hintOnce(
                                            player, "merged-one", Component.literal("Merged one.")),
                                    "A merged hint seen before a restart must stay seen");
                            context.assertFalse(
                                    restarted.hintOnce(
                                            player, "merged-two", Component.literal("Merged two.")),
                                    "Every merged hint seen before a restart must stay seen");
                            PlayerHints.tick(server);
                            context.assertTrue(
                                    hintMessages(fixture).isEmpty(),
                                    "A hint must not repeat in another world");
                            context.assertFalse(
                                    Files.exists(worldFile),
                                    "Another world must still keep hint state in the config"
                                            + " folder");
                            context.succeed();
                        } finally {
                            fixture.close();
                            restoreHintState(configFile, original);
                        }
                    });
        } catch (IOException exception) {
            fixture.close();
            restoreHintState(configFile, original);
            throw new AssertionError("Hint state is unreadable", exception);
        } catch (RuntimeException | Error failure) {
            fixture.close();
            restoreHintState(configFile, original);
            throw failure;
        }
    }

    private static List<Component> hintMessages(final GameTestPlayer player) {
        return player.messages().stream()
                .filter(
                        message -> {
                            final String text = message.getString();
                            return text.startsWith("[Hint Tools] ")
                                    || text.startsWith("[Other Tools] ");
                        })
                .toList();
    }

    private static List<String> hintTexts(final GameTestPlayer player) {
        return hintMessages(player).stream().map(Component::getString).toList();
    }

    private static void assertRefused(
            final GameTestHelper context,
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final String command,
            final CommandSourceStack source) {
        try {
            dispatcher.execute(command, source);
            context.fail(command + " must be refused");
        } catch (CommandSyntaxException expected) {
            // Refused.
        }
    }

    private static void restoreHintState(final Path path, final byte[] original) {
        PlayerHints.serverStopping();
        PlayerHints.serverStopped();
        try {
            if (original == null) {
                Files.deleteIfExists(path);
            } else {
                Files.write(path, original);
            }
        } catch (IOException exception) {
            throw new AssertionError("Cannot restore hint state", exception);
        } finally {
            PlayerHints.serverStarted();
        }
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
        final int[] colors = {0xFFFFFF, 0x55FF55, 0xFF5555};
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

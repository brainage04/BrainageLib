package io.github.brainage04.brainagelib.command;

import static net.minecraft.commands.Commands.literal;

import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.FunctionCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class ConfigCommandGameTests {
    private static final String FILE_NAME = "example.json";

    private ConfigCommandGameTests() {}

    public static void anOperatorChangesSettingsAndACommandBlockCannot(
            final GameTestHelper helper) {
        try (Fixture fixture = new Fixture(helper, "ConfigOperator", null)) {
            for (String query : List.of("config", "config status")) {
                fixture.expect(1, query, "Test Switch: Off", "Test Limit: 10");
            }
            fixture.expect(1, "config enabled enable", "Test Switch is now On.");
            fixture.expect(1, "config limit 3", "Test Limit is now 3.");
            final Settings saved = config(fixture.path).value();
            helper.assertTrue(saved.enabled && saved.limit == 3, "The changes must be saved");
            fixture.expect(1, "config enabled", "Test Switch: On");
            fixture.expect(1, "config limit status", "Test Limit: 3");
            fixture.expect(1, "config enabled toggle", "Test Switch is now Off.");
            fixture.expect(1, "config enabled toggle", "Test Switch is now On.");
            fixture.expect(1, "config enabled disable", "Test Switch is now Off.");
            fixture.expectRefused(fixture.operator, "config limit 0");
            try {
                ConfigCommand.create(
                                ModFeedback.create("Example"),
                                BrainageLib.MOD_ID,
                                ConfigCommandGameTests.class,
                                fixture.file)
                        .toggle("unnamed", () -> true, value -> {});
                throw new AssertionError("A setting without a name must not register");
            } catch (IllegalArgumentException expected) {
                helper.assertTrue(
                        expected.getMessage().contains("config.brainagelib.unnamed"),
                        "The error must name the missing key: " + expected.getMessage());
            }

            final BlockPos position = new BlockPos(2, 1, 2);
            helper.setBlock(position, Blocks.COMMAND_BLOCK);
            final CommandSourceStack commandBlock =
                    helper.getBlockEntity(position, CommandBlockEntity.class)
                            .getCommandBlock()
                            .createCommandSourceStack(helper.getLevel(), CommandSource.NULL);
            final ServerPlayer player = fixture.player.player();
            final CommandSourceStack console =
                    helper.getLevel().getServer().createCommandSourceStack();
            final List<CommandSourceStack> refused =
                    List.of(
                            player.createCommandSourceStack()
                                    .withPermission(LevelBasedPermissionSet.MODERATOR),
                            commandBlock,
                            commandBlock.withEntity(player),
                            FunctionCommand.modifySenderForExecution(fixture.operator),
                            FunctionCommand.modifySenderForExecution(console),
                            new CommandSourceStack(
                                    CommandSource.NULL,
                                    Vec3.ZERO,
                                    Vec2.ZERO,
                                    null,
                                    LevelBasedPermissionSet.OWNER,
                                    Component.empty(),
                                    null));
            for (String command :
                    List.of("config", "config reload", "config enabled enable", "config limit 5")) {
                refused.forEach(source -> fixture.expectRefused(source, command));
            }
            helper.assertTrue(
                    !fixture.file.value().enabled && fixture.file.value().limit == 3,
                    "A refused command must change nothing");
            helper.assertTrue(
                    ConfigCommand.mayChangeSettings(console),
                    "The server console may change settings");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        helper.succeed();
    }

    public static void aBrokenConfigUsesTheDefaultsAndIsKept(final GameTestHelper helper) {
        final String broken = "{\"enabled\":\"yes\",\"limit\":3}";
        try (Fixture fixture = new Fixture(helper, "ConfigBroken", broken)) {
            fixture.expect(1, "config", "Test Switch: Off", "Test Limit: 10");
            fixture.expect(
                    0,
                    "config enabled enable",
                    "Test Switch is On for this session, but example.json could not be saved.");
            fixture.expect(
                    0,
                    "config reload",
                    "Could not reload example.json. The current values were kept.",
                    "Reloaded other.json.");
            helper.assertTrue(
                    fixture.file.value().enabled && Files.readString(fixture.path).equals(broken),
                    "The session's value and the broken file must both stay");

            Files.writeString(fixture.path, "{\"limit\":4}");
            fixture.expect(1, "config reload", "Reloaded example.json.", "Reloaded other.json.");
            fixture.expect(1, "config", "Test Switch: Off", "Test Limit: 4");
            Files.delete(fixture.path);
            fixture.expect(
                    1,
                    "config reload",
                    "example.json was missing and has been recreated.",
                    "Reloaded other.json.");
            fixture.expect(1, "config", "Test Switch: Off", "Test Limit: 10");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        helper.succeed();
    }

    public static void anUnwritableConfigIsReported(final GameTestHelper helper) {
        try (Fixture fixture = new Fixture(helper, "ConfigUnwritable", null)) {
            // Nothing can be written below a file, whoever runs the test.
            Files.delete(fixture.path);
            Files.delete(fixture.directory);
            Files.createFile(fixture.directory);
            try {
                fixture.expect(
                        0,
                        "config limit 5",
                        "Test Limit is 5 for this session, but example.json could not be saved.");
                helper.assertTrue(fixture.file.value().limit == 5, "The change must apply anyway");
                fixture.expect(
                        0,
                        "config reload",
                        "Could not reload example.json. The current values were kept.");
                helper.assertTrue(fixture.file.value().limit == 5, "The value must stay");
            } finally {
                Files.delete(fixture.directory);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        helper.succeed();
    }

    private static ConfigFile<Settings> config(final Path path) {
        final ConfigFile<Settings> file =
                ConfigFile.builder(path, new Gson(), Settings.class, new Settings())
                        .decoder(
                                document -> {
                                    final Settings settings =
                                            new Gson().fromJson(document, Settings.class);
                                    settings.enabled =
                                            ConfigFile.readBoolean(document, "enabled", false);
                                    return settings;
                                })
                        .build();
        file.loadOrCreate();
        return file;
    }

    private static final class Settings {
        private boolean enabled;
        private int limit = 10;
    }

    private static final class Fixture implements AutoCloseable {
        private final GameTestHelper helper;
        private final Path directory;
        private final Path path;
        private final ConfigFile<Settings> file;
        private final GameTestPlayer player;
        private final CommandSourceStack operator;
        private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

        private Fixture(final GameTestHelper helper, final String name, final String document)
                throws IOException {
            this.helper = helper;
            this.directory = Files.createTempDirectory("brainagelib-config");
            this.path = this.directory.resolve(FILE_NAME);
            if (document != null) {
                Files.writeString(this.path, document);
            }
            this.file = config(this.path);
            this.player = GameTestPlayer.join(helper, name);
            this.operator =
                    this.player
                            .player()
                            .createCommandSourceStack()
                            .withPermission(LevelBasedPermissionSet.GAMEMASTER);
            this.dispatcher.register(
                    literal("example")
                            .then(
                                    ConfigCommand.create(
                                                    ModFeedback.create("Example"),
                                                    BrainageLib.MOD_ID,
                                                    ConfigCommandGameTests.class,
                                                    this.file)
                                            .toggle(
                                                    "enabled",
                                                    () -> this.file.value().enabled,
                                                    value -> this.file.value().enabled = value)
                                            .wholeNumber(
                                                    "limit",
                                                    1,
                                                    () -> this.file.value().limit,
                                                    value -> this.file.value().limit = value)
                                            .alsoReload(
                                                    "other.json",
                                                    () -> ConfigFile.EnumReloadResult.LOADED)
                                            .node()));
        }

        private void expect(final int result, final String command, final String... answers) {
            this.player.clearMessages();
            try {
                this.helper.assertTrue(
                        this.dispatcher.execute("example " + command, this.operator) == result,
                        "/example " + command + " must return " + result);
            } catch (CommandSyntaxException exception) {
                throw new AssertionError("/example " + command + " failed", exception);
            }
            for (int index = 0; index < answers.length; index++) {
                final String answer = answers[index];
                final String line = index == 0 ? "[Example] " + answer : answer;
                this.helper.assertTrue(
                        this.player.messageTexts().contains(line),
                        "/example "
                                + command
                                + " must answer \""
                                + answer
                                + "\", got "
                                + this.player.messageTexts());
            }
        }

        private void expectRefused(final CommandSourceStack source, final String command) {
            try {
                this.dispatcher.execute("example " + command, source);
            } catch (CommandSyntaxException expected) {
                return;
            }
            throw new AssertionError("/example " + command + " must be refused");
        }

        @Override
        public void close() throws IOException {
            this.player.close();
            Files.deleteIfExists(this.path);
            Files.deleteIfExists(this.directory);
        }
    }
}

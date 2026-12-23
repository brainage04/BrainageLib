package io.github.brainage04.brainagelib.command;

import static net.minecraft.commands.Commands.literal;

import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import io.github.brainage04.brainagelib.storage.JsonFile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.permissions.LevelBasedPermissionSet;

public final class ConfigCommandGameTests {
    private static final String FILE_NAME = "example.json";

    private ConfigCommandGameTests() {}

    public static void anOperatorChangesSettingsAndACommandBlockCannot(
            final GameTestHelper helper) {
        try (Fixture fixture = new Fixture(helper, "ConfigOperator", null)) {
            for (String query : List.of("config", "config status")) {
                fixture.expect(1, query, "enabled: disabled", "limit: 10");
            }
            fixture.expect(1, "config enabled enable", "enabled is now enabled.");
            fixture.expect(1, "config limit 3", "limit is now 3.");
            // A restart reads the same file.
            final Settings saved = config(fixture.path).value();
            helper.assertTrue(saved.enabled && saved.limit == 3, "The changes must be saved");
            fixture.expect(1, "config enabled", "enabled is enabled.");
            fixture.expect(1, "config limit status", "limit is 3.");
            fixture.expect(1, "config enabled toggle", "enabled is now disabled.");
            fixture.expect(1, "config enabled toggle", "enabled is now enabled.");
            fixture.expect(1, "config enabled disable", "enabled is now disabled.");
            fixture.expectRefused(fixture.operator, "config limit 0");

            final CommandSourceStack commandBlock =
                    fixture.operator.withPermission(LevelBasedPermissionSet.GAMEMASTER);
            for (String command :
                    List.of("config", "config reload", "config enabled enable", "config limit 5")) {
                fixture.expectRefused(commandBlock, command);
            }
            helper.assertTrue(
                    !fixture.file.value().enabled && fixture.file.value().limit == 3,
                    "A refused command must change nothing");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        helper.succeed();
    }

    public static void aBrokenConfigUsesTheDefaultsAndIsKept(final GameTestHelper helper) {
        final String broken = "{\"enabled\":\"yes\",\"limit\":3}";
        try (Fixture fixture = new Fixture(helper, "ConfigBroken", broken)) {
            fixture.expect(1, "config", "enabled: disabled", "limit: 10");
            fixture.expect(
                    0,
                    "config enabled enable",
                    "enabled is enabled for this session, but example.json could not be saved.");
            fixture.expect(
                    0,
                    "config reload",
                    "Could not reload example.json. The current values were kept and the file is not saved until a reload succeeds.",
                    "Reloaded other.json.");
            helper.assertTrue(
                    fixture.file.value().enabled && Files.readString(fixture.path).equals(broken),
                    "The session's value and the broken file must both stay");

            Files.writeString(fixture.path, "{\"limit\":4}");
            fixture.expect(1, "config reload", "Reloaded example.json.", "Reloaded other.json.");
            fixture.expect(1, "config", "enabled: disabled", "limit: 4");
            Files.delete(fixture.path);
            fixture.expect(
                    1,
                    "config reload",
                    "example.json was missing and has been recreated.",
                    "Reloaded other.json.");
            fixture.expect(1, "config", "enabled: disabled", "limit: 10");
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
                        "limit is 5 for this session, but example.json could not be saved.");
                helper.assertTrue(fixture.file.value().limit == 5, "The change must apply anyway");
                fixture.expect(
                        0,
                        "config reload",
                        "example.json was missing and could not be recreated. The defaults apply for this session.");
                helper.assertTrue(fixture.file.value().limit == 10, "The defaults must apply");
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
                            .withPermission(LevelBasedPermissionSet.ADMIN);
            this.dispatcher.register(
                    literal("example")
                            .then(
                                    ConfigCommand.create(ModFeedback.create("Example"), this.file)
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
                                                    () -> new JsonFile.ILoadResult.Loaded<>(""))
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
            for (String answer : answers) {
                this.helper.assertTrue(
                        this.player.received("[Example] " + answer),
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

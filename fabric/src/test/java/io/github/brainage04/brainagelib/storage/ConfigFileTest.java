package io.github.brainage04.brainagelib.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigFileTest {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String DEFAULT_DOCUMENT = "{\n  \"version\": 1,\n  \"enabled\": true\n}\n";
    private final Settings defaults = new Settings(1, true);
    @TempDir Path directory;

    private ConfigFile<Settings> file() {
        return ConfigFile.builder(
                        this.directory.resolve("nested/config.json"),
                        GSON,
                        Settings.class,
                        this.defaults)
                .decoder(
                        document -> {
                            final Settings settings = GSON.fromJson(document, Settings.class);
                            if (settings.version != 1) {
                                throw new JsonParseException(
                                        "Unsupported version " + settings.version);
                            }
                            return settings;
                        })
                .description("test configuration")
                .build();
    }

    @Test
    void missingFileIsCreatedFromTheDefaultDocument() throws IOException {
        final ConfigFile<Settings> file = this.file();
        assertInstanceOf(JsonFile.ILoadResult.Missing.class, file.loadOrCreate());
        assertSettings(1, true, file.value());
        assertEquals(
                DEFAULT_DOCUMENT, Files.readString(this.directory.resolve("nested/config.json")));
    }

    @Test
    void loadingReplacesTheValue() throws IOException {
        this.write("{\"version\": 1, \"enabled\": false}");
        final ConfigFile<Settings> file = this.file();
        assertInstanceOf(JsonFile.ILoadResult.Loaded.class, file.loadOrCreate());
        assertSettings(1, false, file.value());
    }

    @Test
    void failedLoadKeepsTheValueAndTheFile() throws IOException {
        this.write("{\"version\": 2, \"enabled\": false}");
        final ConfigFile<Settings> file = this.file();
        assertTrue(file.loadOrCreate().failed());
        assertSettings(1, true, file.value());
        assertFalse(file.save(), "A file that failed to load must not be replaced");
        assertEquals(
                "{\"version\": 2, \"enabled\": false}",
                Files.readString(this.directory.resolve("nested/config.json")));
    }

    @Test
    void reloadReplacesTheValueWithoutCreatingAMissingFile() throws IOException {
        final Path path = this.directory.resolve("nested/config.json");
        final ConfigFile<Settings> file = this.file();
        file.loadOrCreate();
        Files.delete(path);
        assertFalse(file.reload());
        assertFalse(Files.exists(path), "A reload must not recreate a deleted file");
        assertSettings(1, true, file.value());
    }

    @Test
    void saveWritesTheValueAndReloadReadsItBack() throws IOException {
        this.write("{\"version\": 1, \"enabled\": true}");
        final ConfigFile<Settings> file = this.file();
        file.loadOrCreate();
        file.value().enabled = false;
        assertTrue(file.save());
        assertEquals(
                "{\n  \"version\": 1,\n  \"enabled\": false\n}\n",
                Files.readString(this.directory.resolve("nested/config.json")),
                "A saved file ends with a line break");
        assertTrue(file.reload());
        assertSettings(1, false, file.value());
    }

    @Test
    void editingTheValueAfterAMissingLoadKeepsTheDefault() throws IOException {
        final Path path = this.directory.resolve("nested/config.json");
        final ConfigFile<Settings> file = this.file();
        file.loadOrCreate();
        file.value().enabled = false;
        assertTrue(file.save());
        Files.delete(path);
        assertInstanceOf(JsonFile.ILoadResult.Missing.class, file.loadOrCreate());
        assertEquals(DEFAULT_DOCUMENT, Files.readString(path));
        assertSettings(1, true, file.value());
        assertSettings(1, true, this.defaults);
    }

    @Test
    void editingTheValueBeforeTheFirstLoadKeepsTheDefault() throws IOException {
        final ConfigFile<Settings> file = this.file();
        file.value().enabled = false;
        assertInstanceOf(JsonFile.ILoadResult.Missing.class, file.loadOrCreate());
        assertEquals(
                DEFAULT_DOCUMENT, Files.readString(this.directory.resolve("nested/config.json")));
        assertSettings(1, true, this.defaults);
    }

    @Test
    void saveBeforeTheFirstLoadKeepsAnExistingFile() throws IOException {
        this.write("{\"version\":1,\"enabled\":false}");
        final ConfigFile<Settings> file = this.file();
        assertFalse(file.save(), "A file that was never loaded must not be replaced");
        assertEquals(
                "{\"version\":1,\"enabled\":false}",
                Files.readString(this.directory.resolve("nested/config.json")));
        file.loadOrCreate();
        assertTrue(file.save(), "Saving works once the file has loaded");
    }

    private void write(final String document) throws IOException {
        final Path path = this.directory.resolve("nested/config.json");
        Files.createDirectories(path.getParent());
        Files.writeString(path, document);
    }

    private static void assertSettings(
            final int version, final boolean enabled, final Settings settings) {
        assertEquals(version, settings.version);
        assertEquals(enabled, settings.enabled);
    }

    private static final class Settings {
        private int version;
        private boolean enabled;

        private Settings() {}

        private Settings(final int version, final boolean enabled) {
            this.version = version;
            this.enabled = enabled;
        }
    }
}

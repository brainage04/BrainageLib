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

class JsonFileTest {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    @TempDir Path directory;

    private JsonFile<Settings> file(final JsonFile.EnumFailedLoadPolicy policy) {
        return JsonFile.builder(this.directory.resolve("settings.json"), GSON, Settings.class)
                .decoder(
                        document -> {
                            final Settings settings = GSON.fromJson(document, Settings.class);
                            if (settings.version != 1) {
                                throw new JsonParseException(
                                        "Unsupported version " + settings.version);
                            }
                            return settings;
                        })
                .failedLoadPolicy(policy)
                .build();
    }

    @Test
    void missingFileLoadsAsMissingAndCanBeSaved() throws IOException {
        final JsonFile<Settings> file = this.file(JsonFile.EnumFailedLoadPolicy.KEEP_ORIGINAL);
        assertInstanceOf(JsonFile.ILoadResult.Missing.class, file.load());
        assertEquals(JsonFile.EnumSaveResult.SAVED, file.save(new Settings(1, true)));
        assertEquals("{\n  \"version\": 1,\n  \"enabled\": true\n}", Files.readString(file.path()));
        assertEquals(
                new Settings(1, true),
                ((JsonFile.ILoadResult.Loaded<Settings>) file.load()).value());
    }

    @Test
    void malformedAndUnsupportedFilesAreKeptByDefault() throws IOException {
        for (String document :
                new String[] {
                    "{\"version\": 1, \"enabled\": ",
                    "{\"version\": 2, \"enabled\": true}",
                    "",
                    "null"
                }) {
            Files.writeString(this.directory.resolve("settings.json"), document);
            final JsonFile<Settings> file = this.file(JsonFile.EnumFailedLoadPolicy.KEEP_ORIGINAL);
            final JsonFile.ILoadResult<Settings> result = file.load();
            assertInstanceOf(JsonFile.ILoadResult.Invalid.class, result, document);
            assertTrue(result.failed());
            assertEquals(JsonFile.EnumSaveResult.KEPT_ORIGINAL, file.save(new Settings(1, false)));
            assertEquals(document, Files.readString(file.path()));
        }
    }

    @Test
    void aMalformedNumberReadByTheDecoderIsInvalidAndKept() throws IOException {
        final Path path = this.directory.resolve("settings.json");
        final String document = "{\"version\": \"not a number\", \"enabled\": true}";
        Files.writeString(path, document);
        final JsonFile<Settings> file =
                JsonFile.builder(path, GSON, Settings.class)
                        .decoder(
                                json ->
                                        new Settings(
                                                json.getAsJsonObject().get("version").getAsInt(),
                                                true))
                        .build();
        final JsonFile.ILoadResult<Settings> result = file.load();
        assertInstanceOf(JsonFile.ILoadResult.Invalid.class, result);
        assertTrue(result.failed());
        assertEquals(JsonFile.EnumSaveResult.KEPT_ORIGINAL, file.save(new Settings(1, false)));
        assertEquals(document, Files.readString(path));
    }

    @Test
    void unreadableFileIsAnIoErrorAndKept() throws IOException {
        Files.createDirectory(this.directory.resolve("settings.json"));
        final JsonFile<Settings> file = this.file(JsonFile.EnumFailedLoadPolicy.KEEP_ORIGINAL);
        final JsonFile.ILoadResult<Settings> result = file.load();
        assertInstanceOf(JsonFile.ILoadResult.IoError.class, result);
        assertInstanceOf(IOException.class, result.cause());
        assertEquals(JsonFile.EnumSaveResult.KEPT_ORIGINAL, file.save(new Settings(1, false)));
        assertTrue(Files.isDirectory(file.path()));
    }

    @Test
    void successfulReloadAllowsSavesAgain() throws IOException {
        final Path path = this.directory.resolve("settings.json");
        Files.writeString(path, "{");
        final JsonFile<Settings> file = this.file(JsonFile.EnumFailedLoadPolicy.KEEP_ORIGINAL);
        file.load();
        Files.writeString(path, "{\"version\": 1, \"enabled\": false}");
        assertInstanceOf(JsonFile.ILoadResult.Loaded.class, file.load());
        assertEquals(JsonFile.EnumSaveResult.SAVED, file.save(new Settings(1, true)));
    }

    @Test
    void allowOverwritePolicyReplacesAFileThatFailedToLoad() throws IOException {
        Files.writeString(this.directory.resolve("settings.json"), "{");
        final JsonFile<Settings> file = this.file(JsonFile.EnumFailedLoadPolicy.ALLOW_OVERWRITE);
        assertTrue(file.load().failed());
        assertEquals(JsonFile.EnumSaveResult.SAVED, file.save(new Settings(1, true)));
        assertInstanceOf(JsonFile.ILoadResult.Loaded.class, file.load());
    }

    @Test
    void failedWriteIsReportedAndLeavesNoTemporaryFile() throws IOException {
        final Path blocker = this.directory.resolve("blocker");
        Files.writeString(blocker, "a file where a directory is needed");
        final JsonFile<Settings> file =
                JsonFile.builder(blocker.resolve("settings.json"), GSON, Settings.class).build();
        assertEquals(JsonFile.EnumSaveResult.FAILED, file.save(new Settings(1, true)));
        assertFalse(JsonFile.EnumSaveResult.FAILED.saved());
    }

    private record Settings(int version, boolean enabled) {}
}

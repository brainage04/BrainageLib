package io.github.brainage04.brainagelib.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldPlayerStoreTest {
    private static final UUID FIRST = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");
    @TempDir Path directory;

    private static WorldPlayerStore<Preference> store() {
        return WorldPlayerStore.builder(
                        "players.json", Preference.class, () -> new Preference(null, true))
                .description("test player settings")
                .build();
    }

    @Test
    void missingFileIsCreatedEmpty() throws IOException {
        final WorldPlayerStore<Preference> store = store();
        assertInstanceOf(
                JsonFile.ILoadResult.Missing.class,
                store.load(this.directory.resolve("players.json")));
        assertEquals(
                "{\n  \"schemaVersion\": 1,\n  \"players\": {}\n}",
                Files.readString(this.directory.resolve("players.json")));
        assertTrue(store.get(FIRST).enabled());
    }

    @Test
    void fileWrittenByThePreviousFormatLoadsAndSavesUnchanged() throws IOException {
        final Path path = this.directory.resolve("players.json");
        final String previous =
                "{\n  \"schemaVersion\": 1,\n  \"players\": {\n    \""
                        + FIRST
                        + "\": {\n"
                        + "      \"lastKnownName\": \"Alex\",\n"
                        + "      \"enabled\": false\n"
                        + "    }\n"
                        + "  }\n"
                        + "}";
        Files.writeString(path, previous);
        final WorldPlayerStore<Preference> store = store();
        assertInstanceOf(JsonFile.ILoadResult.Loaded.class, store.load(path));
        assertEquals(new Preference("Alex", false), store.get(FIRST));
        assertEquals(JsonFile.EnumSaveResult.SAVED, store.close());
        assertEquals(previous, Files.readString(path));
        assertEquals(
                JsonFile.EnumSaveResult.FAILED,
                store.save(),
                "A closed store has no world left to save to");
    }

    @Test
    void invalidKeysAndNullEntriesAreSkipped() throws IOException {
        final Path path = this.directory.resolve("players.json");
        Files.writeString(
                path,
                "{\"schemaVersion\": 1, \"players\": {\"not-a-uuid\": {\"enabled\": false}, \""
                        + FIRST
                        + "\": null}}");
        final WorldPlayerStore<Preference> store = store();
        assertInstanceOf(JsonFile.ILoadResult.Loaded.class, store.load(path));
        assertEquals(JsonFile.EnumSaveResult.SAVED, store.save());
        assertEquals("{\n  \"schemaVersion\": 1,\n  \"players\": {}\n}", Files.readString(path));
    }

    @Test
    void malformedAndNewerSchemaFilesSurviveChangesAndClose() throws IOException {
        final Path path = this.directory.resolve("players.json");
        for (String document :
                new String[] {
                    "{\"schemaVersion\": 1, \"players\": {",
                    "{\"schemaVersion\": 2, \"players\": {}}",
                    "{\"players\": {}}"
                }) {
            Files.writeString(path, document);
            final WorldPlayerStore<Preference> store = store();
            assertTrue(store.load(path).failed(), document);
            store.put(FIRST, new Preference("Alex", false));
            assertFalse(store.get(FIRST).enabled(), "Changes still apply for the session");
            assertEquals(JsonFile.EnumSaveResult.KEPT_ORIGINAL, store.save());
            assertEquals(JsonFile.EnumSaveResult.KEPT_ORIGINAL, store.close());
            assertEquals(document, Files.readString(path));
        }
    }

    @Test
    void fractionalAndOutOfRangeSchemaVersionsAreInvalidAndKept() throws IOException {
        final Path path = this.directory.resolve("players.json");
        for (String version : List.of("1.5", "4294967297")) {
            final String document = "{\"schemaVersion\": " + version + ", \"players\": {}}";
            Files.writeString(path, document);
            final WorldPlayerStore<Preference> store = store();
            assertTrue(store.load(path).failed(), document);
            store.put(FIRST, new Preference("Alex", false));
            assertEquals(JsonFile.EnumSaveResult.KEPT_ORIGINAL, store.close());
            assertEquals(document, Files.readString(path));
        }
    }

    @Test
    void saveWithoutAWorldFails() {
        assertEquals(JsonFile.EnumSaveResult.FAILED, store().save());
    }

    @Test
    void aNullPlayerCannotPoisonTheNextSave() throws IOException {
        final Path path = this.directory.resolve("players.json");
        final WorldPlayerStore<Preference> store = store();
        store.load(path);
        store.put(FIRST, new Preference("Alex", false));
        assertThrows(NullPointerException.class, () -> store.getOrCreate(null));
        assertEquals(JsonFile.EnumSaveResult.SAVED, store.close());
        store.load(path);
        assertEquals(new Preference("Alex", false), store.get(FIRST));
    }

    @Test
    void getOrCreateStoresDefaults() throws IOException {
        final WorldPlayerStore<MutablePreference> store =
                WorldPlayerStore.builder(
                                "mutable.json", MutablePreference.class, MutablePreference::new)
                        .normalizer(preference -> preference.count = Math.max(0, preference.count))
                        .build();
        final Path path = this.directory.resolve("mutable.json");
        Files.writeString(
                path, "{\"schemaVersion\": 1, \"players\": {\"" + FIRST + "\": {\"count\": -3}}}");
        store.load(path);
        assertEquals(0, store.get(FIRST).count, "The normalizer runs on loaded entries");
        final UUID second = UUID.randomUUID();
        store.getOrCreate(second).count = 5;
        assertEquals(5, store.get(second).count);
    }

    private record Preference(String lastKnownName, boolean enabled) {}

    private static final class MutablePreference {
        private int count;
    }
}

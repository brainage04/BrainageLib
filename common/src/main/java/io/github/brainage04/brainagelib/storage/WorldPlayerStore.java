package io.github.brainage04.brainagelib.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import io.github.brainage04.brainagelib.BrainageLib;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

public final class WorldPlayerStore<P> {
    private final String fileName;
    private final Class<P> preferenceType;
    private final Supplier<P> defaults;
    private final int schemaVersion;
    private final Gson gson;
    private final Consumer<P> normalizer;
    private final JsonFile.EnumFailedLoadPolicy failedLoadPolicy;
    private final String description;
    private final Logger logger;
    private final Map<UUID, P> preferences = new HashMap<>();
    private JsonFile<Document<P>> file;

    private WorldPlayerStore(final Builder<P> builder) {
        this.fileName = builder.fileName;
        this.preferenceType = builder.preferenceType;
        this.defaults = builder.defaults;
        this.schemaVersion = builder.schemaVersion;
        this.gson = builder.gson;
        this.normalizer = builder.normalizer;
        this.failedLoadPolicy = builder.failedLoadPolicy;
        this.description = builder.description != null ? builder.description : this.fileName;
        this.logger = builder.logger;
    }

    public static <P> Builder<P> builder(
            final String fileName, final Class<P> preferenceType, final Supplier<P> defaults) {
        return new Builder<>(fileName, preferenceType, defaults);
    }

    public JsonFile.ILoadResult<?> load(final MinecraftServer server) {
        return this.load(server.getWorldPath(LevelResource.ROOT).resolve(this.fileName));
    }

    public synchronized JsonFile.ILoadResult<?> load(final Path path) {
        this.preferences.clear();
        this.file =
                JsonFile.builder(path, this.gson, this.documentType())
                        .decoder(this::decode)
                        .failedLoadPolicy(this.failedLoadPolicy)
                        .description(this.description)
                        .logger(this.logger)
                        .build();
        final JsonFile.ILoadResult<Document<P>> result = this.file.load();
        switch (result) {
            case JsonFile.ILoadResult.Missing<Document<P>> missing -> this.save();
            case JsonFile.ILoadResult.Loaded<Document<P>> loaded ->
                    loaded.value()
                            .players()
                            .forEach(
                                    (key, preference) -> {
                                        final UUID id = parseUuid(key);
                                        if (id == null) {
                                            this.logger.warn(
                                                    "Ignoring invalid player UUID in {}: {}",
                                                    path,
                                                    key);
                                        } else if (preference != null) {
                                            this.normalizer.accept(preference);
                                            this.preferences.put(id, preference);
                                        }
                                    });
            default -> {}
        }
        return result;
    }

    public synchronized P get(final UUID id) {
        final P preference = this.preferences.get(id);
        return preference != null ? preference : this.defaults.get();
    }

    public synchronized P getOrCreate(final UUID id) {
        return this.preferences.computeIfAbsent(
                Objects.requireNonNull(id, "id"), ignored -> this.defaults.get());
    }

    public synchronized void put(final UUID id, final P preference) {
        this.preferences.put(
                Objects.requireNonNull(id, "id"), Objects.requireNonNull(preference, "preference"));
    }

    public synchronized JsonFile.EnumSaveResult save() {
        if (this.file == null) {
            return JsonFile.EnumSaveResult.FAILED;
        }
        final Map<String, P> players = new HashMap<>();
        this.preferences.forEach((id, preference) -> players.put(id.toString(), preference));
        return this.file.save(new Document<>(this.schemaVersion, players));
    }

    public synchronized JsonFile.EnumSaveResult close() {
        final JsonFile.EnumSaveResult result = this.save();
        this.preferences.clear();
        this.file = null;
        return result;
    }

    private Document<P> decode(final JsonElement element) {
        if (!(element instanceof JsonObject object)) {
            throw new JsonParseException("Expected a JSON object");
        }
        final JsonElement version = object.get("schemaVersion");
        if (version == null
                || !version.isJsonPrimitive()
                || !version.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException(
                    "Unsupported schemaVersion " + version + "; expected " + this.schemaVersion);
        }
        final int schemaVersion;
        try {
            schemaVersion =
                    new BigDecimal(version.getAsJsonPrimitive().getAsString()).intValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new JsonParseException(
                    "Unsupported schemaVersion " + version + "; expected " + this.schemaVersion,
                    exception);
        }
        if (schemaVersion != this.schemaVersion) {
            throw new JsonParseException(
                    "Unsupported schemaVersion " + version + "; expected " + this.schemaVersion);
        }
        final Document<P> document = this.gson.fromJson(object, this.documentType());
        if (document.players() == null) {
            throw new JsonParseException("Missing players");
        }
        return document;
    }

    @SuppressWarnings("unchecked")
    private TypeToken<Document<P>> documentType() {
        return (TypeToken<Document<P>>)
                TypeToken.getParameterized(Document.class, this.preferenceType);
    }

    private static UUID parseUuid(final String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private record Document<P>(int schemaVersion, Map<String, P> players) {}

    public static final class Builder<P> {
        private final String fileName;
        private final Class<P> preferenceType;
        private final Supplier<P> defaults;
        private int schemaVersion = 1;
        private Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        private Consumer<P> normalizer = preference -> {};
        private JsonFile.EnumFailedLoadPolicy failedLoadPolicy =
                JsonFile.EnumFailedLoadPolicy.KEEP_ORIGINAL;
        private String description;
        private Logger logger = BrainageLib.LOGGER;

        private Builder(
                final String fileName, final Class<P> preferenceType, final Supplier<P> defaults) {
            this.fileName = Objects.requireNonNull(fileName, "fileName");
            this.preferenceType = Objects.requireNonNull(preferenceType, "preferenceType");
            this.defaults = Objects.requireNonNull(defaults, "defaults");
        }

        public Builder<P> schemaVersion(final int schemaVersion) {
            this.schemaVersion = schemaVersion;
            return this;
        }

        public Builder<P> gson(final Gson gson) {
            this.gson = Objects.requireNonNull(gson, "gson");
            return this;
        }

        public Builder<P> normalizer(final Consumer<P> normalizer) {
            this.normalizer = Objects.requireNonNull(normalizer, "normalizer");
            return this;
        }

        public Builder<P> failedLoadPolicy(final JsonFile.EnumFailedLoadPolicy failedLoadPolicy) {
            this.failedLoadPolicy = Objects.requireNonNull(failedLoadPolicy, "failedLoadPolicy");
            return this;
        }

        public Builder<P> description(final String description) {
            this.description = Objects.requireNonNull(description, "description");
            return this;
        }

        public Builder<P> logger(final Logger logger) {
            this.logger = Objects.requireNonNull(logger, "logger");
            return this;
        }

        public WorldPlayerStore<P> build() {
            return new WorldPlayerStore<>(this);
        }
    }
}

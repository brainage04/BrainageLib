package io.github.brainage04.brainagelib.storage;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import io.github.brainage04.brainagelib.BrainageLib;
import java.nio.file.Path;
import java.util.Objects;
import org.slf4j.Logger;

public final class ConfigFile<T> {
    private final JsonFile<T> file;
    private final Gson gson;
    private final Class<T> type;
    private final T defaultValue;
    private final Logger logger;
    private T value;

    private ConfigFile(final Builder<T> builder) {
        final JsonFile.Builder<T> fileBuilder =
                JsonFile.builder(builder.path, builder.gson, builder.type);
        if (builder.decoder != null) {
            fileBuilder.decoder(builder.decoder);
        }
        if (builder.description != null) {
            fileBuilder.description(builder.description);
        }
        this.file = fileBuilder.logger(builder.logger).trailingNewline().build();
        this.gson = builder.gson;
        this.type = builder.type;
        this.defaultValue = builder.defaultValue;
        this.logger = builder.logger;
        this.value = this.copyOfDefault();
    }

    public static <T> Builder<T> builder(
            final Path path, final Gson gson, final Class<T> type, final T defaultValue) {
        return new Builder<>(path, gson, type, defaultValue);
    }

    /**
     * Reads one on/off setting in a decoder. Gson alone reads any text but {@code "true"} as false.
     *
     * @throws JsonParseException if the document is no object or the value is not true or false
     */
    public static boolean readBoolean(
            final JsonElement document, final String key, final boolean fallback) {
        if (!(document instanceof JsonObject object)) {
            throw new JsonParseException("Expected a JSON object");
        }
        final JsonElement value = object.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isBoolean()) {
            throw new JsonParseException(key + " must be true or false");
        }
        return primitive.getAsBoolean();
    }

    public String fileName() {
        return this.file.path().getFileName().toString();
    }

    public synchronized T value() {
        return this.value;
    }

    public synchronized JsonFile.ILoadResult<T> loadOrCreate() {
        final JsonFile.ILoadResult<T> result = this.file.load();
        switch (result) {
            case JsonFile.ILoadResult.Loaded<T>(T loaded) -> this.value = loaded;
            case JsonFile.ILoadResult.Missing<T> missing -> {
                this.value = this.copyOfDefault();
                this.file.save(this.value);
            }
            default -> {}
        }
        return result;
    }

    public synchronized boolean reload() {
        if (this.file.load() instanceof JsonFile.ILoadResult.Loaded<T>(T loaded)) {
            this.value = loaded;
            return true;
        }
        return false;
    }

    /**
     * Reads the file again, or writes the defaults when it is missing. The value in effect stays
     * when the file is broken or the defaults cannot be written.
     */
    public synchronized EnumReloadResult reloadOrCreate() {
        return switch (this.file.load()) {
            case JsonFile.ILoadResult.Loaded<T>(T loaded) -> {
                this.value = loaded;
                yield EnumReloadResult.LOADED;
            }
            case JsonFile.ILoadResult.Missing<T> missing -> {
                final T defaults = this.copyOfDefault();
                if (!this.file.save(defaults).saved()) {
                    yield EnumReloadResult.FAILED;
                }
                this.value = defaults;
                yield EnumReloadResult.RECREATED;
            }
            default -> EnumReloadResult.FAILED;
        };
    }

    public synchronized boolean save() {
        if (this.file.lastLoad() == null) {
            this.logger.warn(
                    "Not saving {} because it was never loaded; the file is kept unchanged",
                    this.file.path());
            return false;
        }
        return this.file.save(this.value).saved();
    }

    private T copyOfDefault() {
        return this.gson.fromJson(this.gson.toJsonTree(this.defaultValue, this.type), this.type);
    }

    public enum EnumReloadResult {
        LOADED,
        RECREATED,
        FAILED
    }

    public static final class Builder<T> {
        private final Path path;
        private final Gson gson;
        private final Class<T> type;
        private final T defaultValue;
        private JsonFile.IDecoder<T> decoder;
        private String description;
        private Logger logger = BrainageLib.LOGGER;

        private Builder(
                final Path path, final Gson gson, final Class<T> type, final T defaultValue) {
            this.path = Objects.requireNonNull(path, "path");
            this.gson = Objects.requireNonNull(gson, "gson");
            this.type = Objects.requireNonNull(type, "type");
            this.defaultValue = Objects.requireNonNull(defaultValue, "defaultValue");
        }

        public Builder<T> decoder(final JsonFile.IDecoder<T> decoder) {
            this.decoder = Objects.requireNonNull(decoder, "decoder");
            return this;
        }

        public Builder<T> description(final String description) {
            this.description = Objects.requireNonNull(description, "description");
            return this;
        }

        public Builder<T> logger(final Logger logger) {
            this.logger = Objects.requireNonNull(logger, "logger");
            return this;
        }

        public ConfigFile<T> build() {
            return new ConfigFile<>(this);
        }
    }
}

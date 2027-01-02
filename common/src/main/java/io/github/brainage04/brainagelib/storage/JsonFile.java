package io.github.brainage04.brainagelib.storage;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonIOException;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import io.github.brainage04.brainagelib.BrainageLib;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.slf4j.Logger;

public final class JsonFile<T> {
    private final Path path;
    private final Gson gson;
    private final Type type;
    private final IDecoder<T> decoder;
    private final EnumFailedLoadPolicy failedLoadPolicy;
    private final String description;
    private final Logger logger;
    private final boolean trailingNewline;
    private ILoadResult<T> lastLoad;

    private JsonFile(final Builder<T> builder) {
        this.path = builder.path;
        this.gson = builder.gson;
        this.type = builder.type;
        this.decoder = builder.decoder != null ? builder.decoder : this::decodeWithGson;
        this.failedLoadPolicy = builder.failedLoadPolicy;
        this.description =
                builder.description != null
                        ? builder.description
                        : this.path.getFileName().toString();
        this.logger = builder.logger;
        this.trailingNewline = builder.trailingNewline;
    }

    public static <T> Builder<T> builder(final Path path, final Gson gson, final Class<T> type) {
        return new Builder<>(path, gson, type);
    }

    public static <T> Builder<T> builder(
            final Path path, final Gson gson, final TypeToken<T> type) {
        return new Builder<>(path, gson, Objects.requireNonNull(type, "type").getType());
    }

    public Path path() {
        return this.path;
    }

    public synchronized ILoadResult<T> load() {
        ILoadResult<T> result;
        if (Files.notExists(this.path)) {
            result = new ILoadResult.Missing<>();
        } else {
            try (Reader reader = Files.newBufferedReader(this.path)) {
                final JsonElement document = JsonParser.parseReader(reader);
                if (document.isJsonNull()) {
                    throw new JsonParseException("The document is empty");
                }
                final T value = this.decoder.decode(document);
                if (value == null) {
                    throw new JsonParseException("The document decoded to nothing");
                }
                result = new ILoadResult.Loaded<>(value);
            } catch (IOException exception) {
                result = new ILoadResult.IoError<>(exception);
            } catch (JsonIOException exception) {
                result =
                        new ILoadResult.IoError<>(
                                exception.getCause() instanceof IOException cause
                                        ? cause
                                        : new IOException(exception.getMessage(), exception));
            } catch (JsonParseException exception) {
                result = new ILoadResult.Invalid<>(exception);
            } catch (IllegalStateException
                    | UnsupportedOperationException
                    | NumberFormatException exception) {
                result =
                        new ILoadResult.Invalid<>(
                                new JsonParseException(exception.getMessage(), exception));
            }
        }
        this.lastLoad = result;
        if (result.failed()) {
            this.logger.error(
                    "Failed to load {} from {}; {}: {}",
                    this.description,
                    this.path,
                    this.failedLoadPolicy == EnumFailedLoadPolicy.KEEP_ORIGINAL
                            ? "the file will not be overwritten and changes apply for this session"
                                    + " only"
                            : "it will be replaced by the next save",
                    // As text: a stack trace would bury the reason.
                    String.valueOf(result.cause()));
        }
        return result;
    }

    public synchronized ILoadResult<T> lastLoad() {
        return this.lastLoad;
    }

    private synchronized boolean savesAllowed() {
        return this.failedLoadPolicy == EnumFailedLoadPolicy.ALLOW_OVERWRITE
                || this.lastLoad == null
                || !this.lastLoad.failed();
    }

    public synchronized EnumSaveResult save(final T value) {
        Objects.requireNonNull(value, "value");
        if (!this.savesAllowed()) {
            this.logger.warn(
                    "Not saving {} to {} because it failed to load; the file is kept unchanged",
                    this.description,
                    this.path);
            return EnumSaveResult.KEPT_ORIGINAL;
        }
        try {
            AtomicFiles.writeText(
                    this.path,
                    writer -> {
                        this.gson.toJson(value, this.type, writer);
                        if (this.trailingNewline) {
                            writer.write('\n');
                        }
                    });
            return EnumSaveResult.SAVED;
        } catch (IOException | RuntimeException exception) {
            this.logger.error("Failed to save {} to {}", this.description, this.path, exception);
            return EnumSaveResult.FAILED;
        }
    }

    private T decodeWithGson(final JsonElement document) {
        return this.gson.fromJson(document, this.type);
    }

    public enum EnumFailedLoadPolicy {
        KEEP_ORIGINAL,
        ALLOW_OVERWRITE
    }

    public enum EnumSaveResult {
        SAVED,
        KEPT_ORIGINAL,
        FAILED;

        public boolean saved() {
            return this == SAVED;
        }
    }

    @FunctionalInterface
    public interface IDecoder<T> {
        T decode(JsonElement document) throws JsonParseException;
    }

    public sealed interface ILoadResult<T> {
        default boolean failed() {
            return this instanceof Invalid<T> || this instanceof IoError<T>;
        }

        default Exception cause() {
            return switch (this) {
                case Invalid<T> invalid -> invalid.exception();
                case IoError<T> ioError -> ioError.exception();
                default -> null;
            };
        }

        record Missing<T>() implements ILoadResult<T> {}

        record Loaded<T>(T value) implements ILoadResult<T> {}

        record Invalid<T>(JsonParseException exception) implements ILoadResult<T> {}

        record IoError<T>(IOException exception) implements ILoadResult<T> {}
    }

    public static final class Builder<T> {
        private final Path path;
        private final Gson gson;
        private final Type type;
        private IDecoder<T> decoder;
        private EnumFailedLoadPolicy failedLoadPolicy = EnumFailedLoadPolicy.KEEP_ORIGINAL;
        private String description;
        private Logger logger = BrainageLib.LOGGER;
        private boolean trailingNewline;

        private Builder(final Path path, final Gson gson, final Type type) {
            this.path = Objects.requireNonNull(path, "path");
            this.gson = Objects.requireNonNull(gson, "gson");
            this.type = Objects.requireNonNull(type, "type");
        }

        public Builder<T> decoder(final IDecoder<T> decoder) {
            this.decoder = Objects.requireNonNull(decoder, "decoder");
            return this;
        }

        public Builder<T> failedLoadPolicy(final EnumFailedLoadPolicy failedLoadPolicy) {
            this.failedLoadPolicy = Objects.requireNonNull(failedLoadPolicy, "failedLoadPolicy");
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

        Builder<T> trailingNewline() {
            this.trailingNewline = true;
            return this;
        }

        public JsonFile<T> build() {
            return new JsonFile<>(this);
        }
    }
}

package io.github.brainage04.brainagelib.storage;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;

public final class AtomicFiles {
    private static final String TEMPORARY_SUFFIX = ".tmp";

    private AtomicFiles() {}

    static void write(final Path target, final IOConsumer<? super OutputStream> content)
            throws IOException {
        Objects.requireNonNull(content, "content");
        final Path staged = stagingPath(target);
        final Path directory = staged.getParent();
        if (directory != null) {
            Files.createDirectories(directory);
        }
        try {
            try (OutputStream output = Files.newOutputStream(staged)) {
                content.accept(output);
            }
            replace(staged, target);
        } catch (IOException | RuntimeException exception) {
            deleteAfterFailure(staged, exception);
            throw exception;
        }
    }

    static void writeText(final Path target, final IOConsumer<? super Writer> content)
            throws IOException {
        Objects.requireNonNull(content, "content");
        write(
                target,
                output -> {
                    final Writer writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
                    content.accept(writer);
                    writer.flush();
                });
    }

    public static void writeString(final Path target, final String text) throws IOException {
        Objects.requireNonNull(text, "text");
        writeText(target, writer -> writer.write(text));
    }

    static void replace(final Path staged, final Path target) throws IOException {
        replace(staged, target, Files::move);
    }

    static Path stagingPath(final Path target) {
        final Path fileName = Objects.requireNonNull(target, "target").getFileName();
        if (fileName == null) {
            throw new IllegalArgumentException("target must name a file: " + target);
        }
        return target.resolveSibling(fileName + TEMPORARY_SUFFIX);
    }

    static void replace(final Path staged, final Path target, final IMover mover)
            throws IOException {
        Objects.requireNonNull(staged, "staged");
        Objects.requireNonNull(target, "target");
        try {
            mover.move(
                    staged,
                    target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            mover.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteAfterFailure(final Path staged, final Exception failure) {
        try {
            Files.deleteIfExists(staged);
        } catch (IOException cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

    @FunctionalInterface
    interface IOConsumer<T> {
        void accept(T value) throws IOException;
    }

    @FunctionalInterface
    interface IMover {
        void move(Path source, Path target, StandardCopyOption... options) throws IOException;
    }
}

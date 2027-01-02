package io.github.brainage04.brainagelib.lookup;

import com.mojang.authlib.GameProfileRepository;
import com.mojang.authlib.ProfileLookupCallback;
import com.mojang.authlib.services.ProfileNotFoundException;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.StringUtil;
import org.slf4j.Logger;

public final class NameLookup {
    private static final int SERVER_REQUESTS = 100;

    private static final int REQUESTS_PER_LOOKUP = 3;

    private static final long SERVER_WINDOW = Duration.ofMinutes(2).toNanos();
    private static final long MAX_AGE_SECONDS = 30;

    private static final long MAX_AGE = Duration.ofSeconds(MAX_AGE_SECONDS).toNanos();

    private static final Map<MinecraftServer, NameLookup> INSTANCES = new WeakHashMap<>();

    private static ExecutorService executor;

    public interface IRepository {
        Answer find(String name);
    }

    public enum EnumStatus {
        FOUND,
        NOT_FOUND,
        FAILED,
        TOO_MANY,
        STALE
    }

    public record Answer(EnumStatus status, NameAndId profile) {}

    private final IRepository repository;
    private final Executor worker;
    private final Executor serverThread;
    private final BooleanSupplier onServerThread;
    private final Logger logger;
    private final long[] recent = new long[SERVER_REQUESTS];
    private final LongSupplier clock;
    private int next;

    private int filled;

    public NameLookup(
            final IRepository repository,
            final Executor worker,
            final Executor serverThread,
            final BooleanSupplier onServerThread,
            final Logger logger) {
        this(repository, worker, serverThread, onServerThread, logger, System::nanoTime);
    }

    public NameLookup(
            final IRepository repository,
            final Executor worker,
            final Executor serverThread,
            final BooleanSupplier onServerThread,
            final Logger logger,
            final LongSupplier clock) {
        this.repository = repository;
        this.worker = worker;
        this.serverThread = serverThread;
        this.onServerThread = onServerThread;
        this.logger = logger;
        this.clock = clock;
    }

    public static NameLookup of(
            final MinecraftServer server, final String threadName, final Logger logger) {
        // Created before locking INSTANCES so no pool is built while holding the map lock.
        final ExecutorService worker = lookupThread(threadName);
        synchronized (INSTANCES) {
            return INSTANCES.computeIfAbsent(server, ignored -> forServer(server, worker, logger));
        }
    }

    private static NameLookup forServer(
            final MinecraftServer server, final ExecutorService worker, final Logger logger) {
        // WeakReference avoids retaining collected IntegratedServer keys in INSTANCES.
        final WeakReference<MinecraftServer> reference = new WeakReference<>(server);
        return new NameLookup(
                name -> {
                    final MinecraftServer current = reference.get();
                    return current == null
                            ? new Answer(EnumStatus.FAILED, null)
                            : find(current.services().profileRepository(), name);
                },
                worker,
                runnable -> {
                    final MinecraftServer current = reference.get();
                    if (current == null) {
                        return;
                    }
                    try {
                        current.executeIfPossible(runnable);
                    } catch (RejectedExecutionException stopping) {
                        // Server is shutting down.
                    }
                },
                () -> {
                    final MinecraftServer current = reference.get();
                    return current != null && current.isSameThread();
                },
                logger);
    }

    private static synchronized ExecutorService lookupThread(final String threadName) {
        if (executor == null) {
            executor =
                    Executors.newSingleThreadExecutor(
                            runnable -> {
                                final Thread thread = new Thread(runnable, threadName);
                                thread.setDaemon(true);
                                return thread;
                            });
        }
        return executor;
    }

    public static Answer find(final GameProfileRepository repository, final String name) {
        final Answer[] answer = new Answer[1];
        repository.findProfilesByNames(
                new String[] {name},
                new ProfileLookupCallback() {
                    @Override
                    public void onProfileLookupSucceeded(final String found, final UUID id) {
                        answer[0] = new Answer(EnumStatus.FOUND, new NameAndId(id, found));
                    }

                    @Override
                    public void onProfileLookupFailed(
                            final String failed, final Exception exception) {
                        answer[0] =
                                new Answer(
                                        exception instanceof ProfileNotFoundException
                                                ? EnumStatus.NOT_FOUND
                                                : EnumStatus.FAILED,
                                        null);
                    }
                });
        return answer[0] == null ? new Answer(EnumStatus.FAILED, null) : answer[0];
    }

    public void lookup(final String name, final Consumer<Answer> callback) {
        if (name == null || !StringUtil.isValidPlayerName(name)) {
            callback.accept(new Answer(EnumStatus.NOT_FOUND, null));
            return;
        }
        final long started = this.clock.getAsLong();
        this.worker.execute(
                () -> {
                    Answer answer;
                    if (!this.reserve()) {
                        answer = new Answer(EnumStatus.TOO_MANY, null);
                    } else {
                        try {
                            answer = this.repository.find(name);
                        } catch (Exception | Error exception) {
                            this.logger.warn(
                                    "Could not look up the player name {}", name, exception);
                            answer = new Answer(EnumStatus.FAILED, null);
                        }
                    }
                    final Answer delivered = answer;
                    this.serverThread.execute(
                            () -> {
                                // Stopping server runs inline (MinecraftServer.java:1455,1460).
                                if (!this.onServerThread.getAsBoolean()) {
                                    return;
                                }
                                if (delivered.status() == EnumStatus.FOUND
                                        && this.clock.getAsLong() - started > MAX_AGE) {
                                    callback.accept(
                                            new Answer(EnumStatus.STALE, delivered.profile()));
                                    return;
                                }
                                callback.accept(delivered);
                            });
                });
    }

    public static void install(final MinecraftServer server, final NameLookup lookup) {
        synchronized (INSTANCES) {
            INSTANCES.put(server, lookup);
        }
    }

    public static void reset(final MinecraftServer server) {
        synchronized (INSTANCES) {
            INSTANCES.remove(server);
        }
    }

    private synchronized boolean reserve() {
        final long now = this.clock.getAsLong();
        for (int slot = 0; slot < REQUESTS_PER_LOOKUP; slot++) {
            final int index = (this.next + slot) % this.recent.length;
            if (index >= this.filled) {
                continue;
            }
            if (now - this.recent[index] < SERVER_WINDOW) {
                return false;
            }
        }
        for (int slot = 0; slot < REQUESTS_PER_LOOKUP; slot++) {
            this.recent[this.next] = now;
            this.next = (this.next + 1) % this.recent.length;
        }
        this.filled = Math.min(this.filled + REQUESTS_PER_LOOKUP, this.recent.length);
        return true;
    }
}

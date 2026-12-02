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

/**
 * Asks Mojang for the account behind a name the server has not cached, off the server thread.
 *
 * <p>The server's own lookup cannot be used for this: {@code nameToIdCache().get(name)} asks Mojang
 * on the calling thread for a name it has not cached ({@code CachedUserNameToIdResolver.java:118}),
 * and the HTTP client waits up to 5 s to connect and 5 s to read ({@code
 * MinecraftClient.CONNECT_TIMEOUT_MS}, {@code READ_TIMEOUT_MS} in authlib 10.0.77), so on the
 * server thread one unknown name freezes every player. The repository is the server's own ({@code
 * Services.profileRepository()}), so a proxy and the services host the server was given apply.
 */
public final class NameLookup {
    /**
     * Requests this server may make in {@link #SERVER_WINDOW}: half of Mojang's 200 per 2 minutes
     * per IP (minecraft.wiki/w/Mojang_API), leaving the other half to the server's own lookups.
     */
    private static final int SERVER_REQUESTS = 100;

    /**
     * Requests one lookup can cost: {@code findProfilesByNames} posts again after a failed request,
     * up to three attempts ({@code MinecraftServicesProfileRepository.findProfilesByNames}).
     */
    private static final int REQUESTS_PER_LOOKUP = 3;

    private static final long SERVER_WINDOW = Duration.ofMinutes(2).toNanos();
    private static final long MAX_AGE_SECONDS = 30;

    /**
     * How long an answer is still acted on. A lookup can wait behind failing ones on the one lookup
     * thread, and a grant that lands minutes after the command is not what the player asked for.
     */
    private static final long MAX_AGE = Duration.ofSeconds(MAX_AGE_SECONDS).toNanos();

    private static final Map<MinecraftServer, NameLookup> INSTANCES = new WeakHashMap<>();

    /**
     * One lookup thread for the whole JVM, so a slow answer delays only the lookups behind it. It
     * is not per server: a single-thread executor's worker never times out, so one per server would
     * leave a thread behind on every world load. The name is the first caller's.
     */
    private static ExecutorService executor;

    /**
     * Where a name is looked up. The server's profile repository in production, a stub in tests.
     */
    public interface IRepository {
        Answer find(String name);
    }

    public enum EnumStatus {
        FOUND,
        NOT_FOUND,
        FAILED,
        TOO_MANY,
        /** Found, but too late to act on: the player is told the name and asked to try again. */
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

    /**
     * Slots of {@link #recent} used so far. A timestamp may legitimately be 0, so it cannot say.
     */
    private int filled;

    public NameLookup(
            final IRepository repository,
            final Executor worker,
            final Executor serverThread,
            final BooleanSupplier onServerThread,
            final Logger logger) {
        this(repository, worker, serverThread, onServerThread, logger, System::nanoTime);
    }

    /**
     * A lookup that reads time from {@code clock}, so a test can move it past the 30 s bound or the
     * server's window without waiting.
     */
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

    /**
     * The lookup for {@code server}, created on the first call. A later caller for the same server
     * shares it, so the server keeps one share of Mojang's limit; the first caller's {@code
     * threadName} and {@code logger} are the ones used.
     */
    public static NameLookup of(
            final MinecraftServer server, final String threadName, final Logger logger) {
        // Created before the map's lock is taken, so no thread pool is built while it is held.
        final ExecutorService worker = lookupThread(threadName);
        synchronized (INSTANCES) {
            return INSTANCES.computeIfAbsent(server, ignored -> forServer(server, worker, logger));
        }
    }

    /**
     * The lookup for {@code server}. It reaches the server through a weak reference, so the map's
     * entry can be collected once the server is gone: a value that held its own key would keep
     * every integrated server alive.
     */
    private static NameLookup forServer(
            final MinecraftServer server, final ExecutorService worker, final Logger logger) {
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
                        // The server is shutting down; the answer has nowhere to go.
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

    /**
     * Asks the profile repository, which reports an unknown name and a failed request differently:
     * {@code findProfileByName} answers both with an empty result ({@code
     * MinecraftServicesProfileRepository.findProfileByName} catches {@code
     * MinecraftClientException}, which a timeout and an HTTP error both become), while {@code
     * findProfilesByNames} calls back with {@code ProfileNotFoundException} for a name Mojang does
     * not know and with an {@code AuthenticationException} after three attempts for a request that
     * failed.
     */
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

    /**
     * Looks {@code name} up on the lookup thread and hands the answer to {@code callback} on the
     * server thread. A name that cannot belong to any account is answered at once, on the calling
     * thread, and never reaches the network. The server's share of Mojang's limit is taken on the
     * lookup thread, just before the request, so the share counts requests actually sent in the
     * window, not lookups still waiting in the queue.
     */
    public void lookup(final String name, final Consumer<Answer> callback) {
        if (!StringUtil.isValidPlayerName(name)) {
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
                                // If the server stops between executeIfPossible's check and
                                // scheduleExecutables (MinecraftServer.java:1455, 1460), the task
                                // runs inline on this thread (BlockableEventLoop.java:100-103),
                                // where the name cache and the saved data must not be written.
                                if (!this.onServerThread.getAsBoolean()) {
                                    return;
                                }
                                // Only a FOUND answer acts; the others only send a message, which
                                // is still worth sending late.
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

    /** Replaces the lookup for {@code server} until {@link #reset}. A test's stub lives here. */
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

    /** Takes the places one lookup can use in the server's window, or answers false. */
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

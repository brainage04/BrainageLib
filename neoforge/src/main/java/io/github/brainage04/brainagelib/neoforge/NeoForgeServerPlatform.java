package io.github.brainage04.brainagelib.neoforge;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/** {@link IServerPlatform} on NeoForge, registered as a service in {@code META-INF/services}. */
public final class NeoForgeServerPlatform implements IServerPlatform {
    private final IEventBus bus;
    private final List<Consumer<MinecraftServer>> stoppingListeners = new CopyOnWriteArrayList<>();
    private volatile @Nullable MinecraftServer stoppingPostedFor;

    public NeoForgeServerPlatform() {
        this(NeoForge.EVENT_BUS);
    }

    NeoForgeServerPlatform(final IEventBus bus) {
        this.bus = bus;
    }

    @Override
    public String loaderName() {
        return "NeoForge";
    }

    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void onRegisterCommands(final ICommandRegistrar registrar) {
        this.bus.addListener(
                (RegisterCommandsEvent event) ->
                        registrar.register(
                                event.getDispatcher(),
                                event.getBuildContext(),
                                event.getCommandSelection()));
    }

    // Not ServerStartingEvent: NeoForge posts it after initServer has loaded the levels
    // (ServerLifecycleHooks.handleServerStarting, called after loadLevel, which is at
    // dec/server-26.3 DedicatedServer.java:245 and GameTestServer.java:179, dec/client-26.3
    // IntegratedServer.java:103). Fabric's SERVER_STARTING runs before initServer
    // (fabric-lifecycle-events-v1 4.1.9 MinecraftServerMixin.beforeSetupServer); the about-to-start
    // event is the one that also comes before loadLevel.
    @Override
    public void onServerStarting(final Consumer<MinecraftServer> listener) {
        this.bus.addListener((ServerAboutToStartEvent event) -> listener.accept(event.getServer()));
    }

    @Override
    public void onServerStarted(final Consumer<MinecraftServer> listener) {
        this.bus.addListener((ServerStartedEvent event) -> listener.accept(event.getServer()));
    }

    @Override
    public void onServerStopping(final Consumer<MinecraftServer> listener) {
        this.stoppingListeners.add(listener);
        this.bus.addListener(
                (ServerStoppingEvent event) -> {
                    this.stoppingPostedFor = event.getServer();
                    runStoppingListener(listener, event.getServer());
                });
    }

    /**
     * Called by BrainageLib's NeoForge mixin at the head of {@code MinecraftServer.stopServer};
     * mods must not call it. Runs the stopping listeners unless {@code ServerStoppingEvent} already
     * ran them for this server.
     */
    public void beforeStopServer(final MinecraftServer server) {
        // NeoForge posts ServerStoppingEvent only when the tick loop ends normally (userdev
        // 26.3.0.99 MinecraftServer.java.patch:78, inside runServer's try), not after a crash or a
        // failed start. Fabric's SERVER_STOPPING runs at the head of stopServer
        // (fabric-lifecycle-events-v1 4.1.9 MinecraftServerMixin.beforeShutdownServer), which
        // runServer's finally reaches on every path.
        if (this.stoppingPostedFor != server) {
            for (Consumer<MinecraftServer> listener : this.stoppingListeners) {
                runStoppingListener(listener, server);
            }
        }
        this.stoppingPostedFor = null;
    }

    // An exception that got out would skip the listeners after it: the bus rethrows it, which
    // turns a normal stop into a crash, and at the head of stopServer it would also skip saving
    // the levels and unlocking the world (dec/server-26.3 MinecraftServer.java:620-675). Exception
    // rather than RuntimeException, because a Kotlin listener or @SneakyThrows can throw a checked
    // one through the Consumer.
    private static void runStoppingListener(
            final Consumer<MinecraftServer> listener, final MinecraftServer server) {
        try {
            listener.accept(server);
        } catch (Exception exception) {
            BrainageLib.LOGGER.error("A server stopping listener failed", exception);
        }
    }

    @Override
    public void onServerStopped(final Consumer<MinecraftServer> listener) {
        this.bus.addListener((ServerStoppedEvent event) -> listener.accept(event.getServer()));
    }

    @Override
    public void onEndServerTick(final Consumer<MinecraftServer> listener) {
        this.bus.addListener((ServerTickEvent.Post event) -> listener.accept(event.getServer()));
    }
}

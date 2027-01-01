package io.github.brainage04.brainagelib.neoforge;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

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

    @Override
    public void onServerStarting(final Consumer<MinecraftServer> listener) {
        // ServerAboutToStartEvent runs before initServer loads levels (DedicatedServer.java:245).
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

    // NeoForge skips ServerStoppingEvent on crash (MinecraftServer.java.patch:78).
    public void beforeStopServer(final MinecraftServer server) {
        if (this.stoppingPostedFor != server) {
            for (Consumer<MinecraftServer> listener : this.stoppingListeners) {
                runStoppingListener(listener, server);
            }
        }
        this.stoppingPostedFor = null;
    }

    // Catch Exception so stopServer still saves levels (MinecraftServer.java:620-675).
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

    @Override
    public void onPlayerJoined(final Consumer<ServerPlayer> listener) {
        this.bus.addListener(
                (PlayerEvent.PlayerLoggedInEvent event) ->
                        listener.accept((ServerPlayer) event.getEntity()));
    }
}

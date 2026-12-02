package io.github.brainage04.brainagelib.fabric;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

/** {@link IServerPlatform} on Fabric, registered as a service in {@code META-INF/services}. */
public final class FabricServerPlatform implements IServerPlatform {
    @Override
    public String loaderName() {
        return "Fabric";
    }

    @Override
    public Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public void onRegisterCommands(final ICommandRegistrar registrar) {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, context, selection) ->
                        registrar.register(dispatcher, context, selection));
    }

    @Override
    public void onServerStarting(final Consumer<MinecraftServer> listener) {
        ServerLifecycleEvents.SERVER_STARTING.register(listener::accept);
    }

    @Override
    public void onServerStarted(final Consumer<MinecraftServer> listener) {
        ServerLifecycleEvents.SERVER_STARTED.register(listener::accept);
    }

    @Override
    public void onServerStopping(final Consumer<MinecraftServer> listener) {
        // SERVER_STOPPING runs at the head of stopServer, and its invoker does not catch, so an
        // exception that got out would skip the listeners after it, saving the levels and unlocking
        // the world (fabric-lifecycle-events-v1 4.1.9 MinecraftServerMixin.beforeShutdownServer,
        // dec/server-26.3 MinecraftServer.java:620-675). Exception rather than RuntimeException,
        // because a Kotlin listener or @SneakyThrows can throw a checked one through the Consumer.
        ServerLifecycleEvents.SERVER_STOPPING.register(
                server -> {
                    try {
                        listener.accept(server);
                    } catch (Exception exception) {
                        BrainageLib.LOGGER.error("A server stopping listener failed", exception);
                    }
                });
    }

    @Override
    public void onServerStopped(final Consumer<MinecraftServer> listener) {
        ServerLifecycleEvents.SERVER_STOPPED.register(listener::accept);
    }

    @Override
    public void onEndServerTick(final Consumer<MinecraftServer> listener) {
        ServerTickEvents.END_SERVER_TICK.register(listener::accept);
    }
}

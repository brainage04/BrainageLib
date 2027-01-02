package io.github.brainage04.brainagelib.fabric;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.command.ConfigCommand;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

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
        // Catch Exception so SERVER_STOPPING still runs stopServer (MinecraftServer.java:620-675).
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

    @Override
    public void onPlayerJoined(final Consumer<ServerPlayer> listener) {
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> listener.accept(handler.player));
    }

    @Override
    public Predicate<CommandSourceStack> settingsPermission() {
        return PermissionPredicates.custom(
                context -> {
                    final CommandSourceStack source =
                            context.get(PermissionContext.COMMAND_SOURCE_STACK);
                    if (source != null) {
                        return ConfigCommand.mayChangeSettings(source);
                    }
                    if (context.get(PermissionContext.ENTITY) instanceof ServerPlayer player) {
                        return ConfigCommand.mayChangeSettings(player.createCommandSourceStack());
                    }
                    return false;
                },
                false);
    }
}

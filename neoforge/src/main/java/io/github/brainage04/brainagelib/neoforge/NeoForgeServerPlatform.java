package io.github.brainage04.brainagelib.neoforge;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.command.ConfigCommand;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;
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
import net.neoforged.neoforge.server.permission.handler.NeoPermissionProviderCheck;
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

    @Override
    public Predicate<CommandSourceStack> settingsPermission() {
        return new NeoPermissionProviderCheck<>(
                supplier -> {
                    if (supplier instanceof CommandSourceStack source) {
                        return ConfigCommand.mayChangeSettings(source);
                    }
                    if (supplier instanceof ParseContext.Simple simple) {
                        final ServerPlayer player = simple.player();
                        if (player != null) {
                            return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)
                                            .test(supplier)
                                    || player.level()
                                            .getServer()
                                            .isSingleplayerOwner(player.nameAndId());
                        }
                        return Commands.hasPermission(CommandPermissionLevels.LEVEL_OWNERS)
                                .test(supplier);
                    }
                    if (supplier instanceof SuggestionContext suggestion
                            && suggestion.entity() instanceof ServerPlayer player) {
                        return ConfigCommand.mayChangeSettings(player.createCommandSourceStack());
                    }
                    return Commands.hasPermission(CommandPermissionLevels.LEVEL_OWNERS)
                            .test(supplier);
                });
    }
}

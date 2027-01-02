package io.github.brainage04.brainagelib.forge;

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
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

public final class ForgeServerPlatform implements IServerPlatform {
    private final EventBuses buses;
    private final List<Consumer<MinecraftServer>> stoppingListeners = new CopyOnWriteArrayList<>();
    private volatile @Nullable MinecraftServer stoppingPostedFor;

    public ForgeServerPlatform() {
        this(EventBuses.global());
    }

    ForgeServerPlatform(final EventBuses buses) {
        this.buses = buses;
    }

    @Override
    public String loaderName() {
        return "Forge";
    }

    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void onRegisterCommands(final ICommandRegistrar registrar) {
        this.buses
                .registerCommands()
                .addListener(
                        event ->
                                registrar.register(
                                        event.getDispatcher(),
                                        event.getBuildContext(),
                                        event.getCommandSelection()));
    }

    @Override
    public void onServerStarting(final Consumer<MinecraftServer> listener) {
        // ServerAboutToStartEvent runs before initServer loads levels.
        this.buses.serverAboutToStart().addListener(event -> listener.accept(event.getServer()));
    }

    @Override
    public void onServerStarted(final Consumer<MinecraftServer> listener) {
        this.buses.serverStarted().addListener(event -> listener.accept(event.getServer()));
    }

    @Override
    public void onServerStopping(final Consumer<MinecraftServer> listener) {
        this.stoppingListeners.add(listener);
        this.buses
                .serverStopping()
                .addListener(
                        event -> {
                            this.stoppingPostedFor = event.getServer();
                            runStoppingListener(listener, event.getServer());
                        });
    }

    // Forge skips ServerStoppingEvent on crash or failed start before reaching stopServer.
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
        this.buses.serverStopped().addListener(event -> listener.accept(event.getServer()));
    }

    @Override
    public void onEndServerTick(final Consumer<MinecraftServer> listener) {
        this.buses.endServerTick().addListener(event -> listener.accept(event.server()));
    }

    @Override
    public void onPlayerJoined(final Consumer<ServerPlayer> listener) {
        this.buses
                .playerLoggedIn()
                .addListener(event -> listener.accept((ServerPlayer) event.getEntity()));
    }

    @Override
    public Predicate<CommandSourceStack> settingsPermission() {
        return new ForgePermissionPredicate<>(
                supplier -> {
                    if (supplier instanceof CommandSourceStack source) {
                        return ConfigCommand.mayChangeSettings(source);
                    }
                    if (supplier instanceof IParseContextSourceExtension extension) {
                        final CommandSourceStack source = extension.brainagelib$commandSource();
                        if (source != null) {
                            return ConfigCommand.mayChangeSettings(source);
                        }
                        final ServerPlayer player = extension.brainagelib$player();
                        if (player != null) {
                            return ConfigCommand.mayChangeSettings(
                                    player.createCommandSourceStack());
                        }
                    }
                    if (supplier instanceof SuggestionContext suggestion
                            && suggestion.entity() instanceof ServerPlayer player) {
                        return ConfigCommand.mayChangeSettings(player.createCommandSourceStack());
                    }
                    return Commands.hasPermission(CommandPermissionLevels.LEVEL_OWNERS)
                            .test(supplier);
                });
    }

    record EventBuses(
            EventBus<RegisterCommandsEvent> registerCommands,
            EventBus<ServerAboutToStartEvent> serverAboutToStart,
            EventBus<ServerStartedEvent> serverStarted,
            EventBus<ServerStoppingEvent> serverStopping,
            EventBus<ServerStoppedEvent> serverStopped,
            EventBus<TickEvent.ServerTickEvent.Post> endServerTick,
            EventBus<PlayerEvent.PlayerLoggedInEvent> playerLoggedIn) {
        static EventBuses global() {
            return new EventBuses(
                    RegisterCommandsEvent.BUS,
                    ServerAboutToStartEvent.BUS,
                    ServerStartedEvent.BUS,
                    ServerStoppingEvent.BUS,
                    ServerStoppedEvent.BUS,
                    TickEvent.ServerTickEvent.Post.BUS,
                    PlayerEvent.PlayerLoggedInEvent.BUS);
        }

        static EventBuses isolated(final BusGroup group) {
            return new EventBuses(
                    EventBus.create(group, RegisterCommandsEvent.class),
                    EventBus.create(group, ServerAboutToStartEvent.class),
                    EventBus.create(group, ServerStartedEvent.class),
                    EventBus.create(group, ServerStoppingEvent.class),
                    EventBus.create(group, ServerStoppedEvent.class),
                    EventBus.create(group, TickEvent.ServerTickEvent.Post.class),
                    EventBus.create(group, PlayerEvent.PlayerLoggedInEvent.class));
        }
    }
}

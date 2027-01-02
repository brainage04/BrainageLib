package io.github.brainage04.brainagelib.forge;

import com.mojang.brigadier.CommandDispatcher;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.eventbus.api.bus.EventBus;

/**
 * Each listener goes to the Forge event with the meaning Fabric's event has. The platform is built
 * on isolated EventBus 7 buses so that posting the events here reaches no other listener; a
 * server's stop cannot be observed from a GameTest otherwise.
 */
public final class ForgeServerPlatformGameTests {
    private ForgeServerPlatformGameTests() {}

    public static void listensToTheMatchingEvents(final GameTestHelper context) {
        final MinecraftServer server = context.getLevel().getServer();
        final BusGroup group = BusGroup.create("brainagelib-platform-test");
        final ForgeServerPlatform.EventBuses buses = ForgeServerPlatform.EventBuses.isolated(group);
        final EventBus<ServerStartingEvent> serverStartingBus =
                EventBus.create(group, ServerStartingEvent.class);
        final EventBus<TickEvent.ServerTickEvent.Pre> serverTickPreBus =
                EventBus.create(group, TickEvent.ServerTickEvent.Pre.class);
        group.startup();
        final ForgeServerPlatform platform = new ForgeServerPlatform(buses);
        final List<String> calls = new ArrayList<>();
        platform.onServerStarting(listened -> calls.add(listened == server ? "starting" : "?"));
        platform.onServerStarted(listened -> calls.add(listened == server ? "started" : "?"));
        platform.onServerStopping(listened -> calls.add(listened == server ? "stopping" : "?"));
        platform.onServerStopped(listened -> calls.add(listened == server ? "stopped" : "?"));
        platform.onEndServerTick(listened -> calls.add(listened == server ? "end tick" : "?"));
        platform.onRegisterCommands(
                (dispatcher, buildContext, selection) -> calls.add("commands " + selection));

        serverStartingBus.post(new ServerStartingEvent(server));
        serverTickPreBus.post(new TickEvent.ServerTickEvent.Pre(() -> true, server));
        context.assertValueEqual(
                calls,
                List.of(),
                "Calls for the events posted after the levels load and at the start of a tick");

        buses.serverAboutToStart().post(new ServerAboutToStartEvent(server));
        buses.serverStarted().post(new ServerStartedEvent(server));
        buses.endServerTick().post(new TickEvent.ServerTickEvent.Post(() -> true, server));
        buses.serverStopping().post(new ServerStoppingEvent(server));
        buses.serverStopped().post(new ServerStoppedEvent(server));
        context.assertValueEqual(
                calls,
                List.of("starting", "started", "end tick", "stopping", "stopped"),
                "Calls in the order of the events");

        // After a normal stop Forge reaches stopServer after ServerStoppingEvent; after a crash or
        // a failed start it reaches stopServer without that event.
        calls.clear();
        buses.serverStopping().post(new ServerStoppingEvent(server));
        platform.beforeStopServer(server);
        buses.serverStopped().post(new ServerStoppedEvent(server));
        context.assertValueEqual(
                calls, List.of("stopping", "stopped"), "Calls for a normal stop: stopping once");

        calls.clear();
        platform.beforeStopServer(server);
        buses.serverStopped().post(new ServerStoppedEvent(server));
        context.assertValueEqual(
                calls,
                List.of("stopping", "stopped"),
                "Calls for a stop without ServerStoppingEvent (a crash or a failed start)");

        calls.clear();
        buses.registerCommands()
                .post(
                        new RegisterCommandsEvent(
                                new CommandDispatcher<>(),
                                Commands.CommandSelection.INTEGRATED,
                                Commands.createValidationContext()));
        context.assertValueEqual(
                calls,
                List.of("commands INTEGRATED"),
                "Command registrars get the event's command selection");

        final BusGroup failingGroup = BusGroup.create("brainagelib-platform-failing-test");
        final ForgeServerPlatform.EventBuses failingBuses =
                ForgeServerPlatform.EventBuses.isolated(failingGroup);
        failingGroup.startup();
        final ForgeServerPlatform failing = new ForgeServerPlatform(failingBuses);
        failing.onServerStopping(
                listened -> {
                    throw new IllegalStateException("A stopping listener failed on purpose");
                });
        // A Kotlin listener or @SneakyThrows can throw a checked exception through a Consumer.
        failing.onServerStopping(
                listened -> sneakyThrow(new IOException("A stopping listener failed on purpose")));
        failing.onServerStopping(listened -> calls.add("stopping"));
        calls.clear();
        failingBuses.serverStopping().post(new ServerStoppingEvent(server));
        failing.beforeStopServer(server);
        context.assertValueEqual(
                calls,
                List.of("stopping"),
                "A stopping listener that throws in ServerStoppingEvent leaves the others to run");

        calls.clear();
        failing.beforeStopServer(server);
        context.assertValueEqual(
                calls,
                List.of("stopping"),
                "A stopping listener that throws leaves the others to run");
        context.succeed();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneakyThrow(final Throwable throwable) throws T {
        throw (T) throwable;
    }
}

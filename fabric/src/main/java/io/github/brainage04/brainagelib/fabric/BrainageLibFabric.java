package io.github.brainage04.brainagelib.fabric;

import io.github.brainage04.brainagelib.command.BrainageLibCommand;
import io.github.brainage04.brainagelib.drops.LeafOwners;
import io.github.brainage04.brainagelib.drops.SupportTicks;
import io.github.brainage04.brainagelib.help.FirstJoinHelpState;
import io.github.brainage04.brainagelib.help.PlayerHints;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

public final class BrainageLibFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) ->
                        BrainageLibCommand.initialize(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(
                server -> {
                    ServerModHelpRegistry.validateCommands(server.getCommands().getDispatcher());
                    FirstJoinHelpState.serverStarted(server);
                    PlayerHints.serverStarted();
                });
        ServerLifecycleEvents.SERVER_STOPPING.register(
                server -> {
                    FirstJoinHelpState.serverStopping(server);
                    PlayerHints.serverStopping();
                });
        ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> {
                    FirstJoinHelpState.serverStopped();
                    PlayerHints.serverStopped();
                    LeafOwners.clear();
                    SupportTicks.clear();
                });
        ServerTickEvents.END_SERVER_TICK.register(PlayerHints::tick);
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) ->
                        FirstJoinHelpState.playerJoined(handler.player, server));
    }
}

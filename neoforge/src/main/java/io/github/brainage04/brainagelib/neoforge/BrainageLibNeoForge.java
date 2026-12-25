package io.github.brainage04.brainagelib.neoforge;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.command.BrainageLibCommand;
import io.github.brainage04.brainagelib.drops.LeafOwners;
import io.github.brainage04.brainagelib.drops.SupportTicks;
import io.github.brainage04.brainagelib.help.FirstJoinHelpState;
import io.github.brainage04.brainagelib.help.PlayerHints;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.brainagelib.server.CurrentServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

@Mod(BrainageLib.MOD_ID)
public final class BrainageLibNeoForge {
    public BrainageLibNeoForge(final IEventBus modEventBus) {
        CurrentServer.readFrom(ServerLifecycleHooks::getCurrentServer);
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
        NeoForge.EVENT_BUS.addListener(this::serverStarted);
        NeoForge.EVENT_BUS.addListener(this::serverStopping);
        NeoForge.EVENT_BUS.addListener(this::serverStopped);
        NeoForge.EVENT_BUS.addListener(this::serverTick);
        NeoForge.EVENT_BUS.addListener(this::playerLoggedIn);
    }

    private void registerCommands(final RegisterCommandsEvent event) {
        BrainageLibCommand.initialize(event.getDispatcher());
    }

    private void serverStarted(final ServerStartedEvent event) {
        ServerModHelpRegistry.validateCommands(event.getServer().getCommands().getDispatcher());
        FirstJoinHelpState.serverStarted(event.getServer());
        PlayerHints.serverStarted();
    }

    private void serverStopping(final ServerStoppingEvent event) {
        FirstJoinHelpState.serverStopping(event.getServer());
        PlayerHints.serverStopping();
    }

    private void serverStopped(final ServerStoppedEvent event) {
        FirstJoinHelpState.serverStopped();
        PlayerHints.serverStopped();
        LeafOwners.clear();
        SupportTicks.clear();
    }

    private void serverTick(final ServerTickEvent.Post event) {
        PlayerHints.tick(event.getServer());
    }

    private void playerLoggedIn(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            FirstJoinHelpState.playerJoined(player, player.level().getServer());
        }
    }
}

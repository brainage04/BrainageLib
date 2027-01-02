package io.github.brainage04.brainagelib.forge;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.command.BrainageLibCommand;
import io.github.brainage04.brainagelib.drops.LeafOwners;
import io.github.brainage04.brainagelib.drops.SupportTicks;
import io.github.brainage04.brainagelib.help.FirstJoinHelpState;
import io.github.brainage04.brainagelib.server.CurrentServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

@Mod(BrainageLib.MOD_ID)
public final class BrainageLibForge {
    public BrainageLibForge() {
        CurrentServer.readFrom(ServerLifecycleHooks::getCurrentServer);
        RegisterCommandsEvent.BUS.addListener(this::registerCommands);
        ServerStartedEvent.BUS.addListener(this::serverStarted);
        ServerStoppingEvent.BUS.addListener(this::serverStopping);
        ServerStoppedEvent.BUS.addListener(this::serverStopped);
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(this::playerLoggedIn);
    }

    private void registerCommands(final RegisterCommandsEvent event) {
        BrainageLibCommand.initialize(event.getDispatcher());
    }

    private void serverStarted(final ServerStartedEvent event) {
        FirstJoinHelpState.serverStarted(event.getServer());
    }

    private void serverStopping(final ServerStoppingEvent event) {
        FirstJoinHelpState.serverStopping(event.getServer());
    }

    private void serverStopped(final ServerStoppedEvent event) {
        FirstJoinHelpState.serverStopped();
        LeafOwners.clear();
        SupportTicks.clear();
    }

    private void playerLoggedIn(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FirstJoinHelpState.playerJoined(player, player.level().getServer());
        }
    }
}

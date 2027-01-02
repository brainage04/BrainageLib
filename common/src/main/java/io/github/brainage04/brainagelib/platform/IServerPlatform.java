package io.github.brainage04.brainagelib.platform;

import com.mojang.brigadier.CommandDispatcher;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public interface IServerPlatform {
    static IServerPlatform get() {
        return ServerPlatforms.INSTANCE;
    }

    String loaderName();

    Path configDirectory();

    void onRegisterCommands(ICommandRegistrar registrar);

    void onServerStarting(Consumer<MinecraftServer> listener);

    void onServerStarted(Consumer<MinecraftServer> listener);

    void onServerStopping(Consumer<MinecraftServer> listener);

    void onServerStopped(Consumer<MinecraftServer> listener);

    void onEndServerTick(Consumer<MinecraftServer> listener);

    void onPlayerJoined(Consumer<ServerPlayer> listener);

    /**
     * A requirement predicate for {@code .requires(...)} that checks {@link
     * io.github.brainage04.brainagelib.command.ConfigCommand#mayChangeSettings} and is accepted by
     * Minecraft 26.4's {@code CommandBox} on this loader.
     */
    Predicate<CommandSourceStack> settingsPermission();

    @FunctionalInterface
    interface ICommandRegistrar {
        void register(
                CommandDispatcher<CommandSourceStack> dispatcher,
                CommandBuildContext context,
                Commands.CommandSelection selection);
    }
}

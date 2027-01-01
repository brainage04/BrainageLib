package io.github.brainage04.brainagelib.server;

import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

public final class CurrentServer {
    private static final ServerSlot<MinecraftServer> SLOT = new ServerSlot<>();
    private static volatile Supplier<@Nullable MinecraftServer> lookup = SLOT::get;

    private CurrentServer() {}

    public static @Nullable MinecraftServer get() {
        return lookup.get();
    }

    @ApiStatus.Internal
    public static void readFrom(final Supplier<@Nullable MinecraftServer> loaderLookup) {
        lookup = loaderLookup;
    }

    @ApiStatus.Internal
    public static void serverThreadStarted(final MinecraftServer server) {
        SLOT.start(server);
    }

    @ApiStatus.Internal
    public static void serverThreadEnded(final MinecraftServer server) {
        SLOT.stop(server);
    }
}

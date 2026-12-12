package io.github.brainage04.brainagelib.mixin;

import io.github.brainage04.brainagelib.server.CurrentServer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "runServer", at = @At("HEAD"))
    private void runServer$becomeCurrent(final CallbackInfo callback) {
        CurrentServer.serverThreadStarted((MinecraftServer) (Object) this);
    }

    // GameTestServer.onServerExit calls System.exit (GameTestServer.java:307-311).
    @Inject(method = "runServer", at = @At("RETURN"))
    private void runServer$stopBeingCurrent(final CallbackInfo callback) {
        CurrentServer.serverThreadEnded((MinecraftServer) (Object) this);
    }
}

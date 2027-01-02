package io.github.brainage04.brainagelib.mixin;

import io.github.brainage04.brainagelib.forge.IParseContextSourceExtension;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParseContext.class)
public interface ParseContextMixin {
    @Inject(
            method =
                    "of(Lnet/minecraft/commands/CommandSourceStack;)Lnet/minecraft/commands/ParseContext;",
            at = @At("RETURN"))
    private static void of$attachCommandSource(
            final CommandSourceStack source, final CallbackInfoReturnable<ParseContext> callback) {
        if (callback.getReturnValue() instanceof IParseContextSourceExtension extension) {
            extension.brainagelib$setCommandSource(source);
        }
    }

    @Inject(
            method =
                    "of(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/commands/ParseContext;",
            at = @At("RETURN"))
    private static void of$attachPlayer(
            final ServerPlayer player, final CallbackInfoReturnable<ParseContext> callback) {
        if (callback.getReturnValue() instanceof IParseContextSourceExtension extension) {
            extension.brainagelib$setPlayer(player);
        }
    }
}

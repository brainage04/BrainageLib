package io.github.brainage04.brainagelib.mixin;

import io.github.brainage04.brainagelib.forge.ForgePermissionPredicate;
import java.util.function.Predicate;
import net.minecraft.commands.CommandBox;
import net.minecraft.server.permissions.PermissionSetSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CommandBox.class)
public abstract class CommandBoxPermissionMixin {
    @Inject(method = "convertNodePermissionCheck", at = @At("HEAD"), cancellable = true)
    private static <T extends PermissionSetSupplier>
            void convertNodePermissionCheck$customPermission(
                    final Predicate<? extends PermissionSetSupplier> predicate,
                    final CallbackInfoReturnable<Predicate<T>> callback) {
        if (predicate instanceof ForgePermissionPredicate<?> custom) {
            callback.setReturnValue(custom.cast());
        }
    }
}

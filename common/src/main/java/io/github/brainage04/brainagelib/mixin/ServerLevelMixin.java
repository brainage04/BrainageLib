package io.github.brainage04.brainagelib.mixin;

import io.github.brainage04.brainagelib.drops.DropCapture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void addFreshEntity$captureDrop(
            final Entity entity, final CallbackInfoReturnable<Boolean> callback) {
        final ServerLevel level = (ServerLevel) (Object) this;
        final boolean captured =
                entity instanceof ItemEntity itemEntity
                        ? DropCapture.capture(level, itemEntity)
                        : entity instanceof ExperienceOrb experienceOrb
                                && DropCapture.captureExperience(level, experienceOrb.getValue());
        if (captured) {
            callback.setReturnValue(false);
        }
    }
}

package io.github.brainage04.brainagelib.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.brainagelib.drops.DropCapture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(VehicleEntity.class)
public abstract class VehicleEntityMixin {
    @WrapMethod(method = "hurtServer")
    private boolean hurtServer$captureBrokenVehicle(
            final ServerLevel level,
            final DamageSource source,
            final float damage,
            final Operation<Boolean> original) {
        if (!(source.getEntity() instanceof ServerPlayer player)
                || player.getAbilities().instabuild) {
            return original.call(level, source, damage);
        }
        DropCapture.begin(player);
        try {
            return original.call(level, source, damage);
        } finally {
            DropCapture.end();
        }
    }
}

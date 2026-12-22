package io.github.brainage04.brainagelib.teleport;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Where a player is sent: an exact position, or a block whose floor they land on. */
public record TeleportTarget(
        ServerLevel level, Either<Vec3, BlockPos> position, float yaw, float pitch) {
    public static TeleportTarget at(
            final ServerLevel level, final Vec3 position, final float yaw, final float pitch) {
        return new TeleportTarget(level, Either.left(position), yaw, pitch);
    }

    public static TeleportTarget onFloorOf(
            final ServerLevel level, final BlockPos block, final float yaw, final float pitch) {
        return new TeleportTarget(level, Either.right(block), yaw, pitch);
    }

    /** The landing spot as far as it is known without reading a block, so without the chunk. */
    Vec3 withoutWorld() {
        return this.position.map(exact -> exact, Vec3::atBottomCenterOf);
    }

    /**
     * The landing spot. On a block it is the top of the floor in that block, by vanilla's
     * floor-height rule (BlockGetter.getBlockFloorHeight, BlockGetter.java:96-110). That rule finds
     * no floor in an empty block over air, a bottom slab or a chest (BlockGetter.java:101-102), and
     * the player then lands on the block's bottom.
     */
    Vec3 landing() {
        return this.position.map(
                exact -> exact,
                block -> {
                    final double floor = this.level.getBlockFloorHeight(block);
                    return Vec3.upFromBottomCenterOf(
                            block, Double.isInfinite(floor) ? 0.0D : floor);
                });
    }
}

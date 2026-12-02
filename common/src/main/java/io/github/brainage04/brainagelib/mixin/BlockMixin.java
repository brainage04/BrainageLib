package io.github.brainage04.brainagelib.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.brainagelib.drops.DropCapture;
import io.github.brainage04.brainagelib.drops.LeafOwners;
import io.github.brainage04.brainagelib.drops.SupportTicks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Block.class)
public abstract class BlockMixin {
    /// A block broken for a player outside `ServerPlayerGameMode.destroyBlock`: a mod that calls
    /// `playerDestroy` itself, or breaks blocks with `Level.destroyBlock` naming the player. Inside
    /// a block break this is the same player's scope again, and the blocks that break a tick after
    /// their support goes are theirs too ({@link SupportTicks}).
    @WrapMethod(
            method =
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;"
                            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;"
                            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V")
    private static void dropResources$captureBreakerDrops(
            final BlockState state,
            final Level level,
            final BlockPos pos,
            final BlockEntity blockEntity,
            final Entity breaker,
            final ItemStack tool,
            final Operation<Void> original) {
        if (!(breaker instanceof ServerPlayer player)) {
            original.call(state, level, pos, blockEntity, breaker, tool);
            return;
        }
        SupportTicks.enter(player);
        try {
            original.call(state, level, pos, blockEntity, breaker, tool);
        } finally {
            SupportTicks.exit();
        }
    }

    /// The entity-less overload a leaf decays through: a leaf of a tree a player felled ({@link
    /// LeafOwners}) drops for that player.
    @WrapMethod(
            method =
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;"
                            + "Lnet/minecraft/core/BlockPos;)V")
    private static void dropResources$captureFelledLeafDrops(
            final BlockState state,
            final Level level,
            final BlockPos pos,
            final Operation<Void> original) {
        final ServerPlayer feller =
                state.is(BlockTags.LEAVES) && level instanceof ServerLevel server
                        ? LeafOwners.owner(server, pos)
                        : null;
        if (feller == null) {
            original.call(state, level, pos);
            return;
        }
        DropCapture.begin(feller);
        try {
            original.call(state, level, pos);
        } finally {
            DropCapture.end();
        }
    }
}

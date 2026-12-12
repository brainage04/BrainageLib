package io.github.brainage04.brainagelib.drops;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public interface IDropPolicy {
    boolean governs(ServerPlayer player);

    boolean delivers(ServerPlayer player);

    default boolean accepts(ServerPlayer player, ItemStack stack) {
        return true;
    }
}

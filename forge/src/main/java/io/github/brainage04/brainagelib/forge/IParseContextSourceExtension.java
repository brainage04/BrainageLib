package io.github.brainage04.brainagelib.forge;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public interface IParseContextSourceExtension {
    @Nullable
    CommandSourceStack brainagelib$commandSource();

    void brainagelib$setCommandSource(@Nullable CommandSourceStack source);

    @Nullable
    ServerPlayer brainagelib$player();

    void brainagelib$setPlayer(@Nullable ServerPlayer player);
}

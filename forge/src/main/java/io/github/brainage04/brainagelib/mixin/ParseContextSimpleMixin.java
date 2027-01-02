package io.github.brainage04.brainagelib.mixin;

import io.github.brainage04.brainagelib.forge.IParseContextSourceExtension;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ParseContext.Simple.class)
public abstract class ParseContextSimpleMixin implements IParseContextSourceExtension {
    @Unique private @Nullable CommandSourceStack brainagelib$commandSource;
    @Unique private @Nullable ServerPlayer brainagelib$player;

    @Override
    public @Nullable CommandSourceStack brainagelib$commandSource() {
        return this.brainagelib$commandSource;
    }

    @Override
    public void brainagelib$setCommandSource(final @Nullable CommandSourceStack source) {
        this.brainagelib$commandSource = source;
    }

    @Override
    public @Nullable ServerPlayer brainagelib$player() {
        return this.brainagelib$player;
    }

    @Override
    public void brainagelib$setPlayer(final @Nullable ServerPlayer player) {
        this.brainagelib$player = player;
    }
}

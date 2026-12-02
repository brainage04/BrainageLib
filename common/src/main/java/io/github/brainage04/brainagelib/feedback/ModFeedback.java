package io.github.brainage04.brainagelib.feedback;

import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

public final class ModFeedback {
    /** What {@link #requirePlayer} sends to a command source that is not a player. */
    public static final String PLAYERS_ONLY_MESSAGE = "This command can only be used by players!";

    private static final float CLICK_VOLUME = 0.7F;

    private final String modName;

    private ModFeedback(final String modName) {
        this.modName = requireText(modName, "modName");
    }

    public static ModFeedback create(final String modName) {
        return new ModFeedback(modName);
    }

    public void neutral(final ServerPlayer player, final Component message) {
        player.sendSystemMessage(this.decorate(ChatFormatting.YELLOW, message));
    }

    public void neutral(
            final ServerPlayer player, final String message, final Object... arguments) {
        this.neutral(player, literal(message, arguments));
    }

    public void success(final ServerPlayer player, final Component message) {
        player.sendSystemMessage(this.decorate(ChatFormatting.GREEN, message));
    }

    public void success(
            final ServerPlayer player, final String message, final Object... arguments) {
        this.success(player, literal(message, arguments));
    }

    public void error(final ServerPlayer player, final Component message) {
        player.sendSystemMessage(this.decorate(ChatFormatting.RED, message));
    }

    public void error(final ServerPlayer player, final String message, final Object... arguments) {
        this.error(player, literal(message, arguments));
    }

    public int neutral(final CommandSourceStack source, final Component message) {
        source.sendSuccess(() -> this.decorate(ChatFormatting.YELLOW, message), false);
        return 1;
    }

    public int neutral(
            final CommandSourceStack source, final String message, final Object... arguments) {
        return this.neutral(source, literal(message, arguments));
    }

    public int success(
            final CommandSourceStack source,
            final Component message,
            final boolean broadcastToOperators) {
        source.sendSuccess(
                () -> this.decorate(ChatFormatting.GREEN, message), broadcastToOperators);
        return 1;
    }

    public int success(
            final CommandSourceStack source,
            final String message,
            final boolean broadcastToOperators,
            final Object... arguments) {
        return this.success(source, literal(message, arguments), broadcastToOperators);
    }

    public int failure(final CommandSourceStack source, final Component message) {
        source.sendFailure(Component.empty().append(this.decorate(ChatFormatting.RED, message)));
        return 0;
    }

    public int failure(
            final CommandSourceStack source, final String message, final Object... arguments) {
        return this.failure(source, literal(message, arguments));
    }

    public void click(final ServerPlayer player) {
        player.connection.send(
                new ClientboundSoundPacket(
                        SoundEvents.UI_BUTTON_CLICK,
                        SoundSource.UI,
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        CLICK_VOLUME,
                        1.0F,
                        0L));
    }

    /**
     * The player who ran {@code source}'s command, or null after asking them to use it as a player;
     * a player also hears the click sound. Commands that bind a {@link ServerPlayer} start with
     * this instead of repeating the check and the sound.
     */
    public @Nullable ServerPlayer requirePlayer(final CommandSourceStack source) {
        Objects.requireNonNull(source, "source");
        final ServerPlayer player = source.getPlayer();
        if (player == null) {
            this.failure(source, PLAYERS_ONLY_MESSAGE);
            return null;
        }
        this.click(player);
        return player;
    }

    MutableComponent decorate(final ChatFormatting bodyFormatting, final Component message) {
        Objects.requireNonNull(bodyFormatting, "bodyFormatting");
        Objects.requireNonNull(message, "message");
        return Component.literal("[" + this.modName + "] ")
                .withStyle(ChatFormatting.GRAY)
                .append(message.copy().withStyle(bodyFormatting));
    }

    private static Component literal(final String message, final Object... arguments) {
        final String template = requireText(message, "message");
        return Component.literal(arguments.length == 0 ? template : template.formatted(arguments));
    }

    private static String requireText(final String value, final String name) {
        Objects.requireNonNull(value, name);
        final String normalized = value.strip();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return normalized;
    }
}

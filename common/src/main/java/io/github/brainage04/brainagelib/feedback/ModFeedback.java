package io.github.brainage04.brainagelib.feedback;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

/**
 * A mod's chat messages. An answer to a command source also clicks once for the player who ran the
 * command: with the line that names the mod, so {@link #withoutPrefix} adds lines without another
 * click. A message to a player never clicks.
 */
public final class ModFeedback {
    public static final String PLAYERS_ONLY_MESSAGE = "This command can only be used by players!";

    private static final float CLICK_VOLUME = 0.7F;

    /** The sources that {@link #requirePlayer} clicked for, whose answer must not click again. */
    private static final Set<CommandSourceStack> CLICKED =
            Collections.newSetFromMap(new WeakHashMap<>());

    private final String prefix;

    private ModFeedback(final String prefix) {
        this.prefix = prefix;
    }

    public static ModFeedback create(final String modName) {
        return new ModFeedback("[" + requireText(modName, "modName") + "] ");
    }

    /**
     * The same feedback without the mod's name, for every line after the first of one answer.
     * {@link #neutralLines} does this for lines that are all neutral.
     */
    public ModFeedback withoutPrefix() {
        return new ModFeedback("");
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
        this.clickFor(source, CommandSource::acceptsSuccess);
        source.sendSuccess(() -> this.decorate(ChatFormatting.YELLOW, message), false);
        return 1;
    }

    public int neutral(
            final CommandSourceStack source, final String message, final Object... arguments) {
        return this.neutral(source, literal(message, arguments));
    }

    /** Answers with {@code rows}, of which only the first line names the mod. */
    public int rows(final CommandSourceStack source, final AnswerRows rows) {
        this.clickFor(source, CommandSource::acceptsSuccess);
        String linePrefix = this.prefix;
        for (Component line : rows.lines(runner(source) != null)) {
            final Component message = prefixed(linePrefix, line);
            source.sendSuccess(() -> message, false);
            linePrefix = "";
        }
        return 1;
    }

    private static Component prefixed(final String prefix, final Component line) {
        return Component.empty()
                .append(Component.literal(prefix).withStyle(ChatFormatting.GRAY))
                .append(line);
    }

    /** Answers with several lines, of which only the first names the mod. */
    public int neutralLines(
            final CommandSourceStack source, final List<? extends Component> lines) {
        ModFeedback feedback = this;
        for (Component line : lines) {
            feedback.neutral(source, line);
            feedback = feedback.withoutPrefix();
        }
        return 1;
    }

    public int success(
            final CommandSourceStack source,
            final Component message,
            final boolean broadcastToOperators) {
        this.clickFor(source, CommandSource::acceptsSuccess);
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
        this.clickFor(source, CommandSource::acceptsFailure);
        source.sendFailure(Component.empty().append(this.decorate(ChatFormatting.RED, message)));
        return 0;
    }

    public int failure(
            final CommandSourceStack source, final String message, final Object... arguments) {
        return this.failure(source, literal(message, arguments));
    }

    /**
     * The sound for something that happens to {@code player} without a command of their own, such as
     * another player's request. The answer to a command already clicks.
     */
    public void notificationSound(final ServerPlayer player) {
        playClick(player);
    }

    /**
     * @deprecated an answer to a command source clicks by itself, and {@link #notificationSound} is
     *     for everything else
     */
    @Deprecated(forRemoval = true)
    public void click(final ServerPlayer player) {
        playClick(player);
    }

    private static void playClick(final ServerPlayer player) {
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

    public @Nullable ServerPlayer requirePlayer(final CommandSourceStack source) {
        Objects.requireNonNull(source, "source");
        final ServerPlayer player = source.getPlayer();
        if (player == null) {
            this.failure(source, PLAYERS_ONLY_MESSAGE);
            return null;
        }
        CLICKED.remove(source);
        this.clickFor(source, CommandSource::acceptsFailure);
        CLICKED.add(source);
        return player;
    }

    private void clickFor(
            final CommandSourceStack source, final Predicate<CommandSource> accepts) {
        if (this.prefix.isEmpty() || CLICKED.remove(source) || source.isSilent()) {
            return;
        }
        final ServerPlayer runner = runner(source);
        if (runner != null && accepts.test(runner.commandSource())) {
            playClick(runner);
        }
    }

    /** The player whose chat gets the answer, whom "execute as" does not change. */
    private static @Nullable ServerPlayer runner(final CommandSourceStack source) {
        final ServerPlayer player = source.getPlayer();
        if (player != null && isSentBy(source, player)) {
            return player;
        }
        for (ServerPlayer online : source.getServer().getPlayerList().getPlayers()) {
            if (isSentBy(source, online)) {
                return online;
            }
        }
        return null;
    }

    private static boolean isSentBy(final CommandSourceStack source, final ServerPlayer player) {
        return source.withSource(player.commandSource()) == source;
    }

    MutableComponent decorate(final ChatFormatting bodyFormatting, final Component message) {
        Objects.requireNonNull(bodyFormatting, "bodyFormatting");
        Objects.requireNonNull(message, "message");
        return Component.literal(this.prefix)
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

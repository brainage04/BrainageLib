package io.github.brainage04.brainagelib.help;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.commands.CommandSourceStack;

/**
 * A mod's {@code /<mod>} help page: one heading line and one line per command, printed through the
 * mod's {@link ModFeedback}, with the root and its {@code help} child registered together.
 */
public final class HelpPage {
    private static final String DEFAULT_HEADING = "Player commands:";

    private final ModFeedback feedback;
    private final String command;
    private final List<Line> lines = new ArrayList<>();
    private String heading = DEFAULT_HEADING;

    private HelpPage(final ModFeedback feedback, final String command) {
        this.feedback = Objects.requireNonNull(feedback, "feedback");
        this.command = requireCommand(command);
    }

    /** A page printed by {@code /command} and {@code /command help}. */
    public static HelpPage create(final ModFeedback feedback, final String command) {
        return new HelpPage(feedback, command);
    }

    /** Replaces the first line; defaults to "Player commands:". */
    public HelpPage heading(final String heading) {
        final String text = Objects.requireNonNull(heading, "heading");
        if (text.isBlank()) {
            throw new IllegalArgumentException("heading must not be blank");
        }
        this.heading = text;
        return this;
    }

    /**
     * Adds one command line; the message takes {@link String#formatted} arguments and must not be
     * blank.
     */
    public HelpPage line(final String message, final Object... arguments) {
        final String text = Objects.requireNonNull(message, "message");
        if (text.isBlank()) {
            throw new IllegalArgumentException("message must not be blank");
        }
        this.lines.add(new Line(text, arguments.clone()));
        return this;
    }

    /**
     * Registers {@code /command} and {@code /command help} to print this page.
     *
     * <p>Brigadier merges this root with the mod's own {@code /command} root: the root registered
     * first keeps its {@code requires}, and the root registered last decides what {@code /command}
     * alone runs. Put permission checks on the mod's subcommands, not on its {@code /command} root,
     * so that they hold in either registration order.
     */
    public void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        Objects.requireNonNull(dispatcher, "dispatcher");
        dispatcher.register(
                literal(this.command)
                        .executes(context -> this.show(context.getSource()))
                        .then(literal("help").executes(context -> this.show(context.getSource()))));
    }

    /** Prints the heading and the lines through the mod's feedback, and returns 1. */
    public int show(final CommandSourceStack source) {
        this.feedback.neutral(source, this.heading);
        for (Line line : this.lines) {
            this.feedback.neutral(source, line.message(), line.arguments());
        }
        return 1;
    }

    private static String requireCommand(final String command) {
        final String text = Objects.requireNonNull(command, "command");
        if (text.isBlank()
                || text.startsWith("/")
                || text.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException(
                    "command must be a command name without '/' or spaces: " + command);
        }
        return text;
    }

    private record Line(String message, Object[] arguments) {}
}

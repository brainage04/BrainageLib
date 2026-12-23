package io.github.brainage04.brainagelib.help;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.commands.CommandSourceStack;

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

    public static HelpPage create(final ModFeedback feedback, final String command) {
        return new HelpPage(feedback, command);
    }

    public HelpPage heading(final String heading) {
        final String text = Objects.requireNonNull(heading, "heading");
        if (text.isBlank()) {
            throw new IllegalArgumentException("heading must not be blank");
        }
        this.heading = text;
        return this;
    }

    public HelpPage line(final String message, final Object... arguments) {
        final String text = Objects.requireNonNull(message, "message");
        if (text.isBlank()) {
            throw new IllegalArgumentException("message must not be blank");
        }
        this.lines.add(new Line(text, arguments.clone()));
        return this;
    }

    public void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        Objects.requireNonNull(dispatcher, "dispatcher");
        dispatcher.register(
                literal(this.command)
                        .executes(context -> this.show(context.getSource()))
                        .then(literal("help").executes(context -> this.show(context.getSource()))));
    }

    public int show(final CommandSourceStack source) {
        this.feedback.neutral(source, this.heading);
        final ModFeedback rest = this.feedback.withoutPrefix();
        for (Line line : this.lines) {
            rest.neutral(source, line.message(), line.arguments());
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

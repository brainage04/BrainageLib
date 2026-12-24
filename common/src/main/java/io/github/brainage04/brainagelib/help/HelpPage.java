package io.github.brainage04.brainagelib.help;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.commands.CommandSourceStack;
import org.jetbrains.annotations.Nullable;

/**
 * A mod's own help. Each command takes one line of chat, and the rest of its explanation shows when
 * a player points at it.
 */
public final class HelpPage {
    private static final String DEFAULT_HEADING = "Player commands:";
    private static final String OPERATOR_HEADING = "Operator commands:";

    private static final String DESCRIPTION = " - ";

    private final ModFeedback feedback;
    private final String command;
    private final List<Line> lines = new ArrayList<>();
    private final List<Command> operatorCommands = new ArrayList<>();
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
        this.lines.add(new Text(text, arguments.clone()));
        return this;
    }

    /** A command for every player, such as {@code /home <name>}. */
    public HelpPage command(final String usage, final String description) {
        return this.command(usage, description, null);
    }

    /** The same, with {@code details} when a player points at the command. */
    public HelpPage command(
            final String usage, final String description, final @Nullable String details) {
        this.lines.add(new Command(usage, description, details));
        return this;
    }

    /** A command that the page shows only to those who may use it, below the others. */
    public HelpPage operatorCommand(final String usage, final String description) {
        return this.operatorCommand(usage, description, null);
    }

    /** The same, with {@code details} when a player points at the command. */
    public HelpPage operatorCommand(
            final String usage, final String description, final @Nullable String details) {
        this.operatorCommands.add(new Command(usage, description, details));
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
        return this.feedback.rows(source, this.rows(source));
    }

    /** The rows that {@code source} gets, for a mod that adds lines which can change. */
    public AnswerRows rows(final CommandSourceStack source) {
        final AnswerRows rows = AnswerRows.create().heading(this.heading);
        this.lines.forEach(line -> line.addTo(rows));
        final List<Command> allowed =
                this.operatorCommands.stream().filter(command -> command.canUse(source)).toList();
        if (!allowed.isEmpty()) {
            rows.heading(OPERATOR_HEADING);
            allowed.forEach(command -> command.addTo(rows));
        }
        return rows;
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

    private sealed interface Line permits Text, Command {
        void addTo(AnswerRows rows);
    }

    private record Text(String message, Object[] arguments) implements Line {
        @Override
        public void addTo(final AnswerRows rows) {
            final String text =
                    this.arguments.length == 0
                            ? this.message
                            : this.message.formatted(this.arguments);
            final int end = text.indexOf(DESCRIPTION);
            if (text.startsWith("/") && end > 0) {
                rows.command(text.substring(0, end), text.substring(end + DESCRIPTION.length()));
            } else {
                rows.heading(text);
            }
        }
    }

    private record Command(String usage, String description, @Nullable String details)
            implements Line {
        private Command {
            if (!usage.startsWith("/") || description.isBlank()) {
                throw new IllegalArgumentException(
                        "a help line needs a command with '/' and a description: " + usage);
            }
        }

        @Override
        public void addTo(final AnswerRows rows) {
            rows.command(this.usage, this.description, this.details);
        }

        /** Asks the server's command tree, up to and with the last argument that is needed. */
        private boolean canUse(final CommandSourceStack source) {
            CommandNode<CommandSourceStack> node =
                    source.getServer().getCommands().getDispatcher().getRoot();
            for (String word : this.usage.substring(1).split(" ")) {
                if (word.startsWith("[")) {
                    return true;
                }
                final List<CommandNode<CommandSourceStack>> meant = children(node, word);
                if (meant.isEmpty()) {
                    throw new IllegalStateException(
                            "The help names an unknown command: " + this.usage);
                }
                node = meant.stream().filter(child -> child.canUse(source)).findFirst().orElse(null);
                if (node == null) {
                    return false;
                }
            }
            return true;
        }

        /** The literal {@code home}, the literals of {@code <add|remove>}, or any argument for {@code <name>}. */
        private static List<CommandNode<CommandSourceStack>> children(
                final CommandNode<CommandSourceStack> node, final String word) {
            final boolean argument = word.startsWith("<");
            final List<String> names =
                    List.of((argument ? word.substring(1, word.length() - 1) : word).split("\\|"));
            final List<CommandNode<CommandSourceStack>> named =
                    node.getChildren().stream()
                            .filter(child -> names.contains(child.getName()))
                            .toList();
            return named.isEmpty() && argument
                    ? node.getChildren().stream()
                            .filter(ArgumentCommandNode.class::isInstance)
                            .toList()
                    : named;
        }
    }
}

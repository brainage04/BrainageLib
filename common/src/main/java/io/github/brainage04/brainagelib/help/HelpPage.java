package io.github.brainage04.brainagelib.help;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.mixin.CommandBoxAccessMixin;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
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
    private final List<ILine> lines = new ArrayList<>();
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
        this.lines.add(buildable(new Text(text, arguments.clone())));
        return this;
    }

    /** A command for every player, such as {@code /home <name>}. */
    public HelpPage command(final String usage, final String description) {
        return this.command(usage, description, null);
    }

    /** The same, with {@code details} when a player points at the command. */
    public HelpPage command(
            final String usage, final String description, final @Nullable String details) {
        this.lines.add(buildable(new Command(usage, description, details)));
        return this;
    }

    /** A command that the page shows only to those who may use it, below the others. */
    public HelpPage operatorCommand(final String usage, final String description) {
        return this.operatorCommand(usage, description, null);
    }

    /** The same, with {@code details} when a player points at the command. */
    public HelpPage operatorCommand(
            final String usage, final String description, final @Nullable String details) {
        this.operatorCommands.add(buildable(new Command(usage, description, details)));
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

    /** Builds the row once, so that a bad one fails for the mod and not for a player. */
    private static <T extends ILine> T buildable(final T line) {
        line.addTo(AnswerRows.create());
        return line;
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

    private sealed interface ILine permits Text, Command {
        void addTo(AnswerRows rows);
    }

    private record Text(String message, Object[] arguments) implements ILine {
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
            implements ILine {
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

        /** Whether the server's command tree lets {@code source} use all that the usage names. */
        @SuppressWarnings("unchecked")
        private boolean canUse(final CommandSourceStack source) {
            final CommandNode<ParseContext> root =
                    ((CommandBoxAccessMixin<ParseContext>)
                                    source.getServer().getCommands().parseBox())
                            .brainagelib$dispatcher()
                            .getRoot();
            return this.canUse(
                    ParseContext.of(source), root, List.of(this.usage.substring(1).split(" ")));
        }

        private boolean canUse(
                final ParseContext context,
                final CommandNode<ParseContext> node,
                final List<String> words) {
            if (words.isEmpty()) {
                return true;
            }
            final List<CommandNode<ParseContext>> meant = children(node, words.getFirst());
            if (meant.isEmpty()) {
                // "[status]" may stand for a word that the command tree does not name.
                if (words.getFirst().startsWith("[")) {
                    return true;
                }
                throw new IllegalStateException("The help names an unknown command: " + this.usage);
            }
            final List<String> rest = words.subList(1, words.size());
            return meant.stream()
                    .allMatch(child -> child.canUse(context) && this.canUse(context, child, rest));
        }

        /**
         * The literal {@code home}, the literals of {@code <add|remove>}, or any argument for
         * {@code <name>}.
         */
        private static List<CommandNode<ParseContext>> children(
                final CommandNode<ParseContext> node, final String word) {
            final boolean argument = word.startsWith("<") || word.startsWith("[");
            final List<String> names =
                    List.of((argument ? word.substring(1, word.length() - 1) : word).split("\\|"));
            final List<CommandNode<ParseContext>> named =
                    node.getChildren().stream()
                            .filter(child -> names.contains(child.getName()))
                            .toList();
            if (!argument || named.size() == names.size()) {
                return named;
            }
            // A name in the usage that the tree does not know stands for one of its arguments.
            return Stream.concat(
                            named.stream(),
                            node.getChildren().stream()
                                    .filter(ArgumentCommandNode.class::isInstance)
                                    .filter(child -> !named.contains(child)))
                    .toList();
        }
    }
}

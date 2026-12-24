package io.github.brainage04.brainagelib.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.permissions.PermissionSet;
import org.jetbrains.annotations.Nullable;

/** Checks how a mod answers its commands: with one click, and with rows that BrainageLib built. */
public final class CommandAnswers {
    /** A name and its value, as in {@code Ore Limit: 128}. */
    private static final Pattern ROW = Pattern.compile("[^:.]+(: )\\S.*");

    /** The same in a sentence, as in {@code Vein Mining is enabled.} */
    private static final Pattern STATE = Pattern.compile(".* is (enabled|disabled|[0-9.]+)\\.?");

    private static final Pattern PREFIX = Pattern.compile("^\\[[^]]+] ");

    private CommandAnswers() {}

    /**
     * Runs each of {@code commands} once as {@code player}, with every permission. Fails when one
     * does not click exactly once, when it sends no message, when it shows names and values
     * without {@link AnswerRows}, or when a command below {@code roots} is missing from the list.
     */
    public static void check(
            final GameTestPlayer player, final Set<String> roots, final List<String> commands) {
        final Commands server = player.player().level().getServer().getCommands();
        final CommandDispatcher<CommandSourceStack> dispatcher = server.getDispatcher();
        final Map<CommandNode<CommandSourceStack>, String> missing = new IdentityHashMap<>();
        for (String root : roots) {
            addExecutable(dispatcher.getRoot().getChild(root), root, missing);
        }
        final List<String> wrong = new ArrayList<>();
        final List<String> uncoloured = new ArrayList<>();
        for (String command : commands) {
            final CommandSourceStack source =
                    player.player()
                            .createCommandSourceStack()
                            .withPermission(PermissionSet.ALL_PERMISSIONS);
            final var nodes = dispatcher.parse(command, source).getContext().getNodes();
            if (!nodes.isEmpty()) {
                missing.remove(nodes.getLast().getNode());
            }
            player.clearMessages();
            server.performPrefixedCommand(source, command);
            if (player.clicks() != 1 || player.messages().isEmpty()) {
                wrong.add(
                        "/"
                                + command
                                + ": "
                                + player.clicks()
                                + " clicks, "
                                + player.messageTexts());
            }
            final List<List<Run>> lines =
                    player.messages().stream().flatMap(answer -> lines(answer).stream()).toList();
            for (List<Run> line : lines) {
                if (!hasSharedColours(line, lines.size() > 1)) {
                    uncoloured.add("/" + command + ": " + text(line));
                }
            }
        }
        if (!uncoloured.isEmpty()) {
            throw new AssertionError("Build these lines with AnswerRows: " + uncoloured);
        }
        if (!wrong.isEmpty()) {
            throw new AssertionError("Expected one click for each answer, got " + wrong);
        }
        if (!missing.isEmpty()) {
            throw new AssertionError(
                    "The list lacks these commands: " + missing.values().stream().sorted().toList());
        }
    }

    /** Text of one colour. */
    private record Run(@Nullable TextColor colour, String text) {
        private boolean is(final ChatFormatting format) {
            return TextColor.fromLegacyFormat(format).equals(this.colour);
        }
    }

    private static List<List<Run>> lines(final Component message) {
        final List<List<Run>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        message.visit(
                (style, text) -> {
                    final String[] parts = text.split("\n", -1);
                    for (int part = 0; part < parts.length; part++) {
                        if (part > 0) {
                            lines.add(new ArrayList<>());
                        }
                        if (!parts[part].isEmpty()) {
                            lines.getLast().add(new Run(style.getColor(), parts[part]));
                        }
                    }
                    return Optional.empty();
                },
                Style.EMPTY);
        return lines;
    }

    private static String text(final List<Run> line) {
        return line.stream().map(Run::text).collect(Collectors.joining());
    }

    /** One-line answers stay whole: green for a success, red for an error, yellow for the rest. */
    private static boolean hasSharedColours(final List<Run> line, final boolean severalLines) {
        final String whole = text(line);
        final Matcher prefix = PREFIX.matcher(whole);
        final int start = prefix.find() ? prefix.end() : 0;
        final String body = whole.substring(start);
        if (body.isEmpty()) {
            return true;
        }
        final Run first = at(line, start);
        // A line that starts with a command is a line of a help page.
        if (first.is(ChatFormatting.GREEN)
                || first.is(ChatFormatting.RED)
                || first.is(ChatFormatting.AQUA)) {
            return true;
        }
        final Matcher row = ROW.matcher(body);
        if (row.matches()) {
            final Run value = at(line, start + row.end(1));
            return at(line, start + row.start(1)).is(ChatFormatting.GRAY)
                    && !value.is(ChatFormatting.YELLOW)
                    && !value.is(ChatFormatting.GRAY);
        }
        return !first.is(ChatFormatting.YELLOW)
                || !severalLines && !STATE.matcher(body).matches();
    }

    private static Run at(final List<Run> line, final int index) {
        int end = 0;
        for (Run run : line) {
            end += run.text().length();
            if (index < end) {
                return run;
            }
        }
        return line.getLast();
    }

    private static void addExecutable(
            final CommandNode<CommandSourceStack> node,
            final String path,
            final Map<CommandNode<CommandSourceStack>, String> executable) {
        if (node.getCommand() != null) {
            executable.put(node, path);
        }
        for (CommandNode<CommandSourceStack> child : node.getChildren()) {
            addExecutable(child, path + " " + child.getUsageText(), executable);
        }
    }
}

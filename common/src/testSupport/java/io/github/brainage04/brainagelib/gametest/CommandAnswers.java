package io.github.brainage04.brainagelib.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.ContextChain;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import io.github.brainage04.brainagelib.mixin.CommandBoxAccessMixin;
import io.github.brainage04.brainagelib.mixin.ParseBoxResultAccessMixin;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.ParseContext;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.permissions.PermissionSet;

/** Checks how a mod answers its commands: with one click, and with rows that BrainageLib built. */
public final class CommandAnswers {
    /** A name and its value, as in {@code Ore Limit: 128}. */
    private static final Pattern ROW = Pattern.compile("[^:.]+: \\S.*");

    /** One of the pairs of a row, with its note and its command. */
    private static final Pattern CELL =
            Pattern.compile(
                    "(?<name>[^:]+: )(?<value>\\S.*?)(?<note> \\([^()]*\\))?(?<link> /\\S.*)?");

    private static final String CELL_GAP = "   ";
    private static final String ARROW = "\u2192 ";

    /** The same in a sentence, as in {@code Vein Mining is enabled.} */
    private static final Pattern STATE =
            Pattern.compile(".* is (now )?(?<value>enabled|disabled|On|Off)\\.?");

    private static final Pattern NUMBER_STATE = Pattern.compile(".* is (now )?[0-9.]+");

    private static final Pattern OLD_STATE = Pattern.compile(" is (now )?(enabled|disabled)\\b");

    private static final Pattern ENTRY =
            Pattern.compile("-(?<text> .*?)(?<id> \\([^()]*\\))?(?<links>( \\[[^]]+])*)");

    private static final Pattern PREFIX = Pattern.compile("^\\[[^]]+] ");
    private static final Pattern LINKS = Pattern.compile("\\[[^]]+]( \\[[^]]+])*");

    private CommandAnswers() {}

    /**
     * Parses and runs {@code command} on {@code source}'s server, returning the command's result or
     * throwing on syntax or permission failure.
     */
    public static int execute(final CommandSourceStack source, final String command)
            throws CommandSyntaxException {
        final ParseBox.Result parsed =
                source.getServer().getCommands().parseBox().parse(command, ParseContext.of(source));
        final ContextChain<CommandSourceStack> chain = parsed.unpack();
        return chain.executeAll(source, (context, success, result) -> {});
    }

    /**
     * Runs each of {@code commands} once as {@code player}, with every permission. Fails when one
     * does not click exactly once, when it sends no message, when it shows names and values without
     * {@code AnswerRows}, or when a command below {@code roots} is missing from the list.
     */
    @SuppressWarnings("unchecked")
    public static void check(
            final GameTestPlayer player, final Set<String> roots, final List<String> commands) {
        final Commands server = player.player().level().getServer().getCommands();
        final ParseBox parseBox = server.parseBox();
        final CommandDispatcher<ParseContext> dispatcher =
                ((CommandBoxAccessMixin<ParseContext>) parseBox).brainagelib$dispatcher();
        final Map<CommandNode<ParseContext>, String> missing = new IdentityHashMap<>();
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
            final var nodes =
                    ((ParseBoxResultAccessMixin) parseBox.parse(command, ParseContext.of(source)))
                            .brainagelib$parseResults()
                            .getContext()
                            .getNodes();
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
            unsharedLines(player.messages())
                    .forEach(line -> uncoloured.add("/" + command + ": " + line));
        }
        if (!uncoloured.isEmpty()) {
            throw new AssertionError("Build these lines with AnswerRows: " + uncoloured);
        }
        if (!wrong.isEmpty()) {
            throw new AssertionError("Expected one click for each answer, got " + wrong);
        }
        if (!missing.isEmpty()) {
            throw new AssertionError(
                    "The list lacks these commands: "
                            + missing.values().stream().sorted().toList());
        }
    }

    /** The lines of one answer that do not have the colours of {@code AnswerRows}. */
    public static List<String> unsharedLines(final List<Component> answer) {
        final Set<String> settings = new HashSet<>();
        final Set<String> gameNames = new HashSet<>();
        for (Component message : answer) {
            addNames(message, key -> key.startsWith("config."), settings);
            // chat.square_brackets is an item (ItemStack.getDisplayName).
            addNames(
                    message,
                    key -> key.startsWith("enchantment.") || key.equals("chat.square_brackets"),
                    gameNames);
        }
        final List<Line> lines =
                answer.stream().flatMap(message -> lines(message).stream()).toList();
        return IntStream.range(0, lines.size())
                .filter(index -> !hasSharedColours(lines.get(index), settings, gameNames))
                .filter(index -> !isOldSide(lines, index))
                .mapToObj(index -> lines.get(index).text().toString())
                .toList();
    }

    /** Whether the new side of a change that is too long for one line follows. */
    private static boolean isOldSide(final List<Line> lines, final int index) {
        final Line line = lines.get(index);
        return index + 1 < lines.size()
                && lines.get(index + 1).text().indexOf(ARROW) == 0
                && line.is(0, line.text().length(), ChatFormatting.GRAY);
    }

    /** A line of chat with the colour of each of its characters. */
    private record Line(StringBuilder text, List<Optional<TextColor>> colours) {
        private boolean is(final int from, final int to, final ChatFormatting... colours) {
            final List<TextColor> expected =
                    Stream.of(colours).map(TextColor::fromLegacyFormat).toList();
            for (int index = from; index < to; index++) {
                if (this.text.charAt(index) != ' '
                        && !this.colours.get(index).filter(expected::contains).isPresent()) {
                    return false;
                }
            }
            return true;
        }
    }

    private static List<Line> lines(final Component message) {
        final List<Line> lines = new ArrayList<>();
        lines.add(new Line(new StringBuilder(), new ArrayList<>()));
        message.visitWithoutResult(
                (style, text) -> {
                    for (char character : text.toCharArray()) {
                        if (character == '\n') {
                            lines.add(new Line(new StringBuilder(), new ArrayList<>()));
                        } else {
                            lines.getLast().text().append(character);
                            lines.getLast().colours().add(Optional.ofNullable(style.getColor()));
                        }
                    }
                    return Optional.empty();
                },
                Style.EMPTY);
        return lines;
    }

    private static boolean hasSharedColours(
            final Line line, final Set<String> settings, final Set<String> gameNames) {
        final Matcher prefix = PREFIX.matcher(line.text());
        final int start =
                prefix.find() && line.is(0, prefix.end(), ChatFormatting.GRAY) ? prefix.end() : 0;
        final int end = line.text().length();
        final String body = line.text().substring(start);
        if (body.isEmpty()) {
            return true;
        }
        final boolean setting =
                settings.stream()
                        .anyMatch(
                                name ->
                                        body.startsWith(name + ":")
                                                && body.length() > name.length() + 1);
        if (line.is(start, start + 1, ChatFormatting.GREEN)
                || line.is(start, start + 1, ChatFormatting.RED)) {
            final boolean oldWords =
                    settings.stream()
                            .anyMatch(
                                    name ->
                                            body.startsWith(name)
                                                    && OLD_STATE
                                                            .matcher(body)
                                                            .region(name.length(), body.length())
                                                            .lookingAt());
            return !setting && !oldWords && hasSentenceColours(line, start, end, gameNames);
        }
        final int arrow = body.indexOf(ARROW);
        if (arrow >= 0) {
            final int after = start + arrow + ARROW.length();
            if (line.is(start, after, ChatFormatting.GRAY)) {
                return line.is(after, end, ChatFormatting.WHITE);
            }
        }
        final Matcher entry = ENTRY.matcher(body);
        if (entry.matches()) {
            final int id = start + entry.end("text");
            final int links = start + entry.start("links");
            return line.is(start, start + 1, ChatFormatting.GRAY)
                    && line.is(start + 1, id, ChatFormatting.WHITE)
                    && line.is(id, links, ChatFormatting.WHITE, ChatFormatting.GRAY)
                    && line.is(links, end, ChatFormatting.AQUA);
        }
        if (body.endsWith(":")) {
            return line.is(start, end, ChatFormatting.GRAY);
        }
        if (LINKS.matcher(body).matches()) {
            return line.is(start, end, ChatFormatting.AQUA);
        }
        final int description = body.indexOf(" - ");
        if (body.startsWith("/") && description > 0) {
            return line.is(start, start + description, ChatFormatting.AQUA)
                    && line.is(start + description, end, ChatFormatting.WHITE);
        }
        if (setting || ROW.matcher(body).matches()) {
            int cell = start;
            for (String text : body.split(CELL_GAP, -1)) {
                if (!hasCellColours(line, cell, text)) {
                    return false;
                }
                cell += text.length() + CELL_GAP.length();
            }
            return true;
        }
        // A change and a number have rows of their own.
        if (arrow >= 0 || NUMBER_STATE.matcher(body).matches()) {
            return false;
        }
        final Matcher state = STATE.matcher(body);
        return !line.is(start, start + 1, ChatFormatting.YELLOW)
                && (!state.matches()
                        || hasValueColour(
                                line,
                                start + state.start("value"),
                                start + state.end("value"),
                                state.group("value")));
    }

    /**
     * One colour, that of the first character. After "is" or "is now", On and Off have theirs, an
     * ID is grey, and items and enchantments have the colours of the game.
     */
    private static boolean hasSentenceColours(
            final Line line, final int start, final int end, final Set<String> gameNames) {
        final ChatFormatting colour =
                line.is(start, start + 1, ChatFormatting.GREEN)
                        ? ChatFormatting.GREEN
                        : ChatFormatting.RED;
        final String names =
                gameNames.stream()
                        // The regex takes the first match, and "II" is also in "III".
                        .sorted(Comparator.comparingInt(String::length).reversed())
                        .map(Pattern::quote)
                        .collect(Collectors.joining("|"));
        final Matcher other =
                Pattern.compile(
                                "(?<on>(?<=\\bis (now )?)On\\b)|(?<off>(?<=\\bis (now )?)Off\\b)|(?<id> \\([^()]+\\))"
                                        + (names.isEmpty() ? "" : "|" + names))
                        .matcher(line.text())
                        .region(start, end);
        int from = start;
        while (other.find()) {
            if (!line.is(from, other.start(), colour)
                    || other.group("on") != null
                            && !line.is(other.start(), other.end(), ChatFormatting.GREEN)
                    || other.group("off") != null
                            && !line.is(other.start(), other.end(), ChatFormatting.RED)
                    || other.group("id") != null
                            && !line.is(other.start(), other.end(), colour, ChatFormatting.GRAY)) {
                return false;
            }
            from = other.end();
        }
        return line.is(from, end, colour);
    }

    /** The parts of a message with a translation key that {@code keys} accepts. */
    private static void addNames(
            final Component message, final Predicate<String> keys, final Set<String> names) {
        if (message.getContents() instanceof TranslatableContents name
                && keys.test(name.getKey())) {
            names.add(MutableComponent.create(name).getString());
        }
        message.getSiblings().forEach(sibling -> addNames(sibling, keys, names));
    }

    private static boolean hasCellColours(final Line line, final int start, final String text) {
        final Matcher cell = CELL.matcher(text);
        if (!cell.matches()) {
            return false;
        }
        return line.is(start, start + cell.end("name"), ChatFormatting.GRAY)
                && hasValueColour(
                        line,
                        start + cell.start("value"),
                        start + cell.end("value"),
                        cell.group("value"))
                && (cell.group("note") == null
                        || line.is(
                                start + cell.start("note"),
                                start + cell.end("note"),
                                ChatFormatting.WHITE,
                                ChatFormatting.GRAY))
                && (cell.group("link") == null
                        || line.is(
                                start + cell.start("link"),
                                start + cell.end("link"),
                                ChatFormatting.AQUA));
    }

    /** On green, Off red, a command aqua and any other value white. */
    private static boolean hasValueColour(
            final Line line, final int from, final int to, final String value) {
        return switch (value) {
            case "enabled", "disabled" -> false;
            case "On" -> line.is(from, to, ChatFormatting.GREEN);
            case "Off" -> line.is(from, to, ChatFormatting.RED);
            default ->
                    line.is(
                            from,
                            to,
                            value.startsWith("/") ? ChatFormatting.AQUA : ChatFormatting.WHITE);
        };
    }

    private static void addExecutable(
            final CommandNode<ParseContext> node,
            final String path,
            final Map<CommandNode<ParseContext>, String> executable) {
        if (node.getCommand() != null) {
            executable.put(node, path);
        }
        for (CommandNode<ParseContext> child : node.getChildren()) {
            addExecutable(child, path + " " + child.getUsageText(), executable);
        }
    }
}

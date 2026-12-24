package io.github.brainage04.brainagelib.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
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

    /** The same in a sentence, as in {@code Vein Mining is enabled.} */
    private static final Pattern STATE =
            Pattern.compile(".* is (enabled|disabled|On|Off|[0-9.]+)\\.?");

    private static final Pattern ENTRY = Pattern.compile("-(?<text> .*?)(?<id> \\([^()]*\\))?(?<links>( \\[[^]]+])*)");

    private static final Pattern PREFIX = Pattern.compile("^\\[[^]]+] ");
    /** An item, as {@code ItemStack.getDisplayName} writes it. */
    private static final Pattern BRACKETED = Pattern.compile("\\[[^]]+]");
    private static final Pattern LINKS = Pattern.compile("\\[[^]]+]( \\[[^]]+])*");

    private CommandAnswers() {}

    /**
     * Runs each of {@code commands} once as {@code player}, with every permission. Fails when one
     * does not click exactly once, when it sends no message, when it shows names and values
     * without {@code AnswerRows}, or when a command below {@code roots} is missing from the list.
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
                    "The list lacks these commands: " + missing.values().stream().sorted().toList());
        }
    }

    /** The lines of one answer that do not have the colours of {@code AnswerRows}. */
    public static List<String> unsharedLines(final List<Component> answer) {
        final Set<String> settings = new HashSet<>();
        answer.forEach(message -> addSettings(message, settings));
        final List<Line> lines =
                answer.stream().flatMap(message -> lines(message).stream()).toList();
        return lines.stream()
                .filter(line -> !hasSharedColours(line, lines.size() > 1, settings))
                .map(line -> line.text().toString())
                .toList();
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
        message.visit(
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
            final Line line, final boolean severalLines, final Set<String> settings) {
        final Matcher prefix = PREFIX.matcher(line.text());
        final int start =
                prefix.find() && line.is(0, prefix.end(), ChatFormatting.GRAY) ? prefix.end() : 0;
        final int end = line.text().length();
        final String body = line.text().substring(start);
        if (body.isEmpty()) {
            return true;
        }
        final boolean setting = settings.stream().anyMatch(name -> body.startsWith(name + ":"));
        if (line.is(start, start + 1, ChatFormatting.GREEN)
                || line.is(start, start + 1, ChatFormatting.RED)) {
            return !setting && hasSentenceColours(line, start, end);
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
        return !line.is(start, start + 1, ChatFormatting.YELLOW)
                || !severalLines && !STATE.matcher(body).matches();
    }

    /** On, Off and grey IDs keep their colour in a sentence, and items their rarity's. */
    private static boolean hasSentenceColours(final Line line, final int start, final int end) {
        final Matcher item = BRACKETED.matcher(line.text()).region(start, end);
        int from = start;
        while (item.find()) {
            if (!isSentence(line, from, item.start())) {
                return false;
            }
            from = item.end();
        }
        return isSentence(line, from, end);
    }

    private static boolean isSentence(final Line line, final int from, final int to) {
        return line.is(
                from, to, ChatFormatting.GREEN, ChatFormatting.RED, ChatFormatting.GRAY);
    }

    /** The names of settings in a message, which mods send by their translation key. */
    private static void addSettings(final Component message, final Set<String> settings) {
        if (message.getContents() instanceof TranslatableContents name
                && name.getKey().startsWith("config.")) {
            settings.add(MutableComponent.create(name).getString());
        }
        message.getSiblings().forEach(sibling -> addSettings(sibling, settings));
    }

    private static boolean hasCellColours(final Line line, final int start, final String text) {
        final Matcher cell = CELL.matcher(text);
        if (!cell.matches()) {
            return false;
        }
        final String value = cell.group("value");
        final ChatFormatting valueColour =
                switch (value) {
                    case "On" -> ChatFormatting.GREEN;
                    case "Off" -> ChatFormatting.RED;
                    default ->
                            value.startsWith("/") ? ChatFormatting.AQUA : ChatFormatting.WHITE;
                };
        return line.is(start, start + cell.end("name"), ChatFormatting.GRAY)
                && line.is(start + cell.start("value"), start + cell.end("value"), valueColour)
                && (cell.group("note") == null
                        || line.is(
                                start + cell.start("note"),
                                start + cell.end("note"),
                                ChatFormatting.WHITE))
                && (cell.group("link") == null
                        || line.is(
                                start + cell.start("link"),
                                start + cell.end("link"),
                                ChatFormatting.AQUA));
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

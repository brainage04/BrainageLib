package io.github.brainage04.brainagelib.feedback;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

/**
 * An answer of several lines, or one with a name and its value. Every mod's answers get their
 * colours here: names grey, values white, On green, Off red and what a player can click aqua. Send
 * it with {@link ModFeedback#rows}.
 */
public final class AnswerRows {
    private static final String CELL_GAP = "   ";
    private static final String ARROW = "\u2192 ";
    private static final String NAME_GAP = ", ";

    /**
     * Characters that fit the chat's default width of 320 pixels, whose widest letters take 6. The
     * game starts what it wraps with a space, so longer rows are broken here.
     */
    private static final int LINE_LENGTH = 53;

    private final List<Line> lines = new ArrayList<>();

    private AnswerRows() {}

    public static AnswerRows create() {
        return new AnswerRows();
    }

    /** One line of {@code name: value} pairs. */
    public AnswerRows row(final Cell... cells) {
        final MutableComponent line = Component.empty();
        for (int index = 0; index < cells.length; index++) {
            if (index > 0) {
                line.append(CELL_GAP);
            }
            line.append(cells[index].text());
        }
        return this.add(line);
    }

    /** A line above others, such as the title of a list. */
    public AnswerRows heading(final Component text) {
        return this.add(text.copy().withStyle(ChatFormatting.GRAY));
    }

    public AnswerRows heading(final String text) {
        return this.heading(Component.literal(text));
    }

    /** A sentence, such as what follows from the lines above it. */
    public AnswerRows text(final Component text) {
        return this.add(Component.empty().append(text).withStyle(ChatFormatting.WHITE));
    }

    public AnswerRows text(final String text) {
        return this.text(Component.literal(text));
    }

    /**
     * What something was and what it is now. The new side is the white one. It gets a line of its
     * own when both do not fit one.
     */
    public AnswerRows change(final Component before, final Component after) {
        final int length =
                before.getString().length() + 1 + ARROW.length() + after.getString().length();
        return this.add(
                room ->
                        Component.empty()
                                .append(
                                        Component.empty()
                                                .append(before)
                                                .append(length > room ? "\n" : " ")
                                                .append(ARROW)
                                                .withStyle(ChatFormatting.GRAY))
                                .append(
                                        Component.empty()
                                                .append(after)
                                                .withStyle(ChatFormatting.WHITE)),
                List.of());
    }

    /** A list of names in as many lines as it needs, broken between two names. */
    public AnswerRows names(final List<? extends Component> names) {
        return this.add(room -> brokenBetween(names, room), List.of());
    }

    private static Component brokenBetween(
            final List<? extends Component> names, final int firstRoom) {
        final MutableComponent text = Component.empty().withStyle(ChatFormatting.WHITE);
        int length = LINE_LENGTH - firstRoom;
        for (int index = 0; index < names.size(); index++) {
            final Component name = names.get(index);
            final int added = name.getString().length() + NAME_GAP.length();
            if (index > 0) {
                final boolean fits = length + added <= LINE_LENGTH;
                text.append(fits ? NAME_GAP : NAME_GAP.strip() + "\n");
                length = fits ? length : 0;
            }
            text.append(name);
            length += added;
        }
        return text;
    }

    /** One entry of a list, with what a player can do with it. */
    public AnswerRows entry(final Component text, final Link... links) {
        return this.add(
                Component.literal("- ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.empty().append(text).withStyle(ChatFormatting.WHITE)),
                List.of(links));
    }

    /** What a command does. A click puts the part of it before any argument in the chat box. */
    public AnswerRows command(final String usage, final String description) {
        return this.command(usage, description, null);
    }

    /** The same, with {@code details} when a player points at the command. */
    public AnswerRows command(
            final String usage, final String description, final @Nullable String details) {
        final String row = usage + description;
        if (row.indexOf('\n') >= 0 || row.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("a command row is one line: " + row);
        }
        final String typed = typed(usage);
        final MutableComponent command = suggest(usage, typed);
        if (details != null) {
            final Component hover =
                    Component.literal(details + "\n")
                            .append(
                                    Component.literal(typed.strip())
                                            .withStyle(ChatFormatting.AQUA));
            command.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)));
        }
        return this.add(
                Component.empty()
                        .append(command)
                        .append(
                                Component.literal(" - " + description)
                                        .withStyle(ChatFormatting.WHITE)));
    }

    /** One line of clickable words. Only a player gets it. */
    public AnswerRows links(final List<Link> links) {
        return links.isEmpty() ? this : this.add((IntFunction<Component>) null, links);
    }

    /** The first line shares its room with the {@code prefix} characters of the mod's name. */
    List<Component> lines(final boolean forPlayer, final int prefix) {
        final List<Component> shown = new ArrayList<>();
        for (final Line line : this.lines) {
            if (forPlayer || line.text() != null) {
                final int room = shown.isEmpty() ? LINE_LENGTH - prefix : LINE_LENGTH;
                shown.add(forPlayer ? line.withLinks(room) : line.text().apply(room));
            }
        }
        return shown;
    }

    private AnswerRows add(final Component text) {
        return this.add(text, List.of());
    }

    private AnswerRows add(final Component text, final List<Link> links) {
        return this.add(_ -> text, links);
    }

    private AnswerRows add(
            final @Nullable IntFunction<Component> text, final List<Link> links) {
        this.lines.add(new Line(text, links));
        return this;
    }

    private static String typed(final String usage) {
        final int argument = usage.replace('[', '<').indexOf('<');
        return argument < 0 ? usage : usage.substring(0, argument);
    }

    static MutableComponent suggest(final String label, final String command) {
        return clickable(label, command, new ClickEvent.SuggestCommand(command));
    }

    private static MutableComponent clickable(
            final String label, final String hint, final ClickEvent click) {
        return Component.literal(label)
                .withStyle(
                        style ->
                                style.withColor(ChatFormatting.AQUA)
                                        .withClickEvent(click)
                                        .withHoverEvent(
                                                new HoverEvent.ShowText(
                                                        Component.literal(hint.strip()))));
    }

    /** A line's text for the characters that fit it, and what a player can click after it. */
    private record Line(@Nullable IntFunction<Component> text, List<Link> links) {
        private Component withLinks(final int room) {
            final MutableComponent line = Component.empty();
            if (this.text != null) {
                line.append(this.text.apply(room));
            }
            for (int index = 0; index < this.links.size(); index++) {
                if (index > 0 || this.text != null) {
                    line.append(" ");
                }
                line.append(this.links.get(index).text());
            }
            return line;
        }
    }

    /** A clickable word in brackets. */
    public record Link(Component text) {
        /** Runs {@code command} at once. */
        public static Link run(final String label, final String command) {
            return new Link(
                    clickable("[" + label + "]", command, new ClickEvent.RunCommand(command)));
        }

        /** The same, with {@code hint} instead of the command when a player points at it. */
        public static Link run(final String label, final String command, final String hint) {
            return new Link(clickable("[" + label + "]", hint, new ClickEvent.RunCommand(command)));
        }

        /** Puts {@code command} in the chat box, for the player to finish. */
        public static Link suggest(final String label, final String command) {
            return new Link(AnswerRows.suggest("[" + label + "]", command));
        }
    }

    /** A name and its value. */
    public static final class Cell {
        private final MutableComponent text;
        private @Nullable Component hint;
        private @Nullable String command;

        private Cell(final Component name, final Component value) {
            this.text =
                    Component.empty()
                            .append(
                                    Component.empty()
                                            .append(Objects.requireNonNull(name, "name"))
                                            .append(": ")
                                            .withStyle(ChatFormatting.GRAY))
                            .append(value);
        }

        public static Cell of(final Component name, final Component value) {
            return new Cell(name, Component.empty().append(value).withStyle(ChatFormatting.WHITE));
        }

        public static Cell of(final Component name, final Object value) {
            return of(name, Component.literal(value.toString()));
        }

        public static Cell onOff(final Component name, final boolean on) {
            return new Cell(name, AnswerRows.onOff(on));
        }

        /** Adds {@code (note)} after the value. */
        public Cell note(final String note) {
            this.text.append(Component.literal(" (" + note + ")").withStyle(ChatFormatting.WHITE));
            return this;
        }

        /** A command as the value, which a click puts in the chat box. */
        public static Cell link(final Component name, final String command) {
            return new Cell(name, AnswerRows.suggest(command, command));
        }

        /** Adds a command after the value, which a click puts in the chat box. */
        public Cell link(final String command) {
            this.text.append(" ").append(AnswerRows.suggest(command, command));
            return this;
        }

        /** Explains the value when a player points at it. */
        public Cell hint(final Component hint) {
            this.hint = hint;
            return this;
        }

        public Cell hint(final String hint) {
            return this.hint(Component.literal(hint));
        }

        /** Puts {@code command}, which changes the value, in the chat box on a click. */
        public Cell command(final String command) {
            this.command = command;
            return this;
        }

        private Component text() {
            final MutableComponent hover = Component.empty();
            if (this.hint != null) {
                hover.append(this.hint);
            }
            if (this.command != null) {
                this.text.withStyle(
                        style -> style.withClickEvent(new ClickEvent.SuggestCommand(this.command)));
                hover.append(this.hint == null ? "" : "\n")
                        .append(
                                Component.literal(this.command.strip())
                                        .withStyle(ChatFormatting.AQUA));
            }
            if (this.hint != null || this.command != null) {
                this.text.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)));
            }
            return this.text;
        }
    }

    /**
     * A name with the ID that a player types for it, as in {@code Iron Ore (minecraft:iron_ore)}.
     */
    public static MutableComponent withId(final Component name, final String id) {
        return Component.empty()
                .append(name)
                .append(Component.literal(" (" + id + ")").withStyle(ChatFormatting.GRAY));
    }

    /** A sentence such as {@code Hunger is now Off.}, with the word in its colour. */
    public static MutableComponent nowOnOff(final Component name, final boolean on) {
        return Component.empty().append(name).append(" is now ").append(onOff(on)).append(".");
    }

    /** The word for a setting that is on or off. */
    public static Component onOff(final boolean on) {
        return on
                ? Component.literal("On").withStyle(ChatFormatting.GREEN)
                : Component.literal("Off").withStyle(ChatFormatting.RED);
    }
}

package io.github.brainage04.brainagelib.help;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ServerModHelpRegistry {
    private static final ModFeedback FEEDBACK = ModFeedback.create("BrainageLib");
    private static final Map<String, ServerModHelpEntry> ENTRIES = new LinkedHashMap<>();

    private ServerModHelpRegistry() {}

    public static synchronized void register(final ServerModHelpEntry entry) {
        Objects.requireNonNull(entry, "entry");
        final ServerModHelpEntry previous = ENTRIES.putIfAbsent(entry.modId(), entry);
        if (previous != null && !previous.equals(entry)) {
            throw new IllegalStateException("Help is already registered for mod " + entry.modId());
        }
    }

    public static synchronized boolean unregister(final ServerModHelpEntry entry) {
        Objects.requireNonNull(entry, "entry");
        return ENTRIES.remove(entry.modId(), entry);
    }

    public static synchronized List<ServerModHelpEntry> entries() {
        final List<ServerModHelpEntry> entries = new ArrayList<>(ENTRIES.values());
        entries.sort(
                Comparator.comparing(
                        ServerModHelpEntry::displayName, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(entries);
    }

    public static int showHelp(final CommandSourceStack source) {
        final List<ServerModHelpEntry> entries = entries();
        if (entries.isEmpty()) {
            FEEDBACK.neutral(source, "No mods have registered help.");
            return 1;
        }
        final AnswerRows rows = AnswerRows.create().heading("Installed mods:");
        for (ServerModHelpEntry entry : entries) {
            final AnswerRows.Cell cell =
                    AnswerRows.Cell.of(Component.literal(entry.displayName()), entry.description());
            if (entry.helpCommand() != null) {
                cell.link(entry.helpCommand());
            }
            rows.row(cell);
        }
        return FEEDBACK.rows(source, rows);
    }

    /**
     * Refuses to start when a registered mod's help or config command is absent from the server's
     * command tree, so that a wrong command is caught when the server starts rather than in a chat
     * answer.
     */
    public static void validateCommands(final CommandDispatcher<CommandSourceStack> dispatcher) {
        validateCommands(dispatcher, entries());
    }

    public static void validateCommands(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final List<ServerModHelpEntry> entries) {
        Objects.requireNonNull(dispatcher, "dispatcher");
        Objects.requireNonNull(entries, "entries");
        for (final ServerModHelpEntry entry : entries) {
            validateCommand(dispatcher, entry.modId(), "help", entry.helpCommand());
            validateCommand(dispatcher, entry.modId(), "config", entry.adminConfigCommand());
        }
    }

    private static void validateCommand(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final String modId,
            final String kind,
            final String command) {
        if (command == null) {
            return;
        }
        CommandNode<CommandSourceStack> node = dispatcher.getRoot();
        final StringBuilder path = new StringBuilder();
        for (final String word : command.substring(1).split(" ")) {
            if (node.getRedirect() != null) {
                node = node.getRedirect();
            }
            node = node.getChild(word);
            path.append(path.isEmpty() ? '/' : ' ').append(word);
            if (node == null) {
                throw new IllegalStateException(
                        "The "
                                + kind
                                + " command of mod "
                                + modId
                                + " is "
                                + command
                                + ", but "
                                + path
                                + " is not registered on this server");
            }
        }
        if (node.getCommand() == null && node.getRedirect() == null) {
            throw new IllegalStateException(
                    "The "
                            + kind
                            + " command of mod "
                            + modId
                            + " is "
                            + command
                            + ", but "
                            + path
                            + " does not execute a command on this server");
        }
    }

    public static int showAdminConfig(final CommandSourceStack source) {
        final List<ServerModHelpEntry> configurable =
                entries().stream().filter(entry -> entry.adminConfigCommand() != null).toList();
        if (configurable.isEmpty()) {
            FEEDBACK.neutral(source, "No installed mods expose an admin config command.");
            return 1;
        }
        final AnswerRows rows = AnswerRows.create().heading("Operator configuration commands:");
        for (ServerModHelpEntry entry : configurable) {
            rows.row(
                    AnswerRows.Cell.link(
                            Component.literal(entry.displayName()), entry.adminConfigCommand()));
        }
        return FEEDBACK.rows(source, rows);
    }

    /** What a player sees on a first join, with clickable words under the names of the mods. */
    public static Component firstJoinMessage(final boolean operator) {
        final List<ServerModHelpEntry> entries = entries();
        final StringBuilder uses = new StringBuilder("This server uses ");
        for (int index = 0; index < entries.size(); index++) {
            if (index > 0) {
                uses.append(index == entries.size() - 1 ? " and " : ", ");
            }
            uses.append(entries.get(index).displayName());
        }
        final MutableComponent message =
                Component.empty()
                        .append(Component.literal("[BrainageLib] ").withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(uses + ".\n").withStyle(ChatFormatting.WHITE))
                        .append(AnswerRows.Link.run("Show commands", "/brainagelib help").text());
        if (operator && entries.stream().anyMatch(entry -> entry.adminConfigCommand() != null)) {
            message.append(" ")
                    .append(AnswerRows.Link.run("Server settings", "/brainagelib config").text());
        }
        return message;
    }
}

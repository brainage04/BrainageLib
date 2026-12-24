package io.github.brainage04.brainagelib.help;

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
            rows.row(
                    AnswerRows.Cell.of(
                                    Component.literal(entry.displayName()), entry.description())
                            .link(entry.helpCommand()));
        }
        return FEEDBACK.rows(source, rows);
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

    public static Component firstJoinMessage(final boolean operator) {
        final List<ServerModHelpEntry> entries = entries();
        final MutableComponent message =
                Component.literal("[BrainageLib] ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(
                                Component.literal("This server uses ")
                                        .withStyle(ChatFormatting.YELLOW));
        for (int index = 0; index < entries.size(); index++) {
            if (index > 0) {
                message.append(
                        Component.literal(index == entries.size() - 1 ? " and " : ", ")
                                .withStyle(ChatFormatting.YELLOW));
            }
            message.append(
                    Component.literal(entries.get(index).displayName())
                            .withStyle(ChatFormatting.AQUA));
        }
        message.append(
                Component.literal(". Run /brainagelib help to learn more.")
                        .withStyle(ChatFormatting.YELLOW));
        if (operator && entries.stream().anyMatch(entry -> entry.adminConfigCommand() != null)) {
            message.append(
                    Component.literal(" Operators can run /brainagelib config.")
                            .withStyle(ChatFormatting.GOLD));
        }
        return message;
    }
}

package io.github.brainage04.brainagelib.help;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

public record ServerModHelpEntry(
        String modId,
        String displayName,
        String description,
        @Nullable String helpCommand,
        @Nullable String adminConfigCommand) {
    private static final Pattern MOD_ID_PATTERN = Pattern.compile("[a-z][a-z0-9_.-]*");
    private static final Pattern HELP_COMMAND_PATTERN = Pattern.compile("[a-z0-9_]+ help");
    private static final Pattern CONFIG_COMMAND_PATTERN = Pattern.compile("[a-z0-9_]+ config");

    public ServerModHelpEntry {
        modId = requireText(modId, "modId");
        displayName = requireText(displayName, "displayName");
        description = requireText(description, "description");
        if (!MOD_ID_PATTERN.matcher(modId).matches()) {
            throw new IllegalArgumentException("Invalid mod id: " + modId);
        }
        helpCommand = requireCommand(helpCommand, "helpCommand", HELP_COMMAND_PATTERN);
        adminConfigCommand =
                requireCommand(adminConfigCommand, "adminConfigCommand", CONFIG_COMMAND_PATTERN);
    }

    public static ServerModHelpEntry playerOnly(
            final String modId,
            final String displayName,
            final String description,
            final @Nullable String helpCommand) {
        return new ServerModHelpEntry(modId, displayName, description, helpCommand, null);
    }

    public static ServerModHelpEntry descriptionOnly(
            final String modId, final String displayName, final String description) {
        return new ServerModHelpEntry(modId, displayName, description, null, null);
    }

    private static @Nullable String requireCommand(
            final @Nullable String value, final String name, final Pattern pattern) {
        if (value == null) {
            return null;
        }
        final String command = requireText(value, name);
        if (!command.startsWith("/") || !pattern.matcher(command.substring(1)).matches()) {
            final String suffix = name.equals("helpCommand") ? "help" : "config";
            throw new IllegalArgumentException(
                    name
                            + " must look like \"/<command> "
                            + suffix
                            + "\" with lowercase letters, digits or underscores: "
                            + command);
        }
        return command;
    }

    private static String requireText(final String value, final String name) {
        Objects.requireNonNull(value, name);
        final String normalized = value.strip();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return normalized;
    }
}

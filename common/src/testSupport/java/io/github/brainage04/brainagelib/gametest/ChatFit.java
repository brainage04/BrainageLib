package io.github.brainage04.brainagelib.gametest;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionSet;

/**
 * Checks in a client GameTest that an answer shows whole in the chat of a player who is playing.
 */
public final class ChatFit {
    /** The default of the Chat Width option (Options.java:365-372), which only the option holds. */
    private static final double DEFAULT_WIDTH_OPTION = 1.0;

    private ChatFit() {}

    /**
     * The lines that a joined player with every permission gets for {@code command}. Server thread.
     */
    public static List<String> answer(final MinecraftServer server, final String command) {
        try (GameTestPlayer reader =
                GameTestPlayer.join(
                        server.overworld(), UUIDUtil.createOfflineProfile("ChatReader"))) {
            reader.clearMessages();
            server.getCommands()
                    .performPrefixedCommand(
                            reader.player()
                                    .createCommandSourceStack()
                                    .withPermission(PermissionSet.ALL_PERMISSIONS),
                            command);
            return reader.messageTexts().stream().flatMap(String::lines).toList();
        }
    }

    /** Fails when a line wraps or the lines do not fit, at the default chat size. Client thread. */
    public static void check(final List<String> lines) {
        final var font = Minecraft.getInstance().font;
        final int width = ChatComponent.getWidth(DEFAULT_WIDTH_OPTION);
        final int height = ChatComponent.getHeight(ChatComponent.defaultUnfocusedPct());
        final List<String> wrapped =
                lines.stream().filter(line -> font.width(line) > width).toList();
        if (lines.isEmpty() || !wrapped.isEmpty()) {
            throw new AssertionError(
                    "Expected lines up to "
                            + width
                            + " wide, got "
                            + (lines.isEmpty() ? "none" : wrapped));
        }
        if (lines.size() * font.lineHeight > height) {
            throw new AssertionError(lines.size() + " lines do not fit the chat: " + lines);
        }
    }
}

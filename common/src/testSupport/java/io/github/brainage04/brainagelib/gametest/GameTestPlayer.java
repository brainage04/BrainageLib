package io.github.brainage04.brainagelib.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;

/**
 * A real player joined to a GameTest server through {@code PlayerList.placeNewPlayer}, with a
 * server-side packet listener on an in-memory connection. Commands go through the real chat-command
 * packet handler and every clientbound packet is kept, so tests see exactly what a client would
 * receive.
 *
 * <p>Close it (try-with-resources) when the test ends: closing removes the player from the server,
 * disconnects the listener and releases the channel. This class is test support only and is never
 * part of a mod's runtime JAR.
 */
public final class GameTestPlayer implements AutoCloseable {
    private static final String MOCK_PLAYER_NAME = "test-mock-player";

    private final MinecraftServer server;
    private final ServerPlayer player;
    private final Connection connection;
    private final EmbeddedChannel channel;
    private final List<Component> messages = new ArrayList<>();
    private boolean closed;

    private GameTestPlayer(
            final MinecraftServer server,
            final ServerPlayer player,
            final Connection connection,
            final EmbeddedChannel channel) {
        this.server = server;
        this.player = player;
        this.connection = connection;
        this.channel = channel;
    }

    /** Joins a player with a random UUID and the given name. */
    public static GameTestPlayer join(final GameTestHelper helper, final String name) {
        return join(helper, new GameProfile(UUID.randomUUID(), name));
    }

    /** Joins a player with the given profile, in the GameTest's level. */
    public static GameTestPlayer join(final GameTestHelper helper, final GameProfile profile) {
        return join(helper.getLevel(), profile);
    }

    /**
     * Joins a player with the given profile in {@code level}, for tests without a {@link
     * GameTestHelper}, such as a client GameTest that needs a second player on its server.
     */
    public static GameTestPlayer join(final ServerLevel level, final GameProfile profile) {
        final MinecraftServer server = level.getServer();
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final ServerPlayer player =
                new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        final EmbeddedChannel channel = new EmbeddedChannel(connection);
        try {
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
        } catch (RuntimeException exception) {
            channel.finishAndReleaseAll();
            throw exception;
        }
        return new GameTestPlayer(server, player, connection, channel);
    }

    /**
     * Joins a mocked player in creative mode: a random UUID and the name {@code test-mock-player},
     * which is how {@code GameTestHelper.makeMockServerPlayerInLevel()} joins one (26.3's copy of
     * that method is deprecated for removal and never removes the player). Close the result like
     * any other fixture.
     */
    public static GameTestPlayer mock(final GameTestHelper helper) {
        return mock(helper, GameType.CREATIVE);
    }

    /** Joins a mocked player in {@code gameMode}; see {@link #mock(GameTestHelper)}. */
    public static GameTestPlayer mock(final GameTestHelper helper, final GameType gameMode) {
        return join(helper, new GameProfile(UUID.randomUUID(), MOCK_PLAYER_NAME))
                .gameMode(gameMode);
    }

    public ServerPlayer player() {
        return this.player;
    }

    /** The server side of the player's in-memory connection. */
    public Connection connection() {
        return this.connection;
    }

    public EmbeddedChannel channel() {
        return this.channel;
    }

    /** Sets the game mode through the server, as {@code /gamemode} would. */
    public GameTestPlayer gameMode(final GameType gameMode) {
        this.player.setGameMode(gameMode);
        return this;
    }

    /**
     * Sends the packet a client sends once it has loaded the world, so the player can be hurt and
     * interact.
     */
    public GameTestPlayer markLoaded() {
        this.player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return this;
    }

    /** Moves the player to the centre of the top of {@code relativePos} in the test structure. */
    public GameTestPlayer moveTo(final GameTestHelper helper, final BlockPos relativePos) {
        final BlockPos position = helper.absolutePos(relativePos);
        this.player.snapTo(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
        return this;
    }

    /** Runs {@code command} (without the leading slash) through the chat-command packet handler. */
    public void command(final String command) {
        this.player.connection.handleChatCommand(new ServerboundChatCommandPacket(command));
    }

    /** Every non-overlay system chat message the player has been sent so far, oldest first. */
    public List<Component> messages() {
        this.drainOutbound();
        return List.copyOf(this.messages);
    }

    /** The plain text of {@link #messages()}. */
    public List<String> messageTexts() {
        return this.messages().stream().map(Component::getString).toList();
    }

    /** Whether a message with exactly this plain text was sent. */
    public boolean received(final String text) {
        return this.messageTexts().contains(text);
    }

    /** Forgets the messages received so far. */
    public void clearMessages() {
        this.drainOutbound();
        this.messages.clear();
    }

    @Override
    public void close() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        try {
            if (this.server.getPlayerList().getPlayer(this.player.getUUID()) == this.player) {
                this.server.getPlayerList().remove(this.player);
            }
            this.player.connection.disconnect(Component.literal("GameTest finished"));
        } finally {
            this.channel.finishAndReleaseAll();
        }
    }

    private void drainOutbound() {
        this.channel.runPendingTasks();
        this.channel.flushOutbound();
        Object outbound;
        while ((outbound = this.channel.readOutbound()) != null) {
            if (outbound instanceof ClientboundSystemChatPacket(Component content, boolean overlay)
                    && !overlay) {
                this.messages.add(content);
            }
            ReferenceCountUtil.release(outbound);
        }
    }
}

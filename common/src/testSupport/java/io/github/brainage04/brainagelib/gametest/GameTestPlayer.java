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
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.GameType;

public final class GameTestPlayer implements AutoCloseable {
    private static final String MOCK_PLAYER_NAME = "test-mock-player";

    private final MinecraftServer server;
    private final ServerPlayer player;
    private final Connection connection;
    private final EmbeddedChannel channel;
    private final List<Component> messages = new ArrayList<>();
    private int clicks;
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

    public static GameTestPlayer join(final GameTestHelper helper, final String name) {
        return join(helper, new GameProfile(UUID.randomUUID(), name));
    }

    public static GameTestPlayer join(final GameTestHelper helper, final GameProfile profile) {
        return join(helper.getLevel(), profile);
    }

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

    public static GameTestPlayer mock(final GameTestHelper helper) {
        return mock(helper, GameType.CREATIVE);
    }

    public static GameTestPlayer mock(final GameTestHelper helper, final GameType gameMode) {
        return join(helper, new GameProfile(UUID.randomUUID(), MOCK_PLAYER_NAME))
                .gameMode(gameMode);
    }

    public ServerPlayer player() {
        return this.player;
    }

    public Connection connection() {
        return this.connection;
    }

    public EmbeddedChannel channel() {
        return this.channel;
    }

    public GameTestPlayer gameMode(final GameType gameMode) {
        this.player.setGameMode(gameMode);
        return this;
    }

    public GameTestPlayer markLoaded() {
        this.player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return this;
    }

    public GameTestPlayer moveTo(final GameTestHelper helper, final BlockPos relativePos) {
        final BlockPos position = helper.absolutePos(relativePos);
        this.player.snapTo(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
        return this;
    }

    public void command(final String command) {
        this.player.connection.handleChatCommand(new ServerboundChatCommandPacket(command));
    }

    public List<Component> messages() {
        this.drainOutbound();
        return List.copyOf(this.messages);
    }

    public List<String> messageTexts() {
        return this.messages().stream().map(Component::getString).toList();
    }

    public boolean received(final String text) {
        return this.messageTexts().contains(text);
    }

    /** How many UI click sounds the player got since the last {@link #clearMessages}. */
    public int clicks() {
        this.drainOutbound();
        return this.clicks;
    }

    public void clearMessages() {
        this.drainOutbound();
        this.messages.clear();
        this.clicks = 0;
    }

    @Override
    public void close() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        try {
            this.player.disconnect();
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
            } else if (outbound instanceof ClientboundSoundPacket sound
                    && sound.getSound().value() == SoundEvents.UI_BUTTON_CLICK.value()) {
                this.clicks++;
            }
            ReferenceCountUtil.release(outbound);
        }
    }
}

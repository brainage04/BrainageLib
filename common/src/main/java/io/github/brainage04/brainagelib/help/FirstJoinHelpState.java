package io.github.brainage04.brainagelib.help;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.storage.JsonFile;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

public final class FirstJoinHelpState {
    private static final int SCHEMA_VERSION = 1;
    private static final String FILE_NAME = "brainagelib-first-join-help.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<UUID> NOTIFIED_PLAYERS = new HashSet<>();
    private static JsonFile<SavedState> file;

    private FirstJoinHelpState() {}

    public static void serverStarted(final MinecraftServer server) {
        load(server);
    }

    public static void serverStopping(final MinecraftServer server) {
        save();
    }

    public static void serverStopped() {
        clear();
    }

    public static void playerJoined(final ServerPlayer player, final MinecraftServer server) {
        onPlayerJoin(player, server);
    }

    private static synchronized void onPlayerJoin(
            final ServerPlayer player, final MinecraftServer server) {
        if (ServerModHelpRegistry.entries().isEmpty() || !NOTIFIED_PLAYERS.add(player.getUUID())) {
            return;
        }
        final boolean operator =
                Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)
                        .test(player.createCommandSourceStack());
        player.sendSystemMessage(ServerModHelpRegistry.firstJoinMessage(operator));
        save();
    }

    private static synchronized void load(final MinecraftServer server) {
        clear();
        file = stateFile(server);
        if (!(file.load() instanceof JsonFile.ILoadResult.Loaded<SavedState>(SavedState state))) {
            return;
        }
        for (String value : state.notifiedPlayers) {
            if (value == null) {
                BrainageLib.LOGGER.warn("Ignoring null player UUID in {}", file.path());
                continue;
            }
            try {
                NOTIFIED_PLAYERS.add(UUID.fromString(value));
            } catch (IllegalArgumentException ignored) {
                BrainageLib.LOGGER.warn(
                        "Ignoring invalid player UUID in {}: {}", file.path(), value);
            }
        }
    }

    private static synchronized void save() {
        if (file == null) {
            // A start that fails stops a server that never started: nothing was loaded to write
            // back.
            return;
        }
        final List<String> playerIds =
                NOTIFIED_PLAYERS.stream()
                        .map(UUID::toString)
                        .sorted(Comparator.naturalOrder())
                        .toList();
        file.save(new SavedState(SCHEMA_VERSION, new ArrayList<>(playerIds)));
    }

    private static synchronized void clear() {
        NOTIFIED_PLAYERS.clear();
        file = null;
    }

    private static JsonFile<SavedState> stateFile(final MinecraftServer server) {
        return JsonFile.builder(
                        server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME),
                        GSON,
                        SavedState.class)
                .decoder(FirstJoinHelpState::decode)
                .description("first-join help state")
                .build();
    }

    private static SavedState decode(final JsonElement document) {
        if (!(document instanceof JsonObject object)) {
            throw new JsonParseException("Expected a JSON object");
        }
        final JsonElement version = object.get("schemaVersion");
        if (version == null
                || !version.isJsonPrimitive()
                || !version.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException("Unsupported schemaVersion " + version);
        }
        final int schemaVersion;
        try {
            schemaVersion =
                    new BigDecimal(version.getAsJsonPrimitive().getAsString()).intValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new JsonParseException("Unsupported schemaVersion " + version, exception);
        }
        if (schemaVersion != SCHEMA_VERSION) {
            throw new JsonParseException("Unsupported schemaVersion " + version);
        }
        final SavedState state = GSON.fromJson(document, SavedState.class);
        if (state.notifiedPlayers == null) {
            throw new JsonParseException("Missing notifiedPlayers");
        }
        return state;
    }

    private record SavedState(int schemaVersion, List<String> notifiedPlayers) {}
}

package io.github.brainage04.brainagelib.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.players.NameAndId;

public final class CachedPlayerArgumentGameTests {
    private CachedPlayerArgumentGameTests() {}

    public static void typedNamesAreOnlyLookedUpAmongTheCandidates(final GameTestHelper helper) {
        final UUID known;
        final UUID other;
        // Joining puts a player in the server's name cache, which they stay in after leaving.
        try (GameTestPlayer first = GameTestPlayer.join(helper, "CachedKnown");
                GameTestPlayer second = GameTestPlayer.join(helper, "CachedOther")) {
            known = first.player().getUUID();
            other = second.player().getUUID();
        }
        final UUID neverSeen = UUIDUtil.createOfflinePlayerUUID("CachedNeverSeen");
        final List<UUID> candidates = List.of(known, neverSeen);
        final List<UUID> resolved = new ArrayList<>();
        final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.register(
                literal("player")
                        .then(
                                argument("player", GameProfileArgument.gameProfile())
                                        .suggests(
                                                CachedPlayerArgument.suggestions(
                                                        context -> candidates))
                                        .executes(
                                                context -> {
                                                    resolved.clear();
                                                    CachedPlayerArgument.resolve(
                                                                    context, "player", candidates)
                                                            .stream()
                                                            .map(NameAndId::id)
                                                            .forEach(resolved::add);
                                                    return resolved.size();
                                                })));
        final var source = helper.getLevel().getServer().createCommandSourceStack();
        final ParseBox parseBox = ParseBox.fromFullTree(dispatcher);
        try {
            helper.assertTrue(
                    parseBox.parse("player cachedknown", ParseContext.of(source))
                                            .unpack()
                                            .executeAll(source, (context, success, result) -> {})
                                    == 1
                            && resolved.equals(List.of(known)),
                    "A candidate must be found by their cached name in any case, got " + resolved);
            helper.assertTrue(
                    parseBox.parse("player CachedOther", ParseContext.of(source))
                                    .unpack()
                                    .executeAll(source, (context, success, result) -> {})
                            == 0,
                    "A cached player who is no candidate must not be found: " + other);
            helper.assertTrue(
                    parseBox.parse("player CachedNeverSeen", ParseContext.of(source))
                                    .unpack()
                                    .executeAll(source, (context, success, result) -> {})
                            == 0,
                    "A name the server has not cached must not be looked up");
        } catch (CommandSyntaxException exception) {
            throw new AssertionError(exception);
        }
        final List<String> suggested;
        try (GameTestPlayer requester = GameTestPlayer.join(helper, "CachedRequester")) {
            suggested =
                    SuggestionBox.fromFullTree(dispatcher)
                            .parse("player ", new ServerPlayerSuggestionContext(requester.player()))
                            .computeSuggestions()
                            .join()
                            .getList()
                            .stream()
                            .map(Suggestion::getText)
                            .toList();
        }
        helper.assertTrue(
                suggested.equals(List.of("CachedKnown")),
                "Only candidates with a cached name must be suggested, got " + suggested);
        helper.succeed();
    }
}

package io.github.brainage04.brainagelib.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.server.players.NameAndId;

/** Reads a {@link GameProfileArgument} that names offline players the mod already knows by UUID. */
public final class CachedPlayerArgument {
    private CachedPlayerArgument() {}

    /**
     * The players {@code argument} names: a selector's online players, or those of {@code
     * candidates} whose cached name is the name typed.
     */
    public static Collection<NameAndId> resolve(
            final CommandContext<CommandSourceStack> context,
            final String argument,
            final Collection<UUID> candidates)
            throws CommandSyntaxException {
        final GameProfileArgument.Result result =
                context.getArgument(argument, GameProfileArgument.Result.class);
        if (result instanceof GameProfileArgument.SelectorResult) {
            return result.getNames(context.getSource());
        }
        // A typed name never goes through GameProfileArgument.getNames: for a name the server has
        // not cached it asks Mojang's profile service on the server thread and writes the answer to
        // usercache.json (GameProfileArgument.java:63-66, CachedUserNameToIdResolver.java:63-69,
        // 118-120). The lookup by UUID only reads the cache
        // (CachedUserNameToIdResolver.java:135-143).
        final String typed = typed(context, argument);
        return cached(context, candidates)
                .filter(player -> player.name().equalsIgnoreCase(typed))
                .toList();
    }

    /** The text the command's author typed for {@code argument}. */
    public static String typed(
            final CommandContext<CommandSourceStack> context, final String argument) {
        for (ParsedCommandNode<CommandSourceStack> node : context.getNodes()) {
            if (node.getNode() instanceof ArgumentCommandNode<?, ?>
                    && node.getNode().getName().equals(argument)) {
                return node.getRange().get(context.getInput());
            }
        }
        throw new IllegalArgumentException("No argument named " + argument);
    }

    public static CompletableFuture<Suggestions> suggest(
            final CommandContext<CommandSourceStack> context,
            final SuggestionsBuilder builder,
            final Collection<UUID> candidates) {
        return SharedSuggestionProvider.suggest(
                cached(context, candidates).map(NameAndId::name), builder);
    }

    private static Stream<NameAndId> cached(
            final CommandContext<CommandSourceStack> context, final Collection<UUID> players) {
        final var names = context.getSource().getServer().services().nameToIdCache();
        return players.stream().flatMap(player -> names.get(player).stream());
    }
}

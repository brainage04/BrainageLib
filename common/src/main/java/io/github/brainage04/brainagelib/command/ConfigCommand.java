package io.github.brainage04.brainagelib.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The {@code config} branch of a mod's {@code /<mod>} command: it shows, changes, saves and reloads
 * the settings of one {@link ConfigFile}, for those {@link #mayChangeSettings} allows. Chat shows
 * each setting's name, {@code config.<mod id>.<key>} in the mod's en_us.json.
 */
public final class ConfigCommand {
    private static final String ROOT = "config";
    private static final String STATUS = "status";

    private final ModFeedback feedback;
    private final String modId;
    private final Map<String, String> names = new HashMap<>();
    private final ConfigFile<?> file;
    private final List<Setting> settings = new ArrayList<>();
    private final Map<String, Supplier<ConfigFile.EnumReloadResult>> reloads =
            new LinkedHashMap<>();
    private final LiteralArgumentBuilder<CommandSourceStack> root;

    private ConfigCommand(
            final ModFeedback feedback,
            final String modId,
            final Class<?> mod,
            final ConfigFile<?> file) {
        this.feedback = Objects.requireNonNull(feedback, "feedback");
        this.modId = Objects.requireNonNull(modId, "modId");
        this.file = Objects.requireNonNull(file, "file");
        // Not Language.getInstance(): NeoForge adds the names of mods to it only after the commands
        // are registered (ServerLifecycleHooks.handleServerAboutToStart).
        final String path = "/assets/" + modId + "/lang/en_us.json";
        try (InputStream stream = mod.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalArgumentException(modId + " has no " + path);
            }
            Language.loadFromJson(stream, this.names::put);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        this.reloads.put(file.fileName(), file::reloadOrCreate);
        this.root =
                literal(ROOT)
                        .requires(IServerPlatform.get().settingsPermission())
                        .executes(this::showAll)
                        .then(literal(STATUS).executes(this::showAll))
                        .then(
                                literal("reload")
                                        .executes(context -> this.reload(context.getSource())));
    }

    /**
     * Operators with level 2 or higher, the owner of a single-player world with cheats off too, and
     * the server console. Not command blocks and functions, since one file applies to every world:
     * they have level 2 as well, so what counts is who sent the command.
     */
    public static boolean mayChangeSettings(final CommandSourceStack source) {
        // A function always runs silent (FunctionCommand.modifySenderForExecution).
        if (source.isSilent()) {
            return false;
        }
        // "execute as" changes the player of a command and not its sender
        // (CommandSourceStack.withEntity).
        final ServerPlayer player = source.getPlayer();
        if (player != null && source.withSource(player.commandSource()) == source) {
            return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)
                    || source.getServer().isSingleplayerOwner(player.nameAndId());
        }
        // The console and RCON have the highest level (MinecraftServer.createCommandSourceStack,
        // RconConsoleSource.java:29-34), a command block never more than level 2
        // (CommandBlockEntity.java:45-55).
        return source.getServer() != null
                && Commands.hasPermission(CommandPermissionLevels.LEVEL_OWNERS).test(source);
    }

    /**
     * @param mod any class of the mod, whose jar holds {@code assets/<mod id>/lang/en_us.json}
     */
    public static ConfigCommand create(
            final ModFeedback feedback,
            final String modId,
            final Class<?> mod,
            final ConfigFile<?> file) {
        return new ConfigCommand(feedback, modId, mod, file);
    }

    /** Adds {@code <key> [status|enable|disable|toggle]}. The setter changes the file's value. */
    public ConfigCommand toggle(
            final String key, final BooleanSupplier value, final Consumer<Boolean> setter) {
        final Setting setting =
                new Setting(
                        key,
                        this.name(key),
                        () -> AnswerRows.onOff(value.getAsBoolean()),
                        name -> AnswerRows.Cell.onOff(name, value.getAsBoolean()));
        this.add(
                setting,
                this.show(setting)
                        .then(
                                literal("enable")
                                        .executes(
                                                context ->
                                                        this.change(
                                                                context.getSource(),
                                                                setting,
                                                                () -> setter.accept(true))))
                        .then(
                                literal("disable")
                                        .executes(
                                                context ->
                                                        this.change(
                                                                context.getSource(),
                                                                setting,
                                                                () -> setter.accept(false))))
                        .then(
                                literal("toggle")
                                        .executes(
                                                context ->
                                                        this.change(
                                                                context.getSource(),
                                                                setting,
                                                                () ->
                                                                        setter.accept(
                                                                                !value
                                                                                        .getAsBoolean())))));
        return this;
    }

    /** Adds {@code <key> [status|<count>]}. The setter changes the file's value. */
    public ConfigCommand wholeNumber(
            final String key,
            final int minimum,
            final IntSupplier value,
            final IntConsumer setter) {
        final Setting setting =
                new Setting(
                        key,
                        this.name(key),
                        () -> Component.literal(Integer.toString(value.getAsInt())),
                        name -> AnswerRows.Cell.of(name, value.getAsInt()));
        this.add(
                setting,
                this.show(setting)
                        .then(
                                argument("count", IntegerArgument.integer(minimum))
                                        .executes(
                                                context -> {
                                                    final int count =
                                                            IntegerArgument.getInteger(
                                                                    context, "count");
                                                    return this.change(
                                                            context.getSource(),
                                                            setting,
                                                            () -> setter.accept(count));
                                                })));
        return this;
    }

    /** Makes {@code reload} read another file of the mod too, such as its player preferences. */
    public ConfigCommand alsoReload(
            final String fileName, final Supplier<ConfigFile.EnumReloadResult> reload) {
        this.reloads.put(fileName, reload);
        return this;
    }

    public LiteralArgumentBuilder<CommandSourceStack> node() {
        return this.root;
    }

    /** The setting's name from the mod's en_us.json, for players without the mod too. */
    private Component name(final String key) {
        final String translationKey = "config." + this.modId + "." + key;
        final String name = this.names.get(translationKey);
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "The setting "
                            + key
                            + " needs a name: add "
                            + translationKey
                            + " to en_us.json");
        }
        return Component.translatableWithFallback(translationKey, name);
    }

    private void add(final Setting setting, final LiteralArgumentBuilder<CommandSourceStack> node) {
        this.settings.add(setting);
        this.root.then(node);
    }

    private LiteralArgumentBuilder<CommandSourceStack> show(final Setting setting) {
        return literal(setting.key())
                .executes(context -> this.showOne(context, setting))
                .then(literal(STATUS).executes(context -> this.showOne(context, setting)));
    }

    private int showAll(final CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        requireAllowed(context.getSource());
        final AnswerRows rows = AnswerRows.create();
        this.settings.forEach(setting -> rows.row(setting.shown(path(context))));
        return this.feedback.rows(context.getSource(), rows);
    }

    private int showOne(final CommandContext<CommandSourceStack> context, final Setting setting)
            throws CommandSyntaxException {
        requireAllowed(context.getSource());
        return this.feedback.rows(
                context.getSource(), AnswerRows.create().row(setting.shown(path(context))));
    }

    private static void requireAllowed(final CommandSourceStack source)
            throws CommandSyntaxException {
        if (!mayChangeSettings(source)) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create();
        }
    }

    /** The command up to and with {@code config}, whatever name the mod gave its root. */
    private static String path(final CommandContext<CommandSourceStack> context) {
        final StringBuilder path = new StringBuilder("/");
        for (ParsedCommandNode<CommandSourceStack> node : context.getNodes()) {
            path.append(node.getNode().getName()).append(' ');
            if (node.getNode().getName().equals(ROOT)) {
                break;
            }
        }
        return path.toString();
    }

    private int change(
            final CommandSourceStack source, final Setting setting, final Runnable change)
            throws CommandSyntaxException {
        requireAllowed(source);
        change.run();
        if (!this.file.save()) {
            return this.feedback.failure(
                    source,
                    setting.sentence(
                            " is ",
                            " for this session, but "
                                    + this.file.fileName()
                                    + " could not be saved."));
        }
        return this.feedback.success(source, setting.sentence(" is now ", "."), true);
    }

    private int reload(final CommandSourceStack source) throws CommandSyntaxException {
        requireAllowed(source);
        int result = 1;
        ModFeedback line = this.feedback;
        for (Map.Entry<String, Supplier<ConfigFile.EnumReloadResult>> entry :
                this.reloads.entrySet()) {
            final String fileName = entry.getKey();
            result =
                    Math.min(
                            result,
                            switch (entry.getValue().get()) {
                                case LOADED ->
                                        line.success(source, "Reloaded %s.", false, fileName);
                                case RECREATED ->
                                        line.success(
                                                source,
                                                "%s was missing and has been recreated.",
                                                false,
                                                fileName);
                                case FAILED ->
                                        line.failure(
                                                source,
                                                "Could not reload %s. The current values were kept.",
                                                fileName);
                            });
            line = line.withoutPrefix();
        }
        return result;
    }

    private record Setting(
            String key,
            Component name,
            Supplier<Component> value,
            Function<Component, AnswerRows.Cell> cell) {
        private AnswerRows.Cell shown(final String path) {
            return this.cell.apply(this.name).command(path + this.key + " ");
        }

        private Component sentence(final String verb, final String rest) {
            return Component.empty()
                    .append(this.name)
                    .append(verb)
                    .append(this.value.get())
                    .append(rest);
        }
    }
}

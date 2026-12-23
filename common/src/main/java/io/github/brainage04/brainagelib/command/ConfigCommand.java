package io.github.brainage04.brainagelib.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/**
 * The {@code config} branch of a mod's {@code /<mod>} command: it shows, changes, saves and reloads
 * the settings of one {@link ConfigFile}. Only admins may use it, since one file applies to every
 * world and a command block has the game master level.
 */
public final class ConfigCommand {
    private static final String STATUS = "status";

    private final ModFeedback feedback;
    private final ConfigFile<?> file;
    private final List<Setting> settings = new ArrayList<>();
    private final Map<String, Supplier<ConfigFile.EnumReloadResult>> reloads =
            new LinkedHashMap<>();
    private final LiteralArgumentBuilder<CommandSourceStack> root;

    private ConfigCommand(final ModFeedback feedback, final ConfigFile<?> file) {
        this.feedback = Objects.requireNonNull(feedback, "feedback");
        this.file = Objects.requireNonNull(file, "file");
        this.reloads.put(file.fileName(), file::reloadOrCreate);
        this.root =
                literal("config")
                        .requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
                        .executes(context -> this.showAll(context.getSource()))
                        .then(
                                literal(STATUS)
                                        .executes(context -> this.showAll(context.getSource())))
                        .then(
                                literal("reload")
                                        .executes(context -> this.reload(context.getSource())));
    }

    public static ConfigCommand create(final ModFeedback feedback, final ConfigFile<?> file) {
        return new ConfigCommand(feedback, file);
    }

    /** Adds {@code <key> [status|enable|disable|toggle]}. The setter changes the file's value. */
    public ConfigCommand toggle(
            final String key, final BooleanSupplier value, final Consumer<Boolean> setter) {
        final Setting setting =
                new Setting(key, () -> value.getAsBoolean() ? "enabled" : "disabled");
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
        final Setting setting = new Setting(key, () -> Integer.toString(value.getAsInt()));
        this.add(
                setting,
                this.show(setting)
                        .then(
                                argument("count", IntegerArgumentType.integer(minimum))
                                        .executes(
                                                context -> {
                                                    final int count =
                                                            IntegerArgumentType.getInteger(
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

    private void add(final Setting setting, final LiteralArgumentBuilder<CommandSourceStack> node) {
        this.settings.add(setting);
        this.root.then(node);
    }

    private LiteralArgumentBuilder<CommandSourceStack> show(final Setting setting) {
        return literal(setting.key())
                .executes(context -> this.showOne(context.getSource(), setting))
                .then(
                        literal(STATUS)
                                .executes(context -> this.showOne(context.getSource(), setting)));
    }

    private int showAll(final CommandSourceStack source) {
        for (Setting setting : this.settings) {
            this.feedback.neutral(source, "%s: %s", setting.key(), setting.value().get());
        }
        return 1;
    }

    private int showOne(final CommandSourceStack source, final Setting setting) {
        return this.feedback.neutral(source, "%s is %s.", setting.key(), setting.value().get());
    }

    private int change(
            final CommandSourceStack source, final Setting setting, final Runnable change) {
        change.run();
        if (!this.file.save()) {
            return this.feedback.failure(
                    source,
                    "%s is %s for this session, but %s could not be saved.",
                    setting.key(),
                    setting.value().get(),
                    this.file.fileName());
        }
        return this.feedback.success(
                source, "%s is now %s.", true, setting.key(), setting.value().get());
    }

    private int reload(final CommandSourceStack source) {
        int result = 1;
        for (Map.Entry<String, Supplier<ConfigFile.EnumReloadResult>> entry :
                this.reloads.entrySet()) {
            final String fileName = entry.getKey();
            result =
                    Math.min(
                            result,
                            switch (entry.getValue().get()) {
                                case LOADED ->
                                        this.feedback.success(
                                                source, "Reloaded %s.", false, fileName);
                                case RECREATED ->
                                        this.feedback.success(
                                                source,
                                                "%s was missing and has been recreated.",
                                                false,
                                                fileName);
                                case FAILED ->
                                        this.feedback.failure(
                                                source,
                                                "Could not reload %s. The current values were kept.",
                                                fileName);
                            });
        }
        return result;
    }

    private record Setting(String key, Supplier<String> value) {}
}

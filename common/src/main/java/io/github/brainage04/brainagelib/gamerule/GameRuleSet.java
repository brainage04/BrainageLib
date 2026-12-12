package io.github.brainage04.brainagelib.gamerule;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

public final class GameRuleSet {
    private final String namespace;
    private final Map<Identifier, GameRule<?>> rules = new LinkedHashMap<>();
    private boolean registered;

    private GameRuleSet(final String namespace) {
        this.namespace = namespace;
    }

    public static GameRuleSet create(final String namespace) {
        Objects.requireNonNull(namespace, "namespace");
        if (!Identifier.isValidNamespace(namespace)) {
            throw new IllegalArgumentException("Invalid game rule namespace: " + namespace);
        }
        return new GameRuleSet(namespace);
    }

    public GameRule<Boolean> bool(
            final String path, final GameRuleCategory category, final boolean defaultValue) {
        return this.add(path, GameRuleFactory.bool(category, defaultValue));
    }

    public GameRule<Integer> integer(
            final String path,
            final GameRuleCategory category,
            final int defaultValue,
            final int min) {
        return this.add(path, GameRuleFactory.integer(category, defaultValue, min));
    }

    public GameRule<Integer> integer(
            final String path,
            final GameRuleCategory category,
            final int defaultValue,
            final int min,
            final int max) {
        return this.add(path, GameRuleFactory.integer(category, defaultValue, min, max));
    }

    public synchronized <T> GameRule<T> add(final String path, final GameRule<T> rule) {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(rule, "rule");
        if (this.registered) {
            throw new IllegalStateException(
                    "The "
                            + this.namespace
                            + " game rules are already registered; "
                            + path
                            + " came too late");
        }
        if (!Identifier.isValidPath(path)) {
            throw new IllegalArgumentException("Invalid game rule path: " + path);
        }
        final Identifier id = Identifier.fromNamespaceAndPath(this.namespace, path);
        if (this.rules.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate game rule id: " + id);
        }
        if (this.rules.containsValue(rule)) {
            throw new IllegalArgumentException("The same rule cannot be added twice: " + id);
        }
        this.rules.put(id, rule);
        return rule;
    }

    public synchronized Map<Identifier, GameRule<?>> rules() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.rules));
    }

    public void registerAll(final BiConsumer<Identifier, GameRule<?>> registrar) {
        Objects.requireNonNull(registrar, "registrar");
        final List<Map.Entry<Identifier, GameRule<?>>> entries;
        synchronized (this) {
            if (this.registered) {
                throw new IllegalStateException(
                        "The " + this.namespace + " game rules are already registered");
            }
            this.registered = true;
            entries = List.copyOf(this.rules.entrySet());
        }
        for (Map.Entry<Identifier, GameRule<?>> entry : entries) {
            registrar.accept(entry.getKey(), entry.getValue());
        }
    }
}

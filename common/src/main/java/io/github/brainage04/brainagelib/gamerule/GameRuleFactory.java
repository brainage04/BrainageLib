package io.github.brainage04.brainagelib.gamerule;

import com.mojang.serialization.Codec;
import java.util.Objects;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;

public final class GameRuleFactory {
    private GameRuleFactory() {}

    // GameRules.registerBoolean/registerInteger are private (GameRules.java).
    public static GameRule<Boolean> bool(
            final GameRuleCategory category, final boolean defaultValue) {
        return new GameRule<>(
                Objects.requireNonNull(category, "category"),
                GameRuleType.BOOL,
                BooleanArgument.INSTANCE,
                GameRuleTypeVisitor::visitBoolean,
                Codec.BOOL,
                value -> value ? 1 : 0,
                defaultValue,
                FeatureFlagSet.of());
    }

    public static GameRule<Integer> integer(
            final GameRuleCategory category, final int defaultValue, final int min) {
        Objects.requireNonNull(category, "category");
        if (defaultValue < min) {
            throw new IllegalArgumentException(
                    "default " + defaultValue + " is outside " + min + ".." + Integer.MAX_VALUE);
        }
        return integer(category, defaultValue, MinMaxBounds.Bounds.atLeast(min));
    }

    public static GameRule<Integer> integer(
            final GameRuleCategory category, final int defaultValue, final int min, final int max) {
        Objects.requireNonNull(category, "category");
        if (min > max) {
            throw new IllegalArgumentException("min " + min + " is above max " + max);
        }
        if (defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException(
                    "default " + defaultValue + " is outside " + min + ".." + max);
        }
        return integer(category, defaultValue, MinMaxBounds.Bounds.between(min, max));
    }

    private static GameRule<Integer> integer(
            final GameRuleCategory category,
            final int defaultValue,
            final MinMaxBounds.Bounds<Integer> bounds) {
        return new GameRule<>(
                category,
                GameRuleType.INT,
                new IntegerArgument(bounds),
                GameRuleTypeVisitor::visitInteger,
                ExtraCodecs.inRange(Codec.INT, bounds.asRange()),
                value -> value,
                defaultValue,
                FeatureFlagSet.of());
    }
}

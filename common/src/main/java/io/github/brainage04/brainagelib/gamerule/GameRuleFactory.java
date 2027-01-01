package io.github.brainage04.brainagelib.gamerule;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import java.util.Objects;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;

public final class GameRuleFactory {
    private GameRuleFactory() {}

    // GameRules.registerBoolean/registerInteger are private (GameRules.java:167-203,219).
    public static GameRule<Boolean> bool(
            final GameRuleCategory category, final boolean defaultValue) {
        return new GameRule<>(
                Objects.requireNonNull(category, "category"),
                GameRuleType.BOOL,
                BoolArgumentType.bool(),
                GameRuleTypeVisitor::visitBoolean,
                Codec.BOOL,
                value -> value ? 1 : 0,
                defaultValue,
                FeatureFlagSet.of());
    }

    public static GameRule<Integer> integer(
            final GameRuleCategory category, final int defaultValue, final int min) {
        return integer(category, defaultValue, min, Integer.MAX_VALUE);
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
        return new GameRule<>(
                category,
                GameRuleType.INT,
                IntegerArgumentType.integer(min, max),
                GameRuleTypeVisitor::visitInteger,
                Codec.intRange(min, max),
                value -> value,
                defaultValue,
                FeatureFlagSet.of());
    }
}

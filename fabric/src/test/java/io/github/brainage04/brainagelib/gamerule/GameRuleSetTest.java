package io.github.brainage04.brainagelib.gamerule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GameRuleSetTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rulesGetIdsInTheNamespaceAndKeepTheOrderTheyWereAddedIn() {
        final GameRuleSet set = GameRuleSet.create("example");
        final GameRule<Boolean> flag = set.bool("flag", GameRuleCategory.PLAYER, true);
        final GameRule<Integer> count = set.integer("count", GameRuleCategory.MISC, 2, 0);
        final GameRule<Integer> percent =
                set.integer("percent", GameRuleCategory.DROPS, 50, 0, 100);
        final GameRule<Boolean> built = GameRuleFactory.bool(GameRuleCategory.MOBS, false);
        assertSame(built, set.add("built/elsewhere", built));

        assertEquals(
                List.of(id("flag"), id("count"), id("percent"), id("built/elsewhere")),
                List.copyOf(set.rules().keySet()));
        assertEquals(List.of(flag, count, percent, built), List.copyOf(set.rules().values()));
        assertEquals(true, flag.defaultValue());
        assertEquals(GameRuleCategory.PLAYER, flag.category());
        assertEquals(2, count.defaultValue());
        assertTrue(count.deserialize("-1").isError());
        assertEquals(100, percent.deserialize("100").getOrThrow());
        assertTrue(percent.deserialize("101").isError());
        assertEquals(GameRuleCategory.DROPS, percent.category());
    }

    @Test
    void rulesViewIsASnapshotTheCallerCannotChange() {
        final GameRuleSet set = GameRuleSet.create("example");
        set.bool("flag", GameRuleCategory.PLAYER, true);
        final Map<Identifier, GameRule<?>> rules = set.rules();
        assertThrows(UnsupportedOperationException.class, rules::clear);
        set.bool("later", GameRuleCategory.PLAYER, true);
        assertEquals(1, rules.size());
        assertEquals(2, set.rules().size());
    }

    @Test
    void registrationHappensOnceAndLateRulesFailLoudly() {
        final GameRuleSet set = GameRuleSet.create("example");
        set.bool("flag", GameRuleCategory.PLAYER, true);
        final List<Identifier> registered = new ArrayList<>();
        set.registerAll((id, rule) -> registered.add(id));
        assertEquals(List.of(id("flag")), registered);

        assertThrows(
                IllegalStateException.class, () -> set.bool("late", GameRuleCategory.PLAYER, true));
        assertThrows(IllegalStateException.class, () -> set.registerAll((id, rule) -> {}));
        assertEquals(List.of(id("flag")), List.copyOf(set.rules().keySet()));
    }

    @Test
    void anEmptySetRegistersNothing() {
        final List<Identifier> registered = new ArrayList<>();
        GameRuleSet.create("example").registerAll((id, rule) -> registered.add(id));
        assertTrue(registered.isEmpty());
    }

    @Test
    void invalidIdsAndDuplicatesAreRefusedWhenAdded() {
        assertThrows(IllegalArgumentException.class, () -> GameRuleSet.create("Example"));
        assertThrows(IllegalArgumentException.class, () -> GameRuleSet.create("ex:ample"));
        assertThrows(NullPointerException.class, () -> GameRuleSet.create(null));

        final GameRuleSet set = GameRuleSet.create("example");
        final GameRule<Boolean> flag = set.bool("flag", GameRuleCategory.PLAYER, true);
        assertThrows(
                IllegalArgumentException.class,
                () -> set.bool("Flag", GameRuleCategory.PLAYER, true));
        assertThrows(
                IllegalArgumentException.class,
                () -> set.bool("flag", GameRuleCategory.MISC, false));
        assertThrows(IllegalArgumentException.class, () -> set.add("other", flag));
        assertThrows(
                IllegalArgumentException.class,
                () -> set.integer("count", GameRuleCategory.MISC, 9, 0, 8));
        assertThrows(NullPointerException.class, () -> set.add("other", null));
        assertThrows(NullPointerException.class, () -> set.registerAll(null));
        assertEquals(List.of(id("flag")), List.copyOf(set.rules().keySet()));
    }

    private static Identifier id(final String path) {
        return Identifier.fromNamespaceAndPath("example", path);
    }
}

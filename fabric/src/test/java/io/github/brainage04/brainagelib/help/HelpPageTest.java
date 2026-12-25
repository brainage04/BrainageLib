package io.github.brainage04.brainagelib.help;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import java.util.List;
import org.junit.jupiter.api.Test;

class HelpPageTest {
    private final HelpPage page = HelpPage.create(ModFeedback.create("Example"), "example");

    @Test
    void blankLinesAreRejectedWhenTheyAreAdded() {
        assertThrows(IllegalArgumentException.class, () -> this.page.line(""));
        assertThrows(IllegalArgumentException.class, () -> this.page.line("   "));
        assertThrows(NullPointerException.class, () -> this.page.line(null));
        assertDoesNotThrow(() -> this.page.line("A note about the command."));
    }

    @Test
    void slashCommandsMustUseCommandRows() {
        assertThrows(
                IllegalArgumentException.class, () -> this.page.line("/example - show this page"));
        assertThrows(IllegalArgumentException.class, () -> this.page.line("/example %s", "help"));
        assertDoesNotThrow(() -> this.page.line("You can have up to %d lines.", 2));
    }

    @Test
    void aCommandNeedsASlashAndADescription() {
        assertThrows(IllegalArgumentException.class, () -> this.page.command("example", "show it"));
        assertThrows(
                IllegalArgumentException.class, () -> this.page.operatorCommand("/example", " "));
    }

    @Test
    void aCommandRowIsOneLine() {
        final AnswerRows rows = AnswerRows.create();
        for (final String description : List.of("one\ntwo", "one\n", "one\rtwo")) {
            assertThrows(
                    IllegalArgumentException.class, () -> rows.command("/example", description));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> this.page.command("/example", description));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> this.page.line("/example - " + description));
        }
        assertDoesNotThrow(() -> rows.command("/example", "one", "one\ntwo"));
    }
}

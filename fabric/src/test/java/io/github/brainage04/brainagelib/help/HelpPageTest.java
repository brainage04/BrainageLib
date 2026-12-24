package io.github.brainage04.brainagelib.help;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.brainage04.brainagelib.feedback.ModFeedback;
import org.junit.jupiter.api.Test;

class HelpPageTest {
    private final HelpPage page = HelpPage.create(ModFeedback.create("Example"), "example");

    @Test
    void blankLinesAreRejectedWhenTheyAreAdded() {
        assertThrows(IllegalArgumentException.class, () -> this.page.line(""));
        assertThrows(IllegalArgumentException.class, () -> this.page.line("   "));
        assertThrows(NullPointerException.class, () -> this.page.line(null));
        assertDoesNotThrow(() -> this.page.line("/example - show this page"));
    }

    @Test
    void aCommandNeedsASlashAndADescription() {
        assertThrows(IllegalArgumentException.class, () -> this.page.command("example", "show it"));
        assertThrows(
                IllegalArgumentException.class, () -> this.page.operatorCommand("/example", " "));
        assertThrows(
                IllegalArgumentException.class, () -> this.page.command("/example", "one\ntwo"));
    }
}

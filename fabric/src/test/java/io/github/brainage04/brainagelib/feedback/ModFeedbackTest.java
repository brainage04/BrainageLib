package io.github.brainage04.brainagelib.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class ModFeedbackTest {
    @Test
    void decorationCopiesTheMessageAndPreservesItsInteractiveStyle() {
        final var original =
                Component.literal("Open help")
                        .withStyle(style -> style.withBold(true).withInsertion("/example help"));
        final var decorated =
                ModFeedback.create(" Example ").decorate(ChatFormatting.GREEN, original);
        assertEquals("[Example] Open help", decorated.getString());
        assertEquals(0xAAAAAA, decorated.getStyle().getColor().getValue());
        final var body = decorated.getSiblings().getFirst();
        assertEquals(0x55FF55, body.getStyle().getColor().getValue());
        assertTrue(body.getStyle().isBold());
        assertEquals("/example help", body.getStyle().getInsertion());
        assertNull(original.getStyle().getColor());
        original.append(" changed");
        assertEquals("[Example] Open help", decorated.getString());
    }

    @Test
    void blankModNamesAreRejectedInsteadOfProducingAnEmptyPrefix() {
        assertThrows(IllegalArgumentException.class, () -> ModFeedback.create(" "));
    }
}

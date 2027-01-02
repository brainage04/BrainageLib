package io.github.brainage04.brainagelib.drops;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DropPoliciesTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void nullPoliciesAreRefusedWithoutBreakingTheRegisteredPolicies() {
        final IDropPolicy policy =
                new IDropPolicy() {
                    @Override
                    public boolean governs(final ServerPlayer player) {
                        return true;
                    }

                    @Override
                    public boolean delivers(final ServerPlayer player) {
                        return true;
                    }
                };
        assertThrows(
                NullPointerException.class,
                () -> DropPolicies.register(DropPolicies.DEFAULT_PRIORITY, null));
        assertThrows(NullPointerException.class, () -> DropPolicies.unregister(null));
        DropPolicies.register(DropPolicies.DEFAULT_PRIORITY, policy);
        try {
            assertSame(policy, DropPolicies.governing(null));
        } finally {
            DropPolicies.unregister(policy);
        }
        assertNull(DropPolicies.governing(null));
    }
}

package io.github.brainage04.brainagelib.drops;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class DropPolicies {
    public static final int DEFAULT_PRIORITY = 0;

    public static final int MATCH_PRIORITY = 100;

    private record Entry(int priority, IDropPolicy policy) {}

    // Replaced, never mutated in place, so the server thread reads without locking.
    private static volatile List<Entry> entries = List.of();

    private DropPolicies() {}

    public static synchronized void register(final int priority, final IDropPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        if (entries.stream().anyMatch(entry -> entry.policy() == policy)) {
            return;
        }
        final List<Entry> next = new ArrayList<>(entries);
        next.add(new Entry(priority, policy));
        next.sort(Comparator.comparingInt(Entry::priority).reversed());
        entries = List.copyOf(next);
    }

    public static synchronized void unregister(final IDropPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        final List<Entry> next = new ArrayList<>(entries);
        if (next.removeIf(entry -> entry.policy() == policy)) {
            entries = List.copyOf(next);
        }
    }

    public static @Nullable IDropPolicy governing(final ServerPlayer player) {
        for (Entry entry : entries) {
            if (entry.policy().governs(player)) {
                return entry.policy();
            }
        }
        return null;
    }

    public static boolean delivers(final ServerPlayer player) {
        final IDropPolicy policy = governing(player);
        return policy != null && policy.delivers(player);
    }

    public static boolean accepts(final ServerPlayer player, final ItemStack stack) {
        final IDropPolicy policy = governing(player);
        return policy != null && policy.accepts(player, stack);
    }
}

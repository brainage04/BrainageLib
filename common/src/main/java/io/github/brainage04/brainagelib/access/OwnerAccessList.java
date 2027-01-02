package io.github.brainage04.brainagelib.access;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

public final class OwnerAccessList<K> {
    private final Function<? super K, UUID> ownerOf;
    private final Runnable onChange;
    private final Map<K, Set<UUID>> guests = new HashMap<>();

    private OwnerAccessList(final Function<? super K, UUID> ownerOf, final Runnable onChange) {
        this.ownerOf = Objects.requireNonNull(ownerOf, "ownerOf");
        this.onChange = Objects.requireNonNull(onChange, "onChange");
    }

    public static OwnerAccessList<UUID> byOwner(final Runnable onChange) {
        return new OwnerAccessList<>(Function.identity(), onChange);
    }

    public static <K> OwnerAccessList<K> create(
            final Function<? super K, UUID> ownerOf, final Runnable onChange) {
        return new OwnerAccessList<>(ownerOf, onChange);
    }

    public boolean allows(final K key, final UUID player) {
        return player != null
                && (this.ownerOf.apply(key).equals(player)
                        || this.guests.getOrDefault(key, Set.of()).contains(player));
    }

    public Set<UUID> guests(final K key) {
        return Set.copyOf(this.guests.getOrDefault(key, Set.of()));
    }

    public int grant(final K key, final Collection<UUID> players) {
        final UUID owner = this.ownerOf.apply(key);
        Set<UUID> keyGuests = this.guests.get(key);
        int added = 0;
        for (UUID player : players) {
            if (player == null || owner.equals(player)) {
                continue;
            }
            if (keyGuests == null) {
                keyGuests = new LinkedHashSet<>();
                this.guests.put(key, keyGuests);
            }
            if (keyGuests.add(player)) {
                added++;
            }
        }
        if (added > 0) {
            this.onChange.run();
        }
        return added;
    }

    public int revoke(final K key, final Collection<UUID> players) {
        final Set<UUID> keyGuests = this.guests.get(key);
        if (keyGuests == null) {
            return 0;
        }
        final int before = keyGuests.size();
        keyGuests.removeAll(players);
        final int removed = before - keyGuests.size();
        if (keyGuests.isEmpty()) {
            this.guests.remove(key);
        }
        if (removed > 0) {
            this.onChange.run();
        }
        return removed;
    }

    public Map<K, Set<UUID>> snapshot() {
        final Map<K, Set<UUID>> copy = new HashMap<>();
        this.guests.forEach((key, keyGuests) -> copy.put(key, Set.copyOf(keyGuests)));
        return Map.copyOf(copy);
    }

    public void load(final Map<K, ? extends Collection<UUID>> saved) {
        this.guests.clear();
        saved.forEach(
                (key, players) -> {
                    if (key == null || players == null) {
                        return;
                    }
                    final Set<UUID> keyGuests = new LinkedHashSet<>(players);
                    keyGuests.remove(null);
                    keyGuests.remove(this.ownerOf.apply(key));
                    if (!keyGuests.isEmpty()) {
                        this.guests.put(key, keyGuests);
                    }
                });
    }
}

package io.github.brainage04.brainagelib.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class OwnerAccessListTest {
    private static final UUID OWNER = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");
    private static final UUID GUEST = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
    private static final UUID OTHER = UUID.fromString("16fd2706-8baf-433b-82eb-8c7fada847da");

    private final AtomicInteger changes = new AtomicInteger();
    private final OwnerAccessList<UUID> list =
            OwnerAccessList.byOwner(this.changes::incrementAndGet);

    private record Home(UUID owner, String name) {}

    @Test
    void theOwnerIsAlwaysAllowedAndOthersOnlyOnceGranted() {
        assertTrue(this.list.allows(OWNER, OWNER));
        assertFalse(this.list.allows(OWNER, GUEST));

        assertEquals(1, this.list.grant(OWNER, List.of(GUEST)));

        assertTrue(this.list.allows(OWNER, GUEST));
        assertFalse(this.list.allows(OWNER, OTHER));
        assertFalse(this.list.allows(GUEST, OWNER), "A grant goes one way");
    }

    @Test
    void grantCountsOnlyNewGuestsAndSkipsTheOwner() {
        assertEquals(2, this.list.grant(OWNER, List.of(GUEST, OWNER, OTHER)));
        assertEquals(1, this.changes.get());

        assertEquals(0, this.list.grant(OWNER, List.of(GUEST, OWNER)));
        assertEquals(
                1,
                this.changes.get(),
                "A grant that changes nothing does not mark the data changed");
        assertEquals(Set.of(GUEST, OTHER), this.list.guests(OWNER));
    }

    @Test
    void grantingOnlyTheOwnerStoresNothing() {
        assertEquals(0, this.list.grant(OWNER, List.of(OWNER)));

        assertEquals(Map.of(), this.list.snapshot(), "No owner is saved with an empty guest list");
        assertEquals(0, this.changes.get());
    }

    @Test
    void revokeCountsRemovedGuestsAndDropsAnEmptyOwner() {
        this.list.grant(OWNER, List.of(GUEST, OTHER));
        this.changes.set(0);

        assertEquals(1, this.list.revoke(OWNER, List.of(GUEST, OWNER)));
        assertEquals(1, this.changes.get());
        assertEquals(Set.of(OTHER), this.list.guests(OWNER));

        assertEquals(1, this.list.revoke(OWNER, List.of(OTHER)));
        assertEquals(Map.of(), this.list.snapshot());

        assertEquals(0, this.list.revoke(OWNER, List.of(OTHER)));
        assertEquals(0, this.list.revoke(GUEST, List.of(OWNER)));
        assertEquals(
                2, this.changes.get(), "Revokes that change nothing do not mark the data changed");
        assertTrue(this.list.allows(OWNER, OWNER), "Revoking never removes the owner");
    }

    @Test
    void keysNamingTheirOwnerKeepEachHomeApart() {
        final OwnerAccessList<Home> homes =
                OwnerAccessList.create(Home::owner, this.changes::incrementAndGet);
        final Home base = new Home(OWNER, "base");
        final Home farm = new Home(OWNER, "farm");

        assertEquals(0, homes.grant(base, List.of(OWNER)));
        assertEquals(1, homes.grant(base, List.of(GUEST)));

        assertTrue(homes.allows(base, GUEST));
        assertFalse(homes.allows(farm, GUEST));
        assertTrue(homes.allows(farm, OWNER));
        assertFalse(homes.allows(new Home(GUEST, "base"), OWNER));
    }

    @Test
    void snapshotAndLoadRoundTripWithoutMarkingChanges() {
        this.list.grant(OWNER, List.of(GUEST));
        this.list.grant(GUEST, List.of(OTHER));
        this.changes.set(0);
        final Map<UUID, Set<UUID>> saved = this.list.snapshot();

        final OwnerAccessList<UUID> loaded = OwnerAccessList.byOwner(this.changes::incrementAndGet);
        loaded.load(saved);

        assertEquals(saved, loaded.snapshot());
        assertTrue(loaded.allows(GUEST, OTHER));
        assertEquals(0, this.changes.get());
    }

    @Test
    void loadLeavesOutOwnersAsTheirOwnGuestsAndEmptyLists() {
        final Map<UUID, List<UUID>> saved = new HashMap<>();
        saved.put(OWNER, List.of(OWNER, GUEST));
        saved.put(GUEST, List.of(GUEST));
        saved.put(OTHER, List.of());

        this.list.grant(OTHER, List.of(OWNER));
        this.list.load(saved);

        assertEquals(
                Map.of(OWNER, Set.of(GUEST)), this.list.snapshot(), "Loading replaces every entry");
    }

    @Test
    void nullGuestsAreIgnoredByGrantLoadAndPredicates() {
        assertFalse(this.list.allows(OWNER, null));
        assertEquals(1, this.list.grant(OWNER, Arrays.asList(GUEST, null)));
        assertEquals(Set.of(GUEST), this.list.guests(OWNER));
        assertFalse(this.list.allows(OWNER, null));
        assertEquals(Map.of(OWNER, Set.of(GUEST)), this.list.snapshot());

        final Map<UUID, List<UUID>> saved = new HashMap<>();
        saved.put(OWNER, Arrays.asList(null, OWNER, OTHER));
        saved.put(GUEST, null);
        saved.put(null, List.of(GUEST));
        this.list.load(saved);
        assertEquals(Map.of(OWNER, Set.of(OTHER)), this.list.snapshot());
    }

    @Test
    void snapshotsAndGuestsAreCopies() {
        this.list.grant(OWNER, List.of(GUEST));
        final Map<UUID, Set<UUID>> snapshot = this.list.snapshot();
        final Set<UUID> guests = this.list.guests(OWNER);

        this.list.grant(OWNER, List.of(OTHER));

        assertEquals(Set.of(GUEST), snapshot.get(OWNER));
        assertEquals(Set.of(GUEST), guests);
        assertThrows(UnsupportedOperationException.class, () -> guests.add(OTHER));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove(OWNER));
    }
}

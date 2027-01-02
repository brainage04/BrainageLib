package io.github.brainage04.brainagelib.blocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.brainage04.brainagelib.blocks.ConnectedBlocks.EnumAdjacency;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class ConnectedBlocksTest {
    private static final BlockPos ORIGIN = new BlockPos(0, 64, 0);

    @Test
    void adjacencyDecidesWhichNeighboursConnect() {
        final BlockPos face = ORIGIN.east();
        final BlockPos edge = face.offset(1, 1, 0);
        final BlockPos corner = edge.offset(1, 1, 1);
        final Set<BlockPos> world = Set.of(face, edge, corner);
        assertEquals(List.of(face), find(world, 10, EnumAdjacency.FACES));
        assertEquals(List.of(face, edge), find(world, 10, EnumAdjacency.FACES_EDGES));
        assertEquals(
                List.of(face, edge, corner), find(world, 10, EnumAdjacency.FACES_EDGES_CORNERS));
    }

    @Test
    void adjacencyIncludesCountsOnlyOffsetsInTheNeighbourhood() {
        for (EnumAdjacency adjacency : EnumAdjacency.values()) {
            final int expected =
                    switch (adjacency) {
                        case FACES -> 6;
                        case FACES_EDGES -> 18;
                        case FACES_EDGES_CORNERS -> 26;
                    };
            int included = 0;
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        if (adjacency.includes(x, y, z)) {
                            included++;
                        }
                    }
                }
            }
            assertEquals(expected, included, adjacency + " neighbours");
            assertFalse(adjacency.includes(0, 0, 0), adjacency + " includes the origin");
            assertFalse(adjacency.includes(2, 0, 0), adjacency + " includes a non-neighbour");
            assertFalse(adjacency.includes(0, -2, 0), adjacency + " includes a non-neighbour");
            assertFalse(adjacency.includes(0, 0, Integer.MIN_VALUE));
        }
    }

    @Test
    void nearestComeFirstInAFixedOrderAndTheLimitCutsTheFarEnd() {
        final Set<BlockPos> world = new HashSet<>();
        for (int x = 1; x <= 5; x++) {
            world.add(ORIGIN.east(x));
        }
        world.add(ORIGIN.west());
        world.add(ORIGIN.below());
        assertEquals(
                List.of(ORIGIN.west(), ORIGIN.below(), ORIGIN.east(), ORIGIN.east(2)),
                find(world, 4, EnumAdjacency.FACES_EDGES_CORNERS));
        assertEquals(List.of(), find(world, 0, EnumAdjacency.FACES_EDGES_CORNERS));
    }

    @Test
    void eachPositionIsAskedOnceAndTheOriginNever() {
        final Set<BlockPos> world = new HashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(-2, 62, -2, 2, 66, 2)) {
            world.add(pos.immutable());
        }
        final List<BlockPos> asked = new ArrayList<>();
        final List<BlockPos> found =
                ConnectedBlocks.find(
                        ORIGIN,
                        1000,
                        EnumAdjacency.FACES_EDGES_CORNERS,
                        pos -> {
                            asked.add(pos.immutable());
                            return world.contains(pos);
                        });
        assertEquals(124, found.size(), "every block of the 5x5x5 cube but the origin");
        assertEquals(new HashSet<>(asked).size(), asked.size(), "a position was asked twice");
        assertFalse(asked.contains(ORIGIN), "the origin was asked");
    }

    private static List<BlockPos> find(
            final Set<BlockPos> world, final int limit, final EnumAdjacency adjacency) {
        return ConnectedBlocks.find(ORIGIN, limit, adjacency, world::contains);
    }
}

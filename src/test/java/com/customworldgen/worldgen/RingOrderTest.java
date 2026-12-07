package com.customworldgen.worldgen;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The live rebuild sweeps outwards in rings, so the terrain a player is standing in changes first and
 * the change spreads from there. If the order were wrong the sweep would still finish, but it would
 * appear to start somewhere off in the distance.
 */
class RingOrderTest {

    private static final ChunkPos ORIGIN = new ChunkPos(0, 0);

    /**
     * The property that matters: for each ring boundary, everything inside it is queued before
     * anything outside it. Within a single ring the order is unspecified — the sweep visits it by row,
     * so the far corner of a ring can legitimately precede its centre.
     */
    @Test
    void everyRingIsFinishedBeforeTheNextBegins() {
        List<ChunkPos> order = LiveWorldController.ringOrder(List.of(ORIGIN), 12, 4);

        for (int boundary = 4; boundary <= 12; boundary += 4) {
            int lastInside = -1;
            int firstOutside = Integer.MAX_VALUE;
            for (int i = 0; i < order.size(); i++) {
                if (ORIGIN.getChessboardDistance(order.get(i)) <= boundary) {
                    lastInside = i;
                } else if (firstOutside == Integer.MAX_VALUE) {
                    firstOutside = i;
                }
            }
            assertTrue(lastInside < firstOutside,
                    "a chunk beyond " + boundary + " was queued before one inside it");
        }
    }

    @Test
    void noChunkIsRebuiltTwice() {
        List<ChunkPos> order = LiveWorldController.ringOrder(List.of(ORIGIN), 12, 4);
        Set<ChunkPos> seen = new HashSet<>(order);
        assertEquals(order.size(), seen.size(), "a chunk would be rebuilt more than once");
    }

    /** Rings overshoot the view distance; the queue must stop at it. */
    @Test
    void theSweepStopsAtTheViewDistance() {
        List<ChunkPos> order = LiveWorldController.ringOrder(List.of(ORIGIN), 10, 4);
        for (ChunkPos pos : order) {
            assertTrue(ORIGIN.getChessboardDistance(pos) <= 10,
                    "queued a chunk at distance " + ORIGIN.getChessboardDistance(pos));
        }
        assertEquals(21 * 21, order.size(), "the whole view distance should be covered exactly once");
    }

    /** Two players near each other share chunks, which must be queued once. */
    @Test
    void overlappingPlayersDoNotDuplicateWork() {
        List<ChunkPos> order = LiveWorldController.ringOrder(
                List.of(ORIGIN, new ChunkPos(2, 0)), 4, 4);
        assertEquals(new HashSet<>(order).size(), order.size());
        assertTrue(order.contains(new ChunkPos(1, 0)));
    }
}

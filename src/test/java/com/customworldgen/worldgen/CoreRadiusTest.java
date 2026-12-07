package com.customworldgen.worldgen;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The live rebuild splits the work two ways: chunks far enough out are genuinely unloaded, erased and
 * regenerated, while the ones too close to unload are rebuilt in place.
 *
 * <p>The split has to be airtight in one direction in particular. A chunk that cannot be unloaded but
 * is treated as if it could would have its saved data erased while it is still loaded — and would then
 * be written straight back out from memory on the next save, undoing the erase and leaving the old
 * terrain in place for good.
 */
class CoreRadiusTest {

    /**
     * Minecraft will not take a view distance below two, so everything within two chunks of a player
     * stays loaded no matter how hard the sweep squeezes. The in-place pass must cover at least that
     * far.
     */
    @Test
    void theInPlacePassCoversEverythingThatCannotUnload() {
        assertTrue(LiveWorldController.CORE_RADIUS >= LiveWorldController.MIN_VIEW_DISTANCE,
                "chunks that never unload would be erased while still loaded");
    }

    @Test
    void chunksInsideTheCoreAreRebuiltInPlace() {
        List<ChunkPos> centres = List.of(new ChunkPos(0, 0));
        for (int dx = -LiveWorldController.CORE_RADIUS; dx <= LiveWorldController.CORE_RADIUS; dx++) {
            for (int dz = -LiveWorldController.CORE_RADIUS; dz <= LiveWorldController.CORE_RADIUS; dz++) {
                assertTrue(LiveWorldController.withinCore(centres, new ChunkPos(dx, dz)),
                        "chunk " + dx + "," + dz + " would be erased but never unloads");
            }
        }
    }

    @Test
    void chunksBeyondTheCoreAreLeftToTheSqueeze() {
        List<ChunkPos> centres = List.of(new ChunkPos(0, 0));
        int beyond = LiveWorldController.CORE_RADIUS + 1;
        assertFalse(LiveWorldController.withinCore(centres, new ChunkPos(beyond, 0)));
        assertFalse(LiveWorldController.withinCore(centres, new ChunkPos(0, beyond)));
    }

    /** With several players, a chunk near any of them counts as core. */
    @Test
    void anyPlayerNearbyMakesAChunkCore() {
        List<ChunkPos> centres = List.of(new ChunkPos(0, 0), new ChunkPos(50, 50));
        assertTrue(LiveWorldController.withinCore(centres, new ChunkPos(50, 51)));
        assertFalse(LiveWorldController.withinCore(centres, new ChunkPos(25, 25)));
    }
}

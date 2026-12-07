package com.customworldgen.worldgen;

import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Lets the live editor replace what a running level generates with.
 *
 * <p>Implemented by a mixin on {@code ChunkMap}, which owns all three pieces and keeps them final.
 * All three have to move together: the generator holds the rules, the random state holds the noise
 * compiled from those rules, and the structure state holds the placement grid derived from them, so
 * replacing only the generator would leave new chunks generating against stale noise.
 */
public interface LiveWorldGen {

    void customworldgen$swapGeneration(ChunkGenerator generator,
                                       RandomState randomState,
                                       ChunkGeneratorStructureState structureState);
}

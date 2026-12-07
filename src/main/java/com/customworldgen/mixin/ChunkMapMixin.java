package com.customworldgen.mixin;

import com.customworldgen.worldgen.LiveWorldGen;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Makes a running level's generation replaceable, for the live editor.
 *
 * <p>Nothing in vanilla ever changes these, so they are final; the live world type exists precisely
 * to change them while the world is running. The generator itself is reached through
 * {@code WorldGenContext}, a record, so it is replaced wholesale rather than mutated.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin implements LiveWorldGen {

    @Mutable
    @Shadow
    @Final
    private WorldGenContext worldGenContext;

    @Mutable
    @Shadow
    @Final
    private RandomState randomState;

    @Mutable
    @Shadow
    @Final
    private ChunkGeneratorStructureState chunkGeneratorState;

    @Override
    public void customworldgen$swapGeneration(ChunkGenerator generator,
                                              RandomState newRandomState,
                                              ChunkGeneratorStructureState structureState) {
        WorldGenContext old = this.worldGenContext;
        this.worldGenContext = new WorldGenContext(old.level(), generator, old.structureManager(),
                old.lightEngine(), old.mainThreadExecutor(), old.unsavedListener());
        this.randomState = newRandomState;
        this.chunkGeneratorState = structureState;
    }
}

package com.customworldgen.worldgen;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads and replaces the generator of any dimension.
 *
 * <p>Vanilla only offers {@code replaceOverworldGenerator}, so configuring the Nether and the End
 * means doing the swap by hand. This is the one place the mod's source differs meaningfully between
 * Minecraft versions — {@code WorldDimensions} holds a {@code Map} here and a {@code Registry} on
 * 1.20.1 — so it is isolated in its own class to keep every port to a single file.
 */
public final class WorldDimensionsSupport {

    private WorldDimensionsSupport() {
    }

    @Nullable
    public static ChunkGenerator generatorFor(WorldDimensions dimensions, ResourceKey<LevelStem> key) {
        LevelStem stem = dimensions.dimensions().get(key);
        return stem == null ? null : stem.generator();
    }

    /**
     * Returns a copy with one dimension's generator replaced, keeping its dimension type and every
     * other dimension untouched. A dimension the world does not have is left alone rather than
     * created, so this never invents a Nether for a datapack that removed it.
     */
    public static WorldDimensions replaceGenerator(WorldDimensions dimensions,
                                                   ResourceKey<LevelStem> key,
                                                   ChunkGenerator generator) {
        LevelStem existing = dimensions.dimensions().get(key);
        if (existing == null) {
            return dimensions;
        }
        // LinkedHashMap keeps dimension order stable, which keeps level.dat diffs readable.
        Map<ResourceKey<LevelStem>, LevelStem> replaced = new LinkedHashMap<>(dimensions.dimensions());
        replaced.put(key, new LevelStem(existing.type(), generator));
        return new WorldDimensions(replaced);
    }
}

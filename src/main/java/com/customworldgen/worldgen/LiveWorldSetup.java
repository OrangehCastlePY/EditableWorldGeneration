package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.rules.DimensionSlot;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldDimensions;

/**
 * Prepares a world created from the live world type.
 *
 * <p>The ordinary Custom type gets its generators from the editor's Save. The live type has no editor
 * at creation, so the conversion has to happen on the way out of the creation screen — otherwise the
 * preset's plain vanilla generators would be used and there would be nothing to edit in game.
 *
 * <p>Every dimension starts at its own defaults, so entering the world looks exactly like a normal
 * world until something is changed.
 */
public final class LiveWorldSetup {

    private LiveWorldSetup() {
    }

    public static WorldDimensions wrap(RegistryAccess registries, WorldDimensions dimensions) {
        WorldDimensions result = dimensions;
        for (DimensionSlot slot : DimensionSlot.values()) {
            ChunkGenerator existing = WorldDimensionsSupport.generatorFor(result, slot.stem());
            if (existing == null) {
                // A datapack may have removed this dimension entirely; nothing to configure.
                continue;
            }
            if (existing instanceof CustomChunkGenerator custom && custom.rules().live) {
                continue;
            }
            CustomRules rules = CustomRules.defaultsFor(slot);
            rules.live = true;
            result = WorldDimensionsSupport.replaceGenerator(result, slot.stem(),
                    CustomChunkGenerator.from(registries, existing, rules));
        }
        return result;
    }
}

package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import org.jetbrains.annotations.Nullable;

/**
 * Implemented on {@code ChunkGeneratorStructureState} by mixin so structure placement code can find
 * the rules for the world it is placing into, instead of consulting global state that would leak
 * between worlds.
 */
public interface RuleAwareStructureState {

    @Nullable
    CustomRules customworldgen$rules();
}

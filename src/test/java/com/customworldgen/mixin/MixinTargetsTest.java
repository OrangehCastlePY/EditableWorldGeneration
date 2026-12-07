package com.customworldgen.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.placement.BlockPredicateFilter;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Mixin targets are matched by name at class-load time, so a method that has been renamed or had
 * its signature changed produces a crash on startup rather than a build failure — and only on the
 * version that moved. Asserting the targets exist turns that into a failing build on the branch
 * that actually broke, which matters here because the same feature is carried across seven
 * Minecraft versions.
 */
class MixinTargetsTest {

    /** Gate for placing features on ground that would normally reject them. */
    @Test
    void blockStateExposesCanSurvive() {
        assertDoesNotThrow(() -> BlockBehaviour.BlockStateBase.class
                .getDeclaredMethod("canSurvive", LevelReader.class, BlockPos.class));
    }

    /** The placement-modifier half of the same gate. */
    @Test
    void blockPredicateFilterExposesShouldPlace() {
        assertDoesNotThrow(() -> BlockPredicateFilter.class
                .getDeclaredMethod("shouldPlace", PlacementContext.class, RandomSource.class, BlockPos.class));
    }
}

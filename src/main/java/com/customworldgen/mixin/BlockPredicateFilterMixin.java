package com.customworldgen.mixin;

import com.customworldgen.worldgen.ForcePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.BlockPredicateFilter;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The second half of forced placement: the filter a feature carries in its placement modifiers.
 *
 * <p>Survival is the common case and is handled by the block state itself, but the same filter also
 * runs predicates that name blocks or tags outright — "only on sand", "only on dirt" — which no
 * amount of forcing at the block level would satisfy once those blocks are gone.
 */
@Mixin(BlockPredicateFilter.class)
public abstract class BlockPredicateFilterMixin {

    @Inject(method = "shouldPlace", at = @At("HEAD"), cancellable = true)
    private void customworldgen$forcePlace(PlacementContext context, RandomSource random, BlockPos pos,
                                           CallbackInfoReturnable<Boolean> cir) {
        if (ForcePlacement.active()) {
            cir.setReturnValue(true);
        }
    }
}

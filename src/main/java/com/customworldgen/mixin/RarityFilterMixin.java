package com.customworldgen.mixin;

import com.customworldgen.worldgen.RuleLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies density rules to features gated by a one-in-N chance rather than by a count.
 *
 * <p>Rare features — geodes, fossils, dungeons — use this instead of a count modifier, so without
 * this hook their sliders would silently do nothing.
 */
@Mixin(RarityFilter.class)
public abstract class RarityFilterMixin {

    @Shadow
    @Final
    private int chance;

    @Inject(method = "shouldPlace", at = @At("HEAD"), cancellable = true)
    private void customworldgen$scaleChance(PlacementContext context, RandomSource random, BlockPos pos,
                                            CallbackInfoReturnable<Boolean> cir) {
        double multiplier = RuleLookup.multiplierFor(context);
        if (multiplier == 1.0) {
            return;
        }
        if (multiplier <= 0.0) {
            cir.setReturnValue(false);
            return;
        }
        // Clamped at 1: a multiplier past the point of "always" cannot place more than every chunk.
        double probability = Math.min(1.0, multiplier / this.chance);
        cir.setReturnValue(random.nextFloat() < probability);
    }
}

package com.customworldgen.mixin;

import com.customworldgen.worldgen.RuleLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Consumer;

/**
 * Scales "how many of this feature to try placing" by the matching rule.
 *
 * <p>Repeating placement is the count modifier every vanilla density is ultimately expressed through,
 * so acting on it covers trees, grass, ores and the rest from one place rather than special-casing
 * features.
 *
 * <p>26.3 turned {@code RepeatingPlacement} into an interface and replaced its position stream with a
 * default {@code modify} that feeds a consumer, and a default method on an interface is awkward and
 * fragile to inject into. The single place that calls it is a plain class, so the call is redirected
 * there instead: that also hands over the placement context, which is what identifies the feature and
 * so which rule applies — the count method alone does not have it.
 *
 * <p>The replacement mirrors the vanilla default exactly, emitting the position n times, so a
 * multiplier of 1 and any non-repeating modifier behave as if this were not here.
 */
@Mixin(FeaturePlacer.class)
public abstract class FeaturePlacerMixin {

    @Redirect(
            method = "place(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;"
                    + "Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/placement/PlacementModifier;"
                            + "modify(Lnet/minecraft/world/level/levelgen/placement/PlacementContext;"
                            + "Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;"
                            + "Ljava/util/function/Consumer;)V"))
    private void customworldgen$scaleCount(PlacementModifier modifier, PlacementContext context,
                                           RandomSource random, BlockPos pos, Consumer<BlockPos> output) {
        if (modifier instanceof RepeatingPlacement repeating) {
            double multiplier = RuleLookup.multiplierFor(context);
            if (multiplier != 1.0) {
                int scaled = RuleLookup.scaleCount(repeating.count(random, pos), multiplier, random);
                for (int i = 0; i < scaled; i++) {
                    output.accept(pos);
                }
                return;
            }
        }
        modifier.modify(context, random, pos, output);
    }
}

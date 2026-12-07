package com.customworldgen.mixin;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.worldgen.CarverRules;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.carver.CanyonWorldCarver;
import net.minecraft.world.level.levelgen.carver.CaveWorldCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Scales how often tunnel caves and ravines start.
 *
 * <p>Nudges the vanilla roll rather than replacing it: below 1x the carver is sometimes rejected
 * before vanilla decides, above 1x it is sometimes forced through. Randomness is only consumed when
 * a custom rule set is actually active, so vanilla worlds generate bit-for-bit as before.
 *
 * <p>26.3 folded the configured-carver wrapper away and made {@code WorldCarver} an interface that
 * each carver configures itself, so the two concrete carvers are targeted directly. Which rule
 * applies is decided by the receiver rather than by an unwrapped carver.
 */
@Mixin({CaveWorldCarver.class, CanyonWorldCarver.class})
public abstract class WorldCarverMixin {

    @Inject(method = "isStartChunk", at = @At("HEAD"), cancellable = true)
    private void customworldgen$scaleFrequency(RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        CustomRules rules = CarverRules.current();
        if (rules == null) {
            return;
        }
        double multiplier = (Object) this instanceof CanyonWorldCarver
                ? rules.caves.ravineFrequency
                : rules.caves.caveSize;

        if (Math.abs(multiplier - 1.0) < 1.0e-4) {
            return;
        }
        if (multiplier <= 0.0) {
            cir.setReturnValue(false);
            return;
        }
        if (multiplier < 1.0) {
            if (random.nextFloat() > multiplier) {
                cir.setReturnValue(false);
            }
            return;
        }
        if (random.nextFloat() < 1.0 - 1.0 / multiplier) {
            cir.setReturnValue(true);
        }
    }
}

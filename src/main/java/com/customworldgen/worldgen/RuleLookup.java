package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.jetbrains.annotations.Nullable;

/**
 * Bridges the placement system to the active rules.
 *
 * <p>Everything is derived from the {@link PlacementContext} rather than from any global state, so
 * the rules only ever apply to worlds that actually use the custom generator — a vanilla world open
 * in the same session is untouched.
 */
public final class RuleLookup {

    private RuleLookup() {
    }

    @Nullable
    public static CustomRules rulesFor(PlacementContext context) {
        return context.generator() instanceof CustomChunkGenerator custom ? custom.rules() : null;
    }

    /** 1.0 means "leave this feature exactly as vanilla placed it". */
    public static double multiplierFor(PlacementContext context) {
        CustomRules rules = rulesFor(context);
        if (rules == null) {
            return 1.0;
        }
        return context.topFeature()
                .map(feature -> FeatureClassifier.classify(feature).multiplier(rules))
                .orElse(1.0);
    }

    /**
     * Scales a whole-number count while preserving fractional densities: a multiplier of 0.5 on a
     * count of 1 becomes a 50% chance of one, not a guaranteed zero.
     */
    public static int scaleCount(int base, double multiplier, RandomSource random) {
        if (multiplier <= 0.0) {
            return 0;
        }
        double exact = base * multiplier;
        int whole = (int) exact;
        if (random.nextDouble() < exact - whole) {
            whole++;
        }
        return whole;
    }
}

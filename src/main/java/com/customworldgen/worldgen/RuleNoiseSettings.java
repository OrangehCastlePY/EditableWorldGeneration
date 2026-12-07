package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Rebuilds a {@link NoiseGeneratorSettings} with the user's terrain and cave rules folded in.
 *
 * <p>Everything here is expressed by wrapping the vanilla noise router's density functions with
 * vanilla arithmetic nodes, so the result stays fully serialisable and behaves identically on the
 * client preview and the real server-side generator.
 *
 * <p>26.3 moved three things this touches. The aquifer's noises left the router for
 * {@link Aquifer.Config}, ore veins became a material rule rather than a settings flag, and noise
 * cell size left {@code NoiseSettings} entirely — so the vertical-detail rule has nothing to act on
 * and is not registered on this version.
 */
public final class RuleNoiseSettings {

    /**
     * Lava level per generated settings object.
     *
     * <p>{@code NoiseBasedChunkGenerator} hardcodes the lava surface at y=-54 inside a private
     * helper, so the mixin that overrides it needs a way to find the rule that produced a given
     * settings instance. Keyed by identity because two rule sets can be value-equal yet belong to
     * different generators. Weak keys keep discarded preview settings from piling up.
     */
    private static final Map<NoiseGeneratorSettings, Integer> LAVA_LEVELS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private RuleNoiseSettings() {
    }

    /** Returns the configured lava surface for these settings, or {@code null} if unmodified. */
    public static Integer lavaLevelFor(NoiseGeneratorSettings settings) {
        return LAVA_LEVELS.get(settings);
    }

    /**
     * Produces a direct (inline) holder rather than a registry reference: these settings exist only
     * for this one world, so there is nothing sensible to register them under.
     */
    public static Holder<NoiseGeneratorSettings> apply(Holder<NoiseGeneratorSettings> base, CustomRules rules) {
        NoiseGeneratorSettings source = base.value();
        NoiseGeneratorSettings result = new NoiseGeneratorSettings(
                source.noiseSettings(),
                source.defaultBlock(),
                source.defaultFluid(),
                router(source.noiseRouter(), rules),
                materialRule(source.materialRule(), rules),
                source.spawnTarget(),
                rules.terrain.seaLevel,
                source.disableMobGeneration(),
                aquifers(source.aquifers(), rules),
                source.useLegacyRandomSource(),
                source.debugFunctions()
        );
        if (rules.caves.lavaLevel != -54) {
            LAVA_LEVELS.put(result, rules.caves.lavaLevel);
        }
        return Holder.direct(result);
    }

    private static NoiseRouter router(NoiseRouter base, CustomRules rules) {
        return new NoiseRouter(
                offset(base.temperature(), rules.biomes.temperatureBias),
                offset(base.vegetation(), rules.biomes.humidityBias),
                // Continents drive the land/ocean split: stretch it for landmass size, then bias it
                // down to drown more of the map or up to dry it out.
                offset(landmass(base.continents(), rules.terrain.continentScale),
                        (1.0 - rules.biomes.oceanScale) * 0.15),
                scale(base.erosion(), rules.terrain.erosion),
                depth(base.depth(), rules),
                offset(scale(base.ridges(), rules.terrain.jaggedness), rules.biomes.weirdnessBias),
                depthDriven(base.chunkSurfaceLevel(), rules),
                caves(depthDriven(base.finalDensity(), rules), rules)
        );
    }

    /**
     * Stretches the continent pattern horizontally.
     *
     * <p>Earlier versions needed a mod-owned density function to sample its argument at scaled
     * coordinates. 26.3 makes that unnecessary: a noise node carries its own horizontal frequency,
     * and dividing that is exactly equivalent to dividing the coordinates feeding it, so the rule is
     * applied by rewriting the vanilla nodes instead of wrapping them. Nothing mod-owned ends up in
     * the router, which is also why the result stays serialisable without a custom codec.
     *
     * <p>Every noise inside the subtree is rewritten, not just the outermost one, because the shift
     * noises that offset the sampling position are part of the same pattern.
     */
    private static DensityFunction landmass(DensityFunction continents, double scale) {
        if (Math.abs(scale - 1.0) < 1.0e-4) {
            return continents;
        }
        double frequency = 1.0 / Math.max(scale, 0.05);

        DfRewriteRule rule = new DfRewriteRule() {
            @Override
            public DensityFunction rewrite(DensityFunction input) {
                DensityFunction walked = input.rewriteChildren(this);
                if (walked instanceof NoiseFunction noise) {
                    return new NoiseFunction(noise.noise(), noise.xzScale() * frequency, noise.yScale(),
                            noise.shiftX(), noise.shiftY(), noise.shiftZ());
                }
                return walked;
            }
        };
        return rule.rewrite(continents);
    }

    /**
     * Cave roominess now lives on the aquifer rather than the router, since that is where the barrier
     * noise moved. Settings without an aquifer config are left alone.
     */
    private static Optional<Aquifer.Config> aquifers(Optional<Aquifer.Config> base, CustomRules rules) {
        if (!rules.caves.aquifers) {
            return Optional.empty();
        }
        return base.map(config -> new Aquifer.Config(
                scale(config.barrierNoise(), rules.caves.cheeseCaveScale),
                config.fluidLevelFloodednessNoise(),
                config.fluidLevelSpreadNoise(),
                config.lavaNoise(),
                config.exclusion(),
                config.surfaceLevel()));
    }

    /**
     * Large ore veins are a material rule in 26.3 instead of a settings flag, so switching them off
     * means dropping those nodes out of the rule tree. The tree is rebuilt rather than mutated, and
     * only the two composite node types need walking — everything else is a leaf.
     */
    private static Holder<MaterialRule> materialRule(Holder<MaterialRule> base, CustomRules rules) {
        if (rules.ores.largeOreVeins) {
            return base;
        }
        return Holder.direct(withoutOreVeins(base.value()));
    }

    private static MaterialRule withoutOreVeins(MaterialRule rule) {
        if (rule instanceof SequenceRule sequence) {
            List<MaterialRule> kept = new ArrayList<>(sequence.sequence().size());
            for (MaterialRule child : sequence.sequence()) {
                if (child instanceof OreVeinRule) {
                    continue;
                }
                kept.add(withoutOreVeins(child));
            }
            return new SequenceRule(List.copyOf(kept));
        }
        if (rule instanceof ConditionRule condition) {
            MaterialRule inner = condition.thenRun();
            // A condition guarding nothing but veins becomes an empty sequence rather than being
            // dropped, so the surrounding tree keeps its shape.
            if (inner instanceof OreVeinRule) {
                return new SequenceRule(List.of());
            }
            return new ConditionRule(condition.ifTrue(), withoutOreVeins(inner));
        }
        return rule;
    }

    /**
     * Terrain amplitude lives in the depth gradient. Density crosses zero where {@code depth} and
     * the terrain noise cancel out, so a shallower gradient lets the noise push the surface further
     * from its base height — taller mountains and deeper valleys — while a steeper one flattens it.
     * Multiplying the final density instead would do nothing at all, since scaling by a positive
     * constant leaves the zero crossing exactly where it was.
     */
    private static DensityFunction depth(DensityFunction depth, CustomRules rules) {
        return offset(scale(depth, 1.0 / Math.max(rules.terrain.heightScale, 0.05)), rules.terrain.heightOffset);
    }

    /**
     * The composed densities already contain the vanilla depth term, so the same amplitude change
     * has to be reapplied to them rather than only to the standalone depth function.
     */
    private static DensityFunction depthDriven(DensityFunction density, CustomRules rules) {
        return offset(scale(density, 1.0 / Math.max(rules.terrain.heightScale, 0.05)), rules.terrain.heightOffset);
    }

    /**
     * Caves are where the final density dips below zero underground. Biasing the whole field
     * upwards fills them in; biasing it down hollows the world out. The coefficient is small on
     * purpose — density sits close to zero near the surface, so a large bias would drown the map.
     */
    private static DensityFunction caves(DensityFunction finalDensity, CustomRules rules) {
        if (!rules.caves.noiseCaves) {
            // Pushing the field firmly solid removes noise caves without touching carvers.
            return offset(finalDensity, 0.5);
        }
        return offset(finalDensity, (1.0 - rules.caves.caveDensity) * 0.1);
    }

    private static DensityFunction scale(DensityFunction function, double factor) {
        return Math.abs(factor - 1.0) < 1.0e-4 ? function : function.mul((float) factor);
    }

    private static DensityFunction offset(DensityFunction function, double amount) {
        return Math.abs(amount) < 1.0e-4 ? function : function.add((float) amount);
    }
}

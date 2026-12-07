package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.rules.DimensionSlot;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Builds the world's random state the way world creation does.
 *
 * <p>This is the path that actually ran when landmass size was changed. On 26.3 the landmass rule
 * rewrites the vanilla noise nodes instead of wrapping them in a mod-owned function, so what is
 * being checked here is that the rewritten router still compiles into samplers — the failure mode
 * that version replaced is gone, but a malformed rewrite would surface in the same place.
 */
class RandomStateWiringTest {

    private static HolderLookup.Provider registries;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = VanillaRegistries.createWorldLookup();
    }

    private static void buildRandomState(double landmass) {
        HolderGetter<NoiseGeneratorSettings> settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS);
        HolderGetter<NormalNoise> noises = registries.lookupOrThrow(Registries.NOISE);
        Holder<NoiseGeneratorSettings> overworld = settings.getOrThrow(NoiseGeneratorSettings.OVERWORLD);

        CustomRules rules = CustomRules.defaultsFor(DimensionSlot.OVERWORLD);
        rules.terrain.continentScale = landmass;

        Holder<NoiseGeneratorSettings> custom = RuleNoiseSettings.apply(overworld, rules);
        RandomState state = assertTimeoutPreemptively(Duration.ofSeconds(30),
                () -> RandomState.create(noises, 12345L, custom.value()),
                "building the random state did not finish for landmass size " + landmass);
        // 26.3 compiles the router into samplers rather than exposing it, so the check is that a
        // sampler can be built for the function the landmass rule rewrote.
        DensityFunction continents = custom.value().noiseRouter().continents();
        assertNotNull(state.getSampler(continents));
    }

    /** The default, which never crashed because no wrapper is created at that scale. */
    @Test
    void landmassOfOneWires() {
        buildRandomState(1.0);
    }

    /** Anything other than 1 puts a mod-owned function into the router. */
    @Test
    void largerLandmassWires() {
        buildRandomState(2.5);
    }

    @Test
    void smallerLandmassWires() {
        buildRandomState(0.4);
    }
}

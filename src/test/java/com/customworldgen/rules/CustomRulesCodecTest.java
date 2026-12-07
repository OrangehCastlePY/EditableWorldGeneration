package com.customworldgen.rules;

import com.mojang.serialization.DataResult;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rules codec is used both for exported settings files and for the copy stored inside the
 * world, so a round-trip failure would mean a shared preset silently loses settings — or worse, a
 * world reopening with different generation than it was created with.
 */
class CustomRulesCodecTest {

    /** Rule definitions reference registry keys, which Minecraft refuses to build unbootstrapped. */
    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void roundTripsEveryCategory() {
        WorldRules world = WorldRules.defaults();
        world.name = "Islands";
        CustomRules original = world.get(DimensionSlot.OVERWORLD);
        original.terrain.heightScale = 2.5;
        original.terrain.seaLevel = 96;
        original.terrain.floatingIslands = true;
        original.caves.caveDensity = 0.0;
        original.caves.lavaLevel = -20;
        original.biomes.disabledBiomes = Set.of("minecraft:desert", "minecraft:badlands");
        original.biomes.singleBiome = Optional.of("minecraft:plains");
        original.biomes.temperatureBias = -0.4;
        original.vegetation.treeDensity = 4.0;
        original.vegetation.treesEnabled = false;
        original.ores.diamond = 3.5;
        original.ores.largeOreVeins = false;
        original.structures.disabledSets = Set.of("minecraft:villages");
        original.structures.frequency = 2.0;
        original.features.geodeFrequency = 0.0;
        original.features.icebergs = false;

        String json = RulesIO.toJson(world);
        DataResult<WorldRules> parsed = RulesIO.fromJson(json);

        assertTrue(parsed.result().isPresent(), () -> "failed to parse: " + parsed);
        assertEquals(world, parsed.result().get());
    }

    @Test
    void missingFieldsFallBackToDefaults() {
        // This is the compatibility guarantee: a settings file written before a rule existed, or by
        // a different version, still loads instead of being rejected.
        DataResult<WorldRules> parsed = RulesIO.fromJson("{}");

        assertTrue(parsed.result().isPresent(), () -> "failed to parse: " + parsed);
        assertEquals(WorldRules.defaults(), parsed.result().get());
    }

    @Test
    void partialFileKeepsStatedValuesAndDefaultsTheRest() {
        DataResult<WorldRules> parsed = RulesIO.fromJson("""
                {"terrain": {"sea_level": 120}}
                """);

        assertTrue(parsed.result().isPresent(), () -> "failed to parse: " + parsed);
        CustomRules rules = parsed.result().get().get(DimensionSlot.OVERWORLD);
        assertEquals(120, rules.terrain.seaLevel);
        assertEquals(1.0, rules.terrain.heightScale);
        assertEquals(1.0, rules.vegetation.treeDensity);
    }

    @Test
    void outOfRangeValuesAreClamped() {
        // A hand-edited or corrupt file must not be able to produce a generator that misbehaves.
        DataResult<WorldRules> parsed = RulesIO.fromJson("""
                {"terrain": {"sea_level": 99999, "height_scale": -50.0},
                 "vegetation": {"tree_density": 1000.0}}
                """);

        assertTrue(parsed.result().isPresent(), () -> "failed to parse: " + parsed);
        CustomRules rules = parsed.result().get().get(DimensionSlot.OVERWORLD);
        assertEquals(200, rules.terrain.seaLevel);
        assertEquals(0.1, rules.terrain.heightScale, 1.0e-6);
        assertEquals(8.0, rules.vegetation.treeDensity, 1.0e-6);
    }

    @Test
    void malformedJsonReportsAnErrorInsteadOfThrowing() {
        DataResult<WorldRules> parsed = RulesIO.fromJson("not json at all {");
        assertTrue(parsed.error().isPresent(), "expected a parse error");
    }

    @Test
    void eachDimensionRoundTripsIndependently() {
        WorldRules world = WorldRules.defaults();
        world.get(DimensionSlot.OVERWORLD).terrain.seaLevel = 100;
        world.get(DimensionSlot.NETHER).caves.caveDensity = 2.5;
        world.get(DimensionSlot.END).vegetation.treesEnabled = false;

        DataResult<WorldRules> parsed = RulesIO.fromJson(RulesIO.toJson(world));

        assertTrue(parsed.result().isPresent(), () -> "failed to parse: " + parsed);
        WorldRules result = parsed.result().get();
        assertEquals(100, result.get(DimensionSlot.OVERWORLD).terrain.seaLevel);
        assertEquals(2.5, result.get(DimensionSlot.NETHER).caves.caveDensity, 1.0e-6);
        assertTrue(!result.get(DimensionSlot.END).vegetation.treesEnabled);
        // Untouched dimensions keep their own vanilla sea level, not the overworld's 63. Getting
        // this wrong floods the End up to y=63 and raises the Nether's lava sea.
        assertEquals(32, result.get(DimensionSlot.NETHER).terrain.seaLevel);
        assertEquals(0, result.get(DimensionSlot.END).terrain.seaLevel);
    }

    @Test
    void legacySingleDimensionFileImportsAsOverworld() {
        // Settings exported before the Nether and End tabs existed have no dimension keys at all.
        // They must still load, with their rules landing on the overworld rather than being lost.
        DataResult<WorldRules> parsed = RulesIO.fromJson("""
                {"format_version": 1, "name": "Old Preset",
                 "terrain": {"sea_level": 90, "height_scale": 2.0},
                 "vegetation": {"tree_density": 3.0}}
                """);

        assertTrue(parsed.result().isPresent(), () -> "failed to parse: " + parsed);
        WorldRules result = parsed.result().get();
        assertEquals("Old Preset", result.name);
        assertEquals(90, result.get(DimensionSlot.OVERWORLD).terrain.seaLevel);
        assertEquals(2.0, result.get(DimensionSlot.OVERWORLD).terrain.heightScale, 1.0e-6);
        assertEquals(3.0, result.get(DimensionSlot.OVERWORLD).vegetation.treeDensity, 1.0e-6);
        // The dimensions the old file said nothing about get their own vanilla defaults.
        assertEquals(CustomRules.defaultsFor(DimensionSlot.NETHER), result.get(DimensionSlot.NETHER));
        assertEquals(CustomRules.defaultsFor(DimensionSlot.END), result.get(DimensionSlot.END));
    }

    @Test
    void copyIsIndependentOfTheOriginal() {
        // Cancel in the editor relies on this: the scratch copy must not alias the saved rules.
        CustomRules original = CustomRules.defaults();
        CustomRules copy = original.copy();
        copy.terrain.seaLevel = 10;
        copy.biomes.disabledBiomes.add("minecraft:swamp");

        assertEquals(63, original.terrain.seaLevel);
        assertTrue(original.biomes.disabledBiomes.isEmpty());
    }

    @Test
    void eachDimensionOffersOnlyItsOwnContent() {
        // The End has no grass or flowers and no overworld ores; the Nether has fungi and quartz
        // rather than trees and coal. A slider that silently does nothing is worse than no slider.
        assertTrue(ruleIds(RuleCategory.VEGETATION, DimensionSlot.OVERWORLD)
                .containsAll(java.util.List.of("vegetation.grass_density", "vegetation.tree_density")));

        java.util.List<String> endVegetation = ruleIds(RuleCategory.VEGETATION, DimensionSlot.END);
        assertTrue(endVegetation.contains("vegetation.chorus_plant_density"));
        assertTrue(!endVegetation.contains("vegetation.grass_density"));
        assertTrue(!endVegetation.contains("vegetation.flower_density"));
        assertTrue(!endVegetation.contains("vegetation.tree_density"));

        java.util.List<String> netherVegetation = ruleIds(RuleCategory.VEGETATION, DimensionSlot.NETHER);
        assertTrue(netherVegetation.contains("vegetation.nether_fungus_density"));
        assertTrue(!netherVegetation.contains("vegetation.kelp_density"));

        java.util.List<String> netherOres = ruleIds(RuleCategory.ORES, DimensionSlot.NETHER);
        assertTrue(netherOres.contains("ores.quartz"));
        assertTrue(netherOres.contains("ores.ancient_debris"));
        assertTrue(!netherOres.contains("ores.coal"));

        assertTrue(!ruleIds(RuleCategory.ORES, DimensionSlot.END).contains("ores.diamond"));
    }

    @Test
    void everyRuleIsOfferedSomewhere() {
        // Guards against a rule being tagged with a dimension set that excludes all three, which
        // would hide it from the editor entirely while still sitting in the settings file.
        for (RuleDef<?> def : RuleRegistry.all()) {
            boolean anywhere = false;
            for (DimensionSlot slot : DimensionSlot.values()) {
                anywhere |= def.appliesTo(slot);
            }
            assertTrue(anywhere, () -> def.id + " applies to no dimension");
        }
    }

    private static java.util.List<String> ruleIds(RuleCategory category, DimensionSlot slot) {
        return RuleRegistry.forCategory(category, slot).stream().map(d -> d.id).toList();
    }

    @Test
    void dimensionDefaultsMatchVanillaSeaLevels() {
        // The regression that made an End preview look like a flooded overworld: these values are
        // written straight into the generator's noise settings, so a wrong default is not cosmetic.
        assertEquals(63, CustomRules.defaultsFor(DimensionSlot.OVERWORLD).terrain.seaLevel);
        assertEquals(32, CustomRules.defaultsFor(DimensionSlot.NETHER).terrain.seaLevel);
        assertEquals(0, CustomRules.defaultsFor(DimensionSlot.END).terrain.seaLevel);

        // A fresh rule set must count as untouched, or every dimension would be wrapped in a custom
        // generator the moment the editor is opened.
        WorldRules fresh = WorldRules.defaults();
        for (DimensionSlot slot : DimensionSlot.values()) {
            assertTrue(fresh.isDefault(slot), () -> slot + " should start at its own defaults");
        }
    }

    @Test
    void resettingATabRestoresThatDimensionsDefaults() {
        WorldRules world = WorldRules.defaults();
        CustomRules nether = world.get(DimensionSlot.NETHER);
        nether.terrain.seaLevel = 100;
        nether.terrain.heightScale = 3.0;

        RuleRegistry.resetCategory(nether, RuleCategory.TERRAIN, DimensionSlot.NETHER);

        assertEquals(32, nether.terrain.seaLevel);
        assertEquals(1.0, nether.terrain.heightScale, 1.0e-6);
    }

    @Test
    void blockRulesRoundTripAndStayEmptyByDefault() {
        assertTrue(CustomRules.defaults().blocks.isEmpty(),
                "a fresh rule set must not make generation pay for the block sweep");

        WorldRules world = WorldRules.defaults();
        CustomRules overworld = world.get(DimensionSlot.OVERWORLD);
        overworld.blocks.disabled = Set.of("minecraft:gravel");
        overworld.blocks.replacements = java.util.Map.of("minecraft:diorite", "minecraft:stone");

        DataResult<WorldRules> parsed = RulesIO.fromJson(RulesIO.toJson(world));
        assertTrue(parsed.result().isPresent(), () -> "failed to parse: " + parsed);

        CustomRules result = parsed.result().get().get(DimensionSlot.OVERWORLD);
        assertTrue(result.blocks.disabled.contains("minecraft:gravel"));
        assertEquals("minecraft:stone", result.blocks.replacements.get("minecraft:diorite"));
        assertTrue(!result.blocks.isEmpty());
    }
}

package com.customworldgen.rules;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.customworldgen.rules.DimensionSlot.END;
import static com.customworldgen.rules.DimensionSlot.NETHER;
import static com.customworldgen.rules.DimensionSlot.OVERWORLD;
import static com.customworldgen.rules.RuleCategory.BIOMES;
import static com.customworldgen.rules.RuleCategory.BLOCKS;
import static com.customworldgen.rules.RuleCategory.CAVES;
import static com.customworldgen.rules.RuleCategory.FEATURES;
import static com.customworldgen.rules.RuleCategory.ORES;
import static com.customworldgen.rules.RuleCategory.STRUCTURES;
import static com.customworldgen.rules.RuleCategory.TERRAIN;
import static com.customworldgen.rules.RuleCategory.VEGETATION;
import static com.customworldgen.rules.RuleDef.BoolRule;
import static com.customworldgen.rules.RuleDef.DoubleRule;
import static com.customworldgen.rules.RuleDef.DoubleRule.Format.MULTIPLIER;
import static com.customworldgen.rules.RuleDef.DoubleRule.Format.OFFSET;
import static com.customworldgen.rules.RuleDef.IdSetRule;
import static com.customworldgen.rules.RuleDef.IntRule;

/**
 * Every editable rule, in editor display order.
 *
 * <p>Rules are tagged with the dimensions they apply to. Anything left untagged applies everywhere;
 * the rest is deliberately scoped, because the three dimensions generate genuinely different
 * content — the End has no grass, flowers or iron, and the Nether has fungi and quartz where the
 * overworld has trees and coal.
 */
public final class RuleRegistry {

    private static final List<RuleDef<?>> ALL = new ArrayList<>();
    private static final Map<RuleCategory, List<RuleDef<?>>> BY_CATEGORY = new EnumMap<>(RuleCategory.class);

    static {
        // --- Terrain -------------------------------------------------------------------------
        add(new DoubleRule("terrain.height_scale", TERRAIN, 0.1, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.terrain.heightScale, (r, v) -> r.terrain.heightScale = v));
        add(new DoubleRule("terrain.height_offset", TERRAIN, -1.0, 1.0, 0.05, 0.0, OFFSET,
                r -> r.terrain.heightOffset, (r, v) -> r.terrain.heightOffset = v));
        add(new DoubleRule("terrain.continent_scale", TERRAIN, 0.25, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.terrain.continentScale, (r, v) -> r.terrain.continentScale = v).only(OVERWORLD));
        add(new DoubleRule("terrain.erosion", TERRAIN, 0.0, 3.0, 0.05, 1.0, MULTIPLIER,
                r -> r.terrain.erosion, (r, v) -> r.terrain.erosion = v));
        add(new DoubleRule("terrain.jaggedness", TERRAIN, 0.0, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.terrain.jaggedness, (r, v) -> r.terrain.jaggedness = v));
        // terrain.squash is not registered on 26.3: noise cell size left NoiseSettings, so the
        // vertical-detail slider would have nothing to act on. The field stays in CustomRules so
        // settings files written by other versions still load.
        // The End has no fluid sea, so a sea level there would control nothing.
        add(new IntRule("terrain.sea_level", TERRAIN, -64, 200, 63,
                r -> r.terrain.seaLevel, (r, v) -> r.terrain.seaLevel = v).only(OVERWORLD, NETHER));
        add(new BoolRule("terrain.amplified", TERRAIN, false,
                r -> r.terrain.amplified, (r, v) -> r.terrain.amplified = v).only(OVERWORLD));
        add(new BoolRule("terrain.floating_islands", TERRAIN, false,
                r -> r.terrain.floatingIslands, (r, v) -> r.terrain.floatingIslands = v).only(OVERWORLD));
        add(new BoolRule("terrain.flat_bedrock", TERRAIN, false,
                r -> r.terrain.flatBedrock, (r, v) -> r.terrain.flatBedrock = v).only(OVERWORLD, NETHER));

        // --- Caves ---------------------------------------------------------------------------
        add(new DoubleRule("caves.cave_density", CAVES, 0.0, 3.0, 0.05, 1.0, MULTIPLIER,
                r -> r.caves.caveDensity, (r, v) -> r.caves.caveDensity = v));
        add(new DoubleRule("caves.cave_size", CAVES, 0.25, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.caves.caveSize, (r, v) -> r.caves.caveSize = v).only(OVERWORLD, NETHER));
        add(new DoubleRule("caves.cheese_cave_scale", CAVES, 0.0, 3.0, 0.05, 1.0, MULTIPLIER,
                r -> r.caves.cheeseCaveScale, (r, v) -> r.caves.cheeseCaveScale = v));
        add(new DoubleRule("caves.ravine_frequency", CAVES, 0.0, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.caves.ravineFrequency, (r, v) -> r.caves.ravineFrequency = v).only(OVERWORLD));
        add(new IntRule("caves.lava_level", CAVES, -64, 120, -54,
                r -> r.caves.lavaLevel, (r, v) -> r.caves.lavaLevel = v).only(OVERWORLD, NETHER));
        add(new BoolRule("caves.noise_caves", CAVES, true,
                r -> r.caves.noiseCaves, (r, v) -> r.caves.noiseCaves = v));
        add(new BoolRule("caves.carvers", CAVES, true,
                r -> r.caves.carvers, (r, v) -> r.caves.carvers = v).only(OVERWORLD, NETHER));
        add(new BoolRule("caves.aquifers", CAVES, true,
                r -> r.caves.aquifers, (r, v) -> r.caves.aquifers = v).only(OVERWORLD, NETHER));

        // --- Biomes --------------------------------------------------------------------------
        add(IdSetRule.biomes("biomes.disabled", BIOMES,
                r -> r.biomes.disabledBiomes, (r, v) -> r.biomes.disabledBiomes = v));
        add(new DoubleRule("biomes.biome_scale", BIOMES, 0.25, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.biomes.biomeScale, (r, v) -> r.biomes.biomeScale = v));
        // End biomes are chosen by distance from the centre island, not by climate.
        add(new DoubleRule("biomes.temperature_bias", BIOMES, -1.0, 1.0, 0.05, 0.0, OFFSET,
                r -> r.biomes.temperatureBias, (r, v) -> r.biomes.temperatureBias = v).only(OVERWORLD, NETHER));
        add(new DoubleRule("biomes.humidity_bias", BIOMES, -1.0, 1.0, 0.05, 0.0, OFFSET,
                r -> r.biomes.humidityBias, (r, v) -> r.biomes.humidityBias = v).only(OVERWORLD, NETHER));
        add(new DoubleRule("biomes.weirdness_bias", BIOMES, -1.0, 1.0, 0.05, 0.0, OFFSET,
                r -> r.biomes.weirdnessBias, (r, v) -> r.biomes.weirdnessBias = v).only(OVERWORLD));
        add(new DoubleRule("biomes.ocean_scale", BIOMES, 0.0, 3.0, 0.05, 1.0, MULTIPLIER,
                r -> r.biomes.oceanScale, (r, v) -> r.biomes.oceanScale = v).only(OVERWORLD));
        add(new BoolRule("biomes.beaches", BIOMES, true,
                r -> r.biomes.beaches, (r, v) -> r.biomes.beaches = v).only(OVERWORLD));

        // --- Vegetation ----------------------------------------------------------------------
        // The two toggles are dimension-neutral: "large plants" covers trees, huge fungi and
        // chorus plants, and "ground cover" covers everything low-growing.
        add(new BoolRule("vegetation.trees_enabled", VEGETATION, true,
                r -> r.vegetation.treesEnabled, (r, v) -> r.vegetation.treesEnabled = v));
        add(new BoolRule("vegetation.vegetation_enabled", VEGETATION, true,
                r -> r.vegetation.vegetationEnabled, (r, v) -> r.vegetation.vegetationEnabled = v));

        add(new DoubleRule("vegetation.tree_density", VEGETATION, 0.0, 8.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.treeDensity, (r, v) -> r.vegetation.treeDensity = v).only(OVERWORLD));
        add(new DoubleRule("vegetation.tree_clumping", VEGETATION, 0.0, 3.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.treeClumping, (r, v) -> r.vegetation.treeClumping = v).only(OVERWORLD));
        add(new DoubleRule("vegetation.grass_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.grassDensity, (r, v) -> r.vegetation.grassDensity = v).only(OVERWORLD));
        add(new DoubleRule("vegetation.flower_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.flowerDensity, (r, v) -> r.vegetation.flowerDensity = v).only(OVERWORLD));
        add(new DoubleRule("vegetation.mushroom_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.mushroomDensity, (r, v) -> r.vegetation.mushroomDensity = v).only(OVERWORLD));
        add(new DoubleRule("vegetation.cactus_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.cactusDensity, (r, v) -> r.vegetation.cactusDensity = v).only(OVERWORLD));
        add(new DoubleRule("vegetation.sugar_cane_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.sugarCaneDensity, (r, v) -> r.vegetation.sugarCaneDensity = v).only(OVERWORLD));
        add(new DoubleRule("vegetation.kelp_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.kelpDensity, (r, v) -> r.vegetation.kelpDensity = v).only(OVERWORLD));

        add(new DoubleRule("vegetation.nether_fungus_density", VEGETATION, 0.0, 8.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.netherFungusDensity,
                (r, v) -> r.vegetation.netherFungusDensity = v).only(NETHER));
        add(new DoubleRule("vegetation.nether_vegetation_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.netherVegetationDensity,
                (r, v) -> r.vegetation.netherVegetationDensity = v).only(NETHER));
        add(new DoubleRule("vegetation.vine_density", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.vineDensity, (r, v) -> r.vegetation.vineDensity = v).only(NETHER));

        add(new DoubleRule("vegetation.chorus_plant_density", VEGETATION, 0.0, 8.0, 0.05, 1.0, MULTIPLIER,
                r -> r.vegetation.chorusPlantDensity,
                (r, v) -> r.vegetation.chorusPlantDensity = v).only(END));


        // Ground detail from 1.21.4 onward. Shown on the Vegetation tab alongside the older
        // ground cover, though it lives in its own data group.
        add(new DoubleRule("flora.leaf_litter", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.leafLitter, (r, v) -> r.flora.leafLitter = v).only(OVERWORLD));
        add(new DoubleRule("flora.wildflowers", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.wildflowers, (r, v) -> r.flora.wildflowers = v).only(OVERWORLD));
        add(new DoubleRule("flora.firefly_bush", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.fireflyBush, (r, v) -> r.flora.fireflyBush = v).only(OVERWORLD));
        add(new DoubleRule("flora.bush", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.bush, (r, v) -> r.flora.bush = v).only(OVERWORLD));
        add(new DoubleRule("flora.dry_grass", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.dryGrass, (r, v) -> r.flora.dryGrass = v).only(OVERWORLD));
        add(new DoubleRule("flora.cactus_flower", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.cactusFlower, (r, v) -> r.flora.cactusFlower = v).only(OVERWORLD));
        add(new DoubleRule("flora.fallen_trees", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.fallenTrees, (r, v) -> r.flora.fallenTrees = v).only(OVERWORLD));
        add(new DoubleRule("flora.pale_moss", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.paleMoss, (r, v) -> r.flora.paleMoss = v).only(OVERWORLD));
        add(new DoubleRule("flora.eyeblossom", VEGETATION, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.flora.eyeblossom, (r, v) -> r.flora.eyeblossom = v).only(OVERWORLD));

        // --- Ores ----------------------------------------------------------------------------
        add(new DoubleRule("ores.global_density", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.globalDensity, (r, v) -> r.ores.globalDensity = v));
        add(new DoubleRule("ores.vein_size", ORES, 0.25, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.veinSize, (r, v) -> r.ores.veinSize = v));
        add(new DoubleRule("ores.coal", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.coal, (r, v) -> r.ores.coal = v).only(OVERWORLD));
        add(new DoubleRule("ores.iron", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.iron, (r, v) -> r.ores.iron = v).only(OVERWORLD));
        add(new DoubleRule("ores.copper", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.copper, (r, v) -> r.ores.copper = v).only(OVERWORLD));
        add(new DoubleRule("ores.gold", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.gold, (r, v) -> r.ores.gold = v).only(OVERWORLD));
        add(new DoubleRule("ores.redstone", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.redstone, (r, v) -> r.ores.redstone = v).only(OVERWORLD));
        add(new DoubleRule("ores.lapis", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.lapis, (r, v) -> r.ores.lapis = v).only(OVERWORLD));
        add(new DoubleRule("ores.diamond", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.diamond, (r, v) -> r.ores.diamond = v).only(OVERWORLD));
        add(new DoubleRule("ores.emerald", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.emerald, (r, v) -> r.ores.emerald = v).only(OVERWORLD));
        add(new BoolRule("ores.large_ore_veins", ORES, true,
                r -> r.ores.largeOreVeins, (r, v) -> r.ores.largeOreVeins = v).only(OVERWORLD));

        add(new DoubleRule("ores.quartz", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.quartz, (r, v) -> r.ores.quartz = v).only(NETHER));
        add(new DoubleRule("ores.ancient_debris", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.ancientDebris, (r, v) -> r.ores.ancientDebris = v).only(NETHER));
        add(new DoubleRule("ores.nether_gold", ORES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.ores.netherGold, (r, v) -> r.ores.netherGold = v).only(NETHER));

        // --- Structures ----------------------------------------------------------------------
        add(new BoolRule("structures.enabled", STRUCTURES, true,
                r -> r.structures.enabled, (r, v) -> r.structures.enabled = v));
        add(new DoubleRule("structures.frequency", STRUCTURES, 0.0, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.structures.frequency, (r, v) -> r.structures.frequency = v));
        add(new DoubleRule("structures.separation", STRUCTURES, 0.25, 4.0, 0.05, 1.0, MULTIPLIER,
                r -> r.structures.separation, (r, v) -> r.structures.separation = v));
        add(new BoolRule("structures.strongholds", STRUCTURES, true,
                r -> r.structures.strongholds, (r, v) -> r.structures.strongholds = v).only(OVERWORLD));
        add(IdSetRule.structureSets("structures.disabled", STRUCTURES,
                r -> r.structures.disabledSets, (r, v) -> r.structures.disabledSets = v));

        // --- Other features ------------------------------------------------------------------
        add(new BoolRule("features.surface_decoration", FEATURES, true,
                r -> r.features.surfaceDecoration, (r, v) -> r.features.surfaceDecoration = v));
        add(new DoubleRule("features.lake_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.lakeFrequency, (r, v) -> r.features.lakeFrequency = v).only(OVERWORLD));
        add(new DoubleRule("features.lava_lake_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.lavaLakeFrequency,
                (r, v) -> r.features.lavaLakeFrequency = v).only(OVERWORLD, NETHER));
        add(new DoubleRule("features.spring_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.springFrequency,
                (r, v) -> r.features.springFrequency = v).only(OVERWORLD, NETHER));
        add(new DoubleRule("features.geode_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.geodeFrequency, (r, v) -> r.features.geodeFrequency = v).only(OVERWORLD));
        add(new DoubleRule("features.dungeon_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.dungeonFrequency, (r, v) -> r.features.dungeonFrequency = v).only(OVERWORLD));
        add(new DoubleRule("features.fossil_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.fossilFrequency,
                (r, v) -> r.features.fossilFrequency = v).only(OVERWORLD, NETHER));
        add(new DoubleRule("features.boulder_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.boulderFrequency, (r, v) -> r.features.boulderFrequency = v).only(OVERWORLD));
        add(new BoolRule("features.icebergs", FEATURES, true,
                r -> r.features.icebergs, (r, v) -> r.features.icebergs = v).only(OVERWORLD));

        add(new DoubleRule("features.glowstone_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.glowstoneFrequency,
                (r, v) -> r.features.glowstoneFrequency = v).only(NETHER));
        add(new DoubleRule("features.fire_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.fireFrequency, (r, v) -> r.features.fireFrequency = v).only(NETHER));
        add(new DoubleRule("features.basalt_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.basaltFrequency, (r, v) -> r.features.basaltFrequency = v).only(NETHER));

        add(new DoubleRule("features.end_island_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.endIslandFrequency,
                (r, v) -> r.features.endIslandFrequency = v).only(END));
        add(new DoubleRule("features.end_gateway_frequency", FEATURES, 0.0, 6.0, 0.05, 1.0, MULTIPLIER,
                r -> r.features.endGatewayFrequency,
                (r, v) -> r.features.endGatewayFrequency = v).only(END));

        // --- Blocks --------------------------------------------------------------------------
        add(IdSetRule.blocks("blocks.disabled", BLOCKS,
                r -> r.blocks.disabled, (r, v) -> r.blocks.disabled = v));
        add(new BoolRule("blocks.force_place", BLOCKS, false,
                r -> r.blocks.forcePlace, (r, v) -> r.blocks.forcePlace = v));
    }

    private RuleRegistry() {
    }

    private static void add(RuleDef<?> def) {
        ALL.add(def);
        BY_CATEGORY.computeIfAbsent(def.category, c -> new ArrayList<>()).add(def);
    }

    public static List<RuleDef<?>> all() {
        return ALL;
    }

    public static List<RuleDef<?>> forCategory(RuleCategory category) {
        return BY_CATEGORY.getOrDefault(category, List.of());
    }

    /** The rules of a category that actually do something in the given dimension. */
    public static List<RuleDef<?>> forCategory(RuleCategory category, DimensionSlot slot) {
        return forCategory(category).stream().filter(def -> def.appliesTo(slot)).toList();
    }

    /**
     * Used by the editor's "Reset tab" action; only touches rules that tab actually shows.
     *
     * <p>Copies from the dimension's own defaults rather than each rule's declared default, so
     * resetting the Nether's terrain restores its lava sea at 32 instead of dropping the overworld's
     * 63 on it.
     */
    public static void resetCategory(CustomRules rules, RuleCategory category, DimensionSlot slot) {
        CustomRules baseline = CustomRules.defaultsFor(slot);
        for (RuleDef<?> def : forCategory(category, slot)) {
            copy(def, baseline, rules);
        }
    }

    private static <T> void copy(RuleDef<T> def, CustomRules from, CustomRules to) {
        def.set(to, def.get(from));
    }
}

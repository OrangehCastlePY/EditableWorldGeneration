package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;

/** What a placed feature is, so the matching density rule can be applied to it. */
public enum FeatureCategory {
    // Overworld vegetation
    TREE,
    GRASS,
    FLOWER,
    MUSHROOM,
    CACTUS,
    SUGAR_CANE,
    KELP,

    // Nether and End vegetation
    NETHER_FUNGUS,
    NETHER_VEGETATION,
    VINES,
    CHORUS_PLANT,

    // Ground detail from 1.21.4 onward
    LEAF_LITTER,
    WILDFLOWER,
    FIREFLY_BUSH,
    BUSH,
    DRY_GRASS,
    CACTUS_FLOWER,
    FALLEN_TREE,
    PALE_MOSS,
    EYEBLOSSOM,

    // Ores
    ORE_COAL,
    ORE_IRON,
    ORE_COPPER,
    ORE_GOLD,
    ORE_REDSTONE,
    ORE_LAPIS,
    ORE_DIAMOND,
    ORE_EMERALD,
    ORE_QUARTZ,
    ORE_ANCIENT_DEBRIS,
    ORE_NETHER_GOLD,
    ORE_OTHER,

    // Other features
    LAKE,
    LAVA_LAKE,
    SPRING,
    GEODE,
    DUNGEON,
    FOSSIL,
    BOULDER,
    ICEBERG,
    GLOWSTONE,
    FIRE,
    BASALT,
    END_ISLAND,
    END_GATEWAY,

    /** Anything unrecognised — left at vanilla rates rather than guessed at. */
    OTHER;

    /** The density multiplier this category should be scaled by, or 1.0 to leave it alone. */
    public double multiplier(CustomRules rules) {
        CustomRules.Vegetation vegetation = rules.vegetation;
        CustomRules.Ores ores = rules.ores;
        CustomRules.Features features = rules.features;
        CustomRules.Flora flora = rules.flora;

        return switch (this) {
            // "Large plants" covers trees, the Nether's huge fungi and the End's chorus plants —
            // each dimension's equivalent of the same thing.
            case TREE -> large(vegetation, vegetation.treeDensity);
            case NETHER_FUNGUS -> large(vegetation, vegetation.netherFungusDensity);
            case CHORUS_PLANT -> large(vegetation, vegetation.chorusPlantDensity);

            case GRASS -> ground(vegetation, vegetation.grassDensity);
            case FLOWER -> ground(vegetation, vegetation.flowerDensity);
            case MUSHROOM -> ground(vegetation, vegetation.mushroomDensity);
            case CACTUS -> ground(vegetation, vegetation.cactusDensity);
            case SUGAR_CANE -> ground(vegetation, vegetation.sugarCaneDensity);
            case KELP -> ground(vegetation, vegetation.kelpDensity);
            case NETHER_VEGETATION -> ground(vegetation, vegetation.netherVegetationDensity);
            case VINES -> ground(vegetation, vegetation.vineDensity);

            case LEAF_LITTER -> ground(vegetation, flora.leafLitter);
            case WILDFLOWER -> ground(vegetation, flora.wildflowers);
            case FIREFLY_BUSH -> ground(vegetation, flora.fireflyBush);
            case BUSH -> ground(vegetation, flora.bush);
            case DRY_GRASS -> ground(vegetation, flora.dryGrass);
            case CACTUS_FLOWER -> ground(vegetation, flora.cactusFlower);
            case PALE_MOSS -> ground(vegetation, flora.paleMoss);
            case EYEBLOSSOM -> ground(vegetation, flora.eyeblossom);
            // A fallen tree is a tree, so it follows the large-plant toggle.
            case FALLEN_TREE -> large(vegetation, flora.fallenTrees);

            case ORE_COAL -> ores.globalDensity * ores.coal;
            case ORE_IRON -> ores.globalDensity * ores.iron;
            case ORE_COPPER -> ores.globalDensity * ores.copper;
            case ORE_GOLD -> ores.globalDensity * ores.gold;
            case ORE_REDSTONE -> ores.globalDensity * ores.redstone;
            case ORE_LAPIS -> ores.globalDensity * ores.lapis;
            case ORE_DIAMOND -> ores.globalDensity * ores.diamond;
            case ORE_EMERALD -> ores.globalDensity * ores.emerald;
            case ORE_QUARTZ -> ores.globalDensity * ores.quartz;
            case ORE_ANCIENT_DEBRIS -> ores.globalDensity * ores.ancientDebris;
            case ORE_NETHER_GOLD -> ores.globalDensity * ores.netherGold;
            case ORE_OTHER -> ores.globalDensity;

            case LAKE -> features.lakeFrequency;
            case LAVA_LAKE -> features.lavaLakeFrequency;
            case SPRING -> features.springFrequency;
            case GEODE -> features.geodeFrequency;
            case DUNGEON -> features.dungeonFrequency;
            case FOSSIL -> features.fossilFrequency;
            case BOULDER -> features.surfaceDecoration ? features.boulderFrequency : 0.0;
            case ICEBERG -> features.icebergs ? 1.0 : 0.0;
            case GLOWSTONE -> features.glowstoneFrequency;
            case FIRE -> features.fireFrequency;
            case BASALT -> features.surfaceDecoration ? features.basaltFrequency : 0.0;
            case END_ISLAND -> features.endIslandFrequency;
            case END_GATEWAY -> features.endGatewayFrequency;
            case OTHER -> 1.0;
        };
    }

    private static double large(CustomRules.Vegetation vegetation, double density) {
        return vegetation.treesEnabled ? density : 0.0;
    }

    private static double ground(CustomRules.Vegetation vegetation, double density) {
        return vegetation.vegetationEnabled ? density : 0.0;
    }
}

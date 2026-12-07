package com.customworldgen.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The complete set of user-editable world generation rules.
 *
 * <p>These are mutable on purpose: the editor screen binds widgets straight to the fields via
 * {@link RuleDef} accessors, and the screen works on a scratch copy so "Cancel" is just a discard.
 *
 * <p>Every codec field is optional with a default. That is what makes settings files forward and
 * backward compatible — a file exported before a rule existed still loads, and a file containing
 * rules from a newer version loads with the unknown ones ignored rather than erroring out.
 */
public class CustomRules {

    /** Bumped only on a breaking layout change; unknown-but-parseable files still load. */
    public static final int FORMAT_VERSION = 1;

    public static final Codec<CustomRules> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("format_version", FORMAT_VERSION).forGetter(r -> r.formatVersion),
            Codec.STRING.optionalFieldOf("name", "Custom").forGetter(r -> r.name),
            Terrain.CODEC.optionalFieldOf("terrain", new Terrain()).forGetter(r -> r.terrain),
            Caves.CODEC.optionalFieldOf("caves", new Caves()).forGetter(r -> r.caves),
            Biomes.CODEC.optionalFieldOf("biomes", new Biomes()).forGetter(r -> r.biomes),
            Vegetation.CODEC.optionalFieldOf("vegetation", new Vegetation()).forGetter(r -> r.vegetation),
            Ores.CODEC.optionalFieldOf("ores", new Ores()).forGetter(r -> r.ores),
            Structures.CODEC.optionalFieldOf("structures", new Structures()).forGetter(r -> r.structures),
            Features.CODEC.optionalFieldOf("features", new Features()).forGetter(r -> r.features),
            Flora.CODEC.optionalFieldOf("flora", new Flora()).forGetter(r -> r.flora),
            BlockRules.CODEC.optionalFieldOf("blocks", new BlockRules()).forGetter(r -> r.blocks),
            Codec.BOOL.optionalFieldOf("live", false).forGetter(r -> r.live)
    ).apply(i, CustomRules::new));

    public int formatVersion;
    public String name;
    public Terrain terrain;
    public Caves caves;
    public Biomes biomes;
    public Vegetation vegetation;
    public Ores ores;
    public Structures structures;
    public Features features;
    /**
     * Ground detail added from 1.21.4 onward.
     *
     * <p>A separate group purely because {@link Vegetation} is already at fourteen codec fields and
     * a record codec group tops out at sixteen. These rules still appear on the Vegetation tab —
     * where a rule lives in the data and which tab shows it are independent.
     */
    public Flora flora;
    public BlockRules blocks;
    /**
     * Marks a world created from the live world type.
     *
     * <p>Stored with the rules because they are already written into the dimension's generator, which
     * is the only per-world place the mod owns. It is what tells the client to put the editor on
     * screen when the world is entered, so it has to survive a save and reload.
     *
     * <p>Counted in {@link #equals}, which matters: the editor unwraps a generator back to vanilla
     * when a dimension is left at defaults, and a live world would otherwise lose the flag the moment
     * someone reset a tab.
     */
    public boolean live;

    public CustomRules(int formatVersion, String name, Terrain terrain, Caves caves, Biomes biomes,
                       Vegetation vegetation, Ores ores, Structures structures, Features features,
                       Flora flora, BlockRules blocks, boolean live) {
        this.formatVersion = formatVersion;
        this.name = name;
        this.terrain = terrain;
        this.caves = caves;
        this.biomes = biomes;
        this.vegetation = vegetation;
        this.ores = ores;
        this.structures = structures;
        this.features = features;
        this.flora = flora;
        this.blocks = blocks;
        this.live = live;
    }

    public CustomRules() {
        this(FORMAT_VERSION, "Custom", new Terrain(), new Caves(), new Biomes(),
                new Vegetation(), new Ores(), new Structures(), new Features(), new Flora(),
                new BlockRules(), false);
    }

    public static CustomRules defaults() {
        return new CustomRules();
    }

    /**
     * Defaults matching what the dimension actually generates.
     *
     * <p>Sea level is the one rule whose vanilla value differs per dimension — 63 in the overworld,
     * 32 for the Nether's lava sea, 0 in the End. These rules are written straight into the
     * generator's noise settings, so defaulting every dimension to 63 does not merely mislabel a
     * slider: it floods the End up to y=63 and lifts the Nether's lava sea by thirty blocks.
     */
    public static CustomRules defaultsFor(DimensionSlot slot) {
        CustomRules rules = new CustomRules();
        rules.terrain.seaLevel = switch (slot) {
            case OVERWORLD -> 63;
            case NETHER -> 32;
            case END -> 0;
        };
        return rules;
    }

    /** Deep copy — the editor mutates a scratch copy so Cancel can simply throw it away. */
    public CustomRules copy() {
        return new CustomRules(formatVersion, name, terrain.copy(), caves.copy(), biomes.copy(),
                vegetation.copy(), ores.copy(), structures.copy(), features.copy(), flora.copy(),
                blocks.copy(), live);
    }

    /**
     * Clamps every value into its declared range. Applied after loading any external file so a
     * hand-edited or corrupt settings file cannot produce a generator that crashes or hangs.
     */
    public CustomRules sanitised() {
        for (RuleDef<?> def : RuleRegistry.all()) {
            def.clamp(this);
        }
        return this;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CustomRules other)) return false;
        return Objects.equals(name, other.name)
                && terrain.equals(other.terrain)
                && caves.equals(other.caves)
                && biomes.equals(other.biomes)
                && vegetation.equals(other.vegetation)
                && ores.equals(other.ores)
                && structures.equals(other.structures)
                && features.equals(other.features)
                && flora.equals(other.flora)
                && blocks.equals(other.blocks)
                && live == other.live;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, terrain, caves, biomes, vegetation, ores, structures, features, flora,
                blocks, live);
    }

    // ------------------------------------------------------------------------------------------
    // Terrain
    // ------------------------------------------------------------------------------------------

    public static class Terrain {
        public static final Codec<Terrain> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("height_scale", 1.0).forGetter(t -> t.heightScale),
                Codec.DOUBLE.optionalFieldOf("height_offset", 0.0).forGetter(t -> t.heightOffset),
                Codec.DOUBLE.optionalFieldOf("continent_scale", 1.0).forGetter(t -> t.continentScale),
                Codec.DOUBLE.optionalFieldOf("erosion", 1.0).forGetter(t -> t.erosion),
                Codec.DOUBLE.optionalFieldOf("jaggedness", 1.0).forGetter(t -> t.jaggedness),
                Codec.DOUBLE.optionalFieldOf("squash", 1.0).forGetter(t -> t.squash),
                Codec.INT.optionalFieldOf("sea_level", 63).forGetter(t -> t.seaLevel),
                Codec.BOOL.optionalFieldOf("amplified", false).forGetter(t -> t.amplified),
                Codec.BOOL.optionalFieldOf("floating_islands", false).forGetter(t -> t.floatingIslands),
                Codec.BOOL.optionalFieldOf("flat_bedrock", false).forGetter(t -> t.flatBedrock)
        ).apply(i, Terrain::new));

        public double heightScale, heightOffset, continentScale, erosion, jaggedness, squash;
        public int seaLevel;
        public boolean amplified, floatingIslands, flatBedrock;

        public Terrain(double heightScale, double heightOffset, double continentScale, double erosion,
                       double jaggedness, double squash, int seaLevel, boolean amplified,
                       boolean floatingIslands, boolean flatBedrock) {
            this.heightScale = heightScale;
            this.heightOffset = heightOffset;
            this.continentScale = continentScale;
            this.erosion = erosion;
            this.jaggedness = jaggedness;
            this.squash = squash;
            this.seaLevel = seaLevel;
            this.amplified = amplified;
            this.floatingIslands = floatingIslands;
            this.flatBedrock = flatBedrock;
        }

        public Terrain() {
            this(1.0, 0.0, 1.0, 1.0, 1.0, 1.0, 63, false, false, false);
        }

        public Terrain copy() {
            return new Terrain(heightScale, heightOffset, continentScale, erosion, jaggedness,
                    squash, seaLevel, amplified, floatingIslands, flatBedrock);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Terrain t)) return false;
            return Double.compare(heightScale, t.heightScale) == 0
                    && Double.compare(heightOffset, t.heightOffset) == 0
                    && Double.compare(continentScale, t.continentScale) == 0
                    && Double.compare(erosion, t.erosion) == 0
                    && Double.compare(jaggedness, t.jaggedness) == 0
                    && Double.compare(squash, t.squash) == 0
                    && seaLevel == t.seaLevel && amplified == t.amplified
                    && floatingIslands == t.floatingIslands && flatBedrock == t.flatBedrock;
        }

        @Override
        public int hashCode() {
            return Objects.hash(heightScale, heightOffset, continentScale, erosion, jaggedness,
                    squash, seaLevel, amplified, floatingIslands, flatBedrock);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Caves
    // ------------------------------------------------------------------------------------------

    public static class Caves {
        public static final Codec<Caves> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("cave_density", 1.0).forGetter(c -> c.caveDensity),
                Codec.DOUBLE.optionalFieldOf("cave_size", 1.0).forGetter(c -> c.caveSize),
                Codec.DOUBLE.optionalFieldOf("ravine_frequency", 1.0).forGetter(c -> c.ravineFrequency),
                Codec.DOUBLE.optionalFieldOf("cheese_cave_scale", 1.0).forGetter(c -> c.cheeseCaveScale),
                Codec.BOOL.optionalFieldOf("noise_caves", true).forGetter(c -> c.noiseCaves),
                Codec.BOOL.optionalFieldOf("aquifers", true).forGetter(c -> c.aquifers),
                Codec.BOOL.optionalFieldOf("carvers", true).forGetter(c -> c.carvers),
                Codec.INT.optionalFieldOf("lava_level", -54).forGetter(c -> c.lavaLevel)
        ).apply(i, Caves::new));

        public double caveDensity, caveSize, ravineFrequency, cheeseCaveScale;
        public boolean noiseCaves, aquifers, carvers;
        public int lavaLevel;

        public Caves(double caveDensity, double caveSize, double ravineFrequency, double cheeseCaveScale,
                     boolean noiseCaves, boolean aquifers, boolean carvers, int lavaLevel) {
            this.caveDensity = caveDensity;
            this.caveSize = caveSize;
            this.ravineFrequency = ravineFrequency;
            this.cheeseCaveScale = cheeseCaveScale;
            this.noiseCaves = noiseCaves;
            this.aquifers = aquifers;
            this.carvers = carvers;
            this.lavaLevel = lavaLevel;
        }

        public Caves() {
            this(1.0, 1.0, 1.0, 1.0, true, true, true, -54);
        }

        public Caves copy() {
            return new Caves(caveDensity, caveSize, ravineFrequency, cheeseCaveScale,
                    noiseCaves, aquifers, carvers, lavaLevel);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Caves c)) return false;
            return Double.compare(caveDensity, c.caveDensity) == 0
                    && Double.compare(caveSize, c.caveSize) == 0
                    && Double.compare(ravineFrequency, c.ravineFrequency) == 0
                    && Double.compare(cheeseCaveScale, c.cheeseCaveScale) == 0
                    && noiseCaves == c.noiseCaves && aquifers == c.aquifers
                    && carvers == c.carvers && lavaLevel == c.lavaLevel;
        }

        @Override
        public int hashCode() {
            return Objects.hash(caveDensity, caveSize, ravineFrequency, cheeseCaveScale,
                    noiseCaves, aquifers, carvers, lavaLevel);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Biomes
    // ------------------------------------------------------------------------------------------

    public static class Biomes {
        public static final Codec<Biomes> CODEC = RecordCodecBuilder.create(i -> i.group(
                stringSet().optionalFieldOf("disabled_biomes", Set.of()).forGetter(b -> b.disabledBiomes),
                Codec.STRING.optionalFieldOf("single_biome").forGetter(b -> b.singleBiome),
                Codec.DOUBLE.optionalFieldOf("biome_scale", 1.0).forGetter(b -> b.biomeScale),
                Codec.DOUBLE.optionalFieldOf("temperature_bias", 0.0).forGetter(b -> b.temperatureBias),
                Codec.DOUBLE.optionalFieldOf("humidity_bias", 0.0).forGetter(b -> b.humidityBias),
                Codec.DOUBLE.optionalFieldOf("weirdness_bias", 0.0).forGetter(b -> b.weirdnessBias),
                Codec.DOUBLE.optionalFieldOf("ocean_scale", 1.0).forGetter(b -> b.oceanScale),
                Codec.BOOL.optionalFieldOf("beaches", true).forGetter(b -> b.beaches)
        ).apply(i, Biomes::new));

        /** Biome ids the user has switched off; the biome source remaps them to the nearest survivor. */
        public Set<String> disabledBiomes;
        /** When present every biome slot resolves to this one id. */
        public Optional<String> singleBiome;
        public double biomeScale, temperatureBias, humidityBias, weirdnessBias, oceanScale;
        public boolean beaches;

        public Biomes(Set<String> disabledBiomes, Optional<String> singleBiome, double biomeScale,
                      double temperatureBias, double humidityBias, double weirdnessBias,
                      double oceanScale, boolean beaches) {
            this.disabledBiomes = new LinkedHashSet<>(disabledBiomes);
            this.singleBiome = singleBiome;
            this.biomeScale = biomeScale;
            this.temperatureBias = temperatureBias;
            this.humidityBias = humidityBias;
            this.weirdnessBias = weirdnessBias;
            this.oceanScale = oceanScale;
            this.beaches = beaches;
        }

        public Biomes() {
            this(Set.of(), Optional.empty(), 1.0, 0.0, 0.0, 0.0, 1.0, true);
        }

        public Biomes copy() {
            return new Biomes(disabledBiomes, singleBiome, biomeScale, temperatureBias,
                    humidityBias, weirdnessBias, oceanScale, beaches);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Biomes b)) return false;
            return disabledBiomes.equals(b.disabledBiomes)
                    && singleBiome.equals(b.singleBiome)
                    && Double.compare(biomeScale, b.biomeScale) == 0
                    && Double.compare(temperatureBias, b.temperatureBias) == 0
                    && Double.compare(humidityBias, b.humidityBias) == 0
                    && Double.compare(weirdnessBias, b.weirdnessBias) == 0
                    && Double.compare(oceanScale, b.oceanScale) == 0
                    && beaches == b.beaches;
        }

        @Override
        public int hashCode() {
            return Objects.hash(disabledBiomes, singleBiome, biomeScale, temperatureBias,
                    humidityBias, weirdnessBias, oceanScale, beaches);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Vegetation
    // ------------------------------------------------------------------------------------------

    public static class Vegetation {
        public static final Codec<Vegetation> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("tree_density", 1.0).forGetter(v -> v.treeDensity),
                Codec.DOUBLE.optionalFieldOf("tree_clumping", 1.0).forGetter(v -> v.treeClumping),
                Codec.DOUBLE.optionalFieldOf("grass_density", 1.0).forGetter(v -> v.grassDensity),
                Codec.DOUBLE.optionalFieldOf("flower_density", 1.0).forGetter(v -> v.flowerDensity),
                Codec.DOUBLE.optionalFieldOf("mushroom_density", 1.0).forGetter(v -> v.mushroomDensity),
                Codec.DOUBLE.optionalFieldOf("cactus_density", 1.0).forGetter(v -> v.cactusDensity),
                Codec.DOUBLE.optionalFieldOf("sugar_cane_density", 1.0).forGetter(v -> v.sugarCaneDensity),
                Codec.DOUBLE.optionalFieldOf("kelp_density", 1.0).forGetter(v -> v.kelpDensity),
                Codec.DOUBLE.optionalFieldOf("nether_fungus_density", 1.0).forGetter(v -> v.netherFungusDensity),
                Codec.DOUBLE.optionalFieldOf("nether_vegetation_density", 1.0).forGetter(v -> v.netherVegetationDensity),
                Codec.DOUBLE.optionalFieldOf("vine_density", 1.0).forGetter(v -> v.vineDensity),
                Codec.DOUBLE.optionalFieldOf("chorus_plant_density", 1.0).forGetter(v -> v.chorusPlantDensity),
                Codec.BOOL.optionalFieldOf("trees_enabled", true).forGetter(v -> v.treesEnabled),
                Codec.BOOL.optionalFieldOf("vegetation_enabled", true).forGetter(v -> v.vegetationEnabled)
        ).apply(i, Vegetation::new));

        public double treeDensity, treeClumping, grassDensity, flowerDensity, mushroomDensity,
                cactusDensity, sugarCaneDensity, kelpDensity,
                netherFungusDensity, netherVegetationDensity, vineDensity, chorusPlantDensity;
        public boolean treesEnabled, vegetationEnabled;

        public Vegetation(double treeDensity, double treeClumping, double grassDensity, double flowerDensity,
                          double mushroomDensity, double cactusDensity, double sugarCaneDensity,
                          double kelpDensity, double netherFungusDensity, double netherVegetationDensity,
                          double vineDensity, double chorusPlantDensity,
                          boolean treesEnabled, boolean vegetationEnabled) {
            this.treeDensity = treeDensity;
            this.treeClumping = treeClumping;
            this.grassDensity = grassDensity;
            this.flowerDensity = flowerDensity;
            this.mushroomDensity = mushroomDensity;
            this.cactusDensity = cactusDensity;
            this.sugarCaneDensity = sugarCaneDensity;
            this.kelpDensity = kelpDensity;
            this.netherFungusDensity = netherFungusDensity;
            this.netherVegetationDensity = netherVegetationDensity;
            this.vineDensity = vineDensity;
            this.chorusPlantDensity = chorusPlantDensity;
            this.treesEnabled = treesEnabled;
            this.vegetationEnabled = vegetationEnabled;
        }

        public Vegetation() {
            this(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, true, true);
        }

        public Vegetation copy() {
            return new Vegetation(treeDensity, treeClumping, grassDensity, flowerDensity, mushroomDensity,
                    cactusDensity, sugarCaneDensity, kelpDensity, netherFungusDensity,
                    netherVegetationDensity, vineDensity, chorusPlantDensity,
                    treesEnabled, vegetationEnabled);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Vegetation v)) return false;
            return Double.compare(treeDensity, v.treeDensity) == 0
                    && Double.compare(treeClumping, v.treeClumping) == 0
                    && Double.compare(grassDensity, v.grassDensity) == 0
                    && Double.compare(flowerDensity, v.flowerDensity) == 0
                    && Double.compare(mushroomDensity, v.mushroomDensity) == 0
                    && Double.compare(cactusDensity, v.cactusDensity) == 0
                    && Double.compare(sugarCaneDensity, v.sugarCaneDensity) == 0
                    && Double.compare(kelpDensity, v.kelpDensity) == 0
                    && Double.compare(netherFungusDensity, v.netherFungusDensity) == 0
                    && Double.compare(netherVegetationDensity, v.netherVegetationDensity) == 0
                    && Double.compare(vineDensity, v.vineDensity) == 0
                    && Double.compare(chorusPlantDensity, v.chorusPlantDensity) == 0
                    && treesEnabled == v.treesEnabled && vegetationEnabled == v.vegetationEnabled;
        }

        @Override
        public int hashCode() {
            return Objects.hash(treeDensity, treeClumping, grassDensity, flowerDensity, mushroomDensity,
                    cactusDensity, sugarCaneDensity, kelpDensity, netherFungusDensity,
                    netherVegetationDensity, vineDensity, chorusPlantDensity,
                    treesEnabled, vegetationEnabled);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Ores
    // ------------------------------------------------------------------------------------------

    public static class Ores {
        public static final Codec<Ores> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("global_density", 1.0).forGetter(o -> o.globalDensity),
                Codec.DOUBLE.optionalFieldOf("vein_size", 1.0).forGetter(o -> o.veinSize),
                Codec.DOUBLE.optionalFieldOf("coal", 1.0).forGetter(o -> o.coal),
                Codec.DOUBLE.optionalFieldOf("iron", 1.0).forGetter(o -> o.iron),
                Codec.DOUBLE.optionalFieldOf("copper", 1.0).forGetter(o -> o.copper),
                Codec.DOUBLE.optionalFieldOf("gold", 1.0).forGetter(o -> o.gold),
                Codec.DOUBLE.optionalFieldOf("redstone", 1.0).forGetter(o -> o.redstone),
                Codec.DOUBLE.optionalFieldOf("lapis", 1.0).forGetter(o -> o.lapis),
                Codec.DOUBLE.optionalFieldOf("diamond", 1.0).forGetter(o -> o.diamond),
                Codec.DOUBLE.optionalFieldOf("emerald", 1.0).forGetter(o -> o.emerald),
                Codec.DOUBLE.optionalFieldOf("quartz", 1.0).forGetter(o -> o.quartz),
                Codec.DOUBLE.optionalFieldOf("ancient_debris", 1.0).forGetter(o -> o.ancientDebris),
                Codec.DOUBLE.optionalFieldOf("nether_gold", 1.0).forGetter(o -> o.netherGold),
                Codec.BOOL.optionalFieldOf("large_ore_veins", true).forGetter(o -> o.largeOreVeins)
        ).apply(i, Ores::new));

        public double globalDensity, veinSize, coal, iron, copper, gold, redstone, lapis, diamond, emerald,
                quartz, ancientDebris, netherGold;
        public boolean largeOreVeins;

        public Ores(double globalDensity, double veinSize, double coal, double iron, double copper,
                    double gold, double redstone, double lapis, double diamond, double emerald,
                    double quartz, double ancientDebris, double netherGold,
                    boolean largeOreVeins) {
            this.globalDensity = globalDensity;
            this.veinSize = veinSize;
            this.coal = coal;
            this.iron = iron;
            this.copper = copper;
            this.gold = gold;
            this.redstone = redstone;
            this.lapis = lapis;
            this.diamond = diamond;
            this.emerald = emerald;
            this.quartz = quartz;
            this.ancientDebris = ancientDebris;
            this.netherGold = netherGold;
            this.largeOreVeins = largeOreVeins;
        }

        public Ores() {
            this(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, true);
        }

        public Ores copy() {
            return new Ores(globalDensity, veinSize, coal, iron, copper, gold, redstone, lapis,
                    diamond, emerald, quartz, ancientDebris, netherGold, largeOreVeins);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Ores x)) return false;
            return Double.compare(globalDensity, x.globalDensity) == 0
                    && Double.compare(veinSize, x.veinSize) == 0
                    && Double.compare(coal, x.coal) == 0
                    && Double.compare(iron, x.iron) == 0
                    && Double.compare(copper, x.copper) == 0
                    && Double.compare(gold, x.gold) == 0
                    && Double.compare(redstone, x.redstone) == 0
                    && Double.compare(lapis, x.lapis) == 0
                    && Double.compare(diamond, x.diamond) == 0
                    && Double.compare(emerald, x.emerald) == 0
                    && Double.compare(quartz, x.quartz) == 0
                    && Double.compare(ancientDebris, x.ancientDebris) == 0
                    && Double.compare(netherGold, x.netherGold) == 0
                    && largeOreVeins == x.largeOreVeins;
        }

        @Override
        public int hashCode() {
            return Objects.hash(globalDensity, veinSize, coal, iron, copper, gold, redstone,
                    lapis, diamond, emerald, quartz, ancientDebris, netherGold, largeOreVeins);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Structures
    // ------------------------------------------------------------------------------------------

    public static class Structures {
        public static final Codec<Structures> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(s -> s.enabled),
                Codec.DOUBLE.optionalFieldOf("frequency", 1.0).forGetter(s -> s.frequency),
                Codec.DOUBLE.optionalFieldOf("separation", 1.0).forGetter(s -> s.separation),
                stringSet().optionalFieldOf("disabled_sets", Set.of()).forGetter(s -> s.disabledSets),
                Codec.BOOL.optionalFieldOf("strongholds", true).forGetter(s -> s.strongholds)
        ).apply(i, Structures::new));

        public boolean enabled;
        /** Scales how densely structure sets attempt placement. */
        public double frequency;
        /** Scales the minimum chunk gap between structures of the same set. */
        public double separation;
        /** Structure set ids the user switched off; read live from the registry so mods are covered. */
        public Set<String> disabledSets;
        public boolean strongholds;

        public Structures(boolean enabled, double frequency, double separation,
                          Set<String> disabledSets, boolean strongholds) {
            this.enabled = enabled;
            this.frequency = frequency;
            this.separation = separation;
            this.disabledSets = new LinkedHashSet<>(disabledSets);
            this.strongholds = strongholds;
        }

        public Structures() {
            this(true, 1.0, 1.0, Set.of(), true);
        }

        public Structures copy() {
            return new Structures(enabled, frequency, separation, disabledSets, strongholds);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Structures s)) return false;
            return enabled == s.enabled
                    && Double.compare(frequency, s.frequency) == 0
                    && Double.compare(separation, s.separation) == 0
                    && disabledSets.equals(s.disabledSets)
                    && strongholds == s.strongholds;
        }

        @Override
        public int hashCode() {
            return Objects.hash(enabled, frequency, separation, disabledSets, strongholds);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Other features
    // ------------------------------------------------------------------------------------------

    public static class Features {
        public static final Codec<Features> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("lake_frequency", 1.0).forGetter(f -> f.lakeFrequency),
                Codec.DOUBLE.optionalFieldOf("lava_lake_frequency", 1.0).forGetter(f -> f.lavaLakeFrequency),
                Codec.DOUBLE.optionalFieldOf("spring_frequency", 1.0).forGetter(f -> f.springFrequency),
                Codec.DOUBLE.optionalFieldOf("geode_frequency", 1.0).forGetter(f -> f.geodeFrequency),
                Codec.DOUBLE.optionalFieldOf("dungeon_frequency", 1.0).forGetter(f -> f.dungeonFrequency),
                Codec.DOUBLE.optionalFieldOf("fossil_frequency", 1.0).forGetter(f -> f.fossilFrequency),
                Codec.DOUBLE.optionalFieldOf("boulder_frequency", 1.0).forGetter(f -> f.boulderFrequency),
                Codec.DOUBLE.optionalFieldOf("glowstone_frequency", 1.0).forGetter(f -> f.glowstoneFrequency),
                Codec.DOUBLE.optionalFieldOf("fire_frequency", 1.0).forGetter(f -> f.fireFrequency),
                Codec.DOUBLE.optionalFieldOf("basalt_frequency", 1.0).forGetter(f -> f.basaltFrequency),
                Codec.DOUBLE.optionalFieldOf("end_island_frequency", 1.0).forGetter(f -> f.endIslandFrequency),
                Codec.DOUBLE.optionalFieldOf("end_gateway_frequency", 1.0).forGetter(f -> f.endGatewayFrequency),
                Codec.BOOL.optionalFieldOf("icebergs", true).forGetter(f -> f.icebergs),
                Codec.BOOL.optionalFieldOf("surface_decoration", true).forGetter(f -> f.surfaceDecoration)
        ).apply(i, Features::new));

        public double lakeFrequency, lavaLakeFrequency, springFrequency, geodeFrequency,
                dungeonFrequency, fossilFrequency, boulderFrequency,
                glowstoneFrequency, fireFrequency, basaltFrequency,
                endIslandFrequency, endGatewayFrequency;
        public boolean icebergs, surfaceDecoration;

        public Features(double lakeFrequency, double lavaLakeFrequency, double springFrequency,
                        double geodeFrequency, double dungeonFrequency, double fossilFrequency,
                        double boulderFrequency, double glowstoneFrequency, double fireFrequency,
                        double basaltFrequency, double endIslandFrequency, double endGatewayFrequency,
                        boolean icebergs, boolean surfaceDecoration) {
            this.lakeFrequency = lakeFrequency;
            this.lavaLakeFrequency = lavaLakeFrequency;
            this.springFrequency = springFrequency;
            this.geodeFrequency = geodeFrequency;
            this.dungeonFrequency = dungeonFrequency;
            this.fossilFrequency = fossilFrequency;
            this.boulderFrequency = boulderFrequency;
            this.glowstoneFrequency = glowstoneFrequency;
            this.fireFrequency = fireFrequency;
            this.basaltFrequency = basaltFrequency;
            this.endIslandFrequency = endIslandFrequency;
            this.endGatewayFrequency = endGatewayFrequency;
            this.icebergs = icebergs;
            this.surfaceDecoration = surfaceDecoration;
        }

        public Features() {
            this(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, true, true);
        }

        public Features copy() {
            return new Features(lakeFrequency, lavaLakeFrequency, springFrequency, geodeFrequency,
                    dungeonFrequency, fossilFrequency, boulderFrequency, glowstoneFrequency,
                    fireFrequency, basaltFrequency, endIslandFrequency, endGatewayFrequency,
                    icebergs, surfaceDecoration);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Features f)) return false;
            return Double.compare(lakeFrequency, f.lakeFrequency) == 0
                    && Double.compare(lavaLakeFrequency, f.lavaLakeFrequency) == 0
                    && Double.compare(springFrequency, f.springFrequency) == 0
                    && Double.compare(geodeFrequency, f.geodeFrequency) == 0
                    && Double.compare(dungeonFrequency, f.dungeonFrequency) == 0
                    && Double.compare(fossilFrequency, f.fossilFrequency) == 0
                    && Double.compare(boulderFrequency, f.boulderFrequency) == 0
                    && Double.compare(glowstoneFrequency, f.glowstoneFrequency) == 0
                    && Double.compare(fireFrequency, f.fireFrequency) == 0
                    && Double.compare(basaltFrequency, f.basaltFrequency) == 0
                    && Double.compare(endIslandFrequency, f.endIslandFrequency) == 0
                    && Double.compare(endGatewayFrequency, f.endGatewayFrequency) == 0
                    && icebergs == f.icebergs && surfaceDecoration == f.surfaceDecoration;
        }

        @Override
        public int hashCode() {
            return Objects.hash(lakeFrequency, lavaLakeFrequency, springFrequency, geodeFrequency,
                    dungeonFrequency, fossilFrequency, boulderFrequency, glowstoneFrequency,
                    fireFrequency, basaltFrequency, endIslandFrequency, endGatewayFrequency,
                    icebergs, surfaceDecoration);
        }
    }


    // ------------------------------------------------------------------------------------------
    // Flora — ground detail introduced from 1.21.4 onward
    // ------------------------------------------------------------------------------------------

    public static class Flora {
        public static final Codec<Flora> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("leaf_litter", 1.0).forGetter(f -> f.leafLitter),
                Codec.DOUBLE.optionalFieldOf("wildflowers", 1.0).forGetter(f -> f.wildflowers),
                Codec.DOUBLE.optionalFieldOf("firefly_bush", 1.0).forGetter(f -> f.fireflyBush),
                Codec.DOUBLE.optionalFieldOf("bush", 1.0).forGetter(f -> f.bush),
                Codec.DOUBLE.optionalFieldOf("dry_grass", 1.0).forGetter(f -> f.dryGrass),
                Codec.DOUBLE.optionalFieldOf("cactus_flower", 1.0).forGetter(f -> f.cactusFlower),
                Codec.DOUBLE.optionalFieldOf("fallen_trees", 1.0).forGetter(f -> f.fallenTrees),
                Codec.DOUBLE.optionalFieldOf("pale_moss", 1.0).forGetter(f -> f.paleMoss),
                Codec.DOUBLE.optionalFieldOf("eyeblossom", 1.0).forGetter(f -> f.eyeblossom)
        ).apply(i, Flora::new));

        public double leafLitter, wildflowers, fireflyBush, bush, dryGrass, cactusFlower,
                fallenTrees, paleMoss, eyeblossom;

        public Flora(double leafLitter, double wildflowers, double fireflyBush, double bush,
                     double dryGrass, double cactusFlower, double fallenTrees, double paleMoss,
                     double eyeblossom) {
            this.leafLitter = leafLitter;
            this.wildflowers = wildflowers;
            this.fireflyBush = fireflyBush;
            this.bush = bush;
            this.dryGrass = dryGrass;
            this.cactusFlower = cactusFlower;
            this.fallenTrees = fallenTrees;
            this.paleMoss = paleMoss;
            this.eyeblossom = eyeblossom;
        }

        public Flora() {
            this(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0);
        }

        public Flora copy() {
            return new Flora(leafLitter, wildflowers, fireflyBush, bush, dryGrass, cactusFlower,
                    fallenTrees, paleMoss, eyeblossom);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Flora f)) return false;
            return Double.compare(leafLitter, f.leafLitter) == 0
                    && Double.compare(wildflowers, f.wildflowers) == 0
                    && Double.compare(fireflyBush, f.fireflyBush) == 0
                    && Double.compare(bush, f.bush) == 0
                    && Double.compare(dryGrass, f.dryGrass) == 0
                    && Double.compare(cactusFlower, f.cactusFlower) == 0
                    && Double.compare(fallenTrees, f.fallenTrees) == 0
                    && Double.compare(paleMoss, f.paleMoss) == 0
                    && Double.compare(eyeblossom, f.eyeblossom) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(leafLitter, wildflowers, fireflyBush, bush, dryGrass, cactusFlower,
                    fallenTrees, paleMoss, eyeblossom);
        }
    }


    // ------------------------------------------------------------------------------------------
    // Blocks
    // ------------------------------------------------------------------------------------------

    /**
     * Blanket rules over the blocks generation is allowed to place.
     *
     * <p>Named BlockRules rather than Blocks so it cannot be confused with Minecraft's own Blocks
     * class in the code that applies it.
     */
    public static class BlockRules {
        public static final Codec<BlockRules> CODEC = RecordCodecBuilder.create(i -> i.group(
                stringSet().optionalFieldOf("disabled", Set.of()).forGetter(b -> b.disabled),
                Codec.unboundedMap(Codec.STRING, Codec.STRING)
                        .optionalFieldOf("replacements", Map.of()).forGetter(b -> b.replacements),
                Codec.BOOL.optionalFieldOf("force_place", false).forGetter(b -> b.forcePlace)
        ).apply(i, BlockRules::new));

        /** Block ids that must never be placed; anything matching becomes air. */
        public Set<String> disabled;
        /** Block ids to substitute, keyed by the block being replaced. */
        public Map<String, String> replacements;
        /**
         * Place features even where the ground no longer supports them.
         *
         * <p>Substituting the surface away silently removes everything that grows on it: a tree is
         * only placed if a sapling could survive at that spot, so replacing grass takes the forests
         * with it. This ignores that check while decorating, so the tree is built regardless.
         */
        public boolean forcePlace;

        public BlockRules(Set<String> disabled, Map<String, String> replacements, boolean forcePlace) {
            this.disabled = new LinkedHashSet<>(disabled);
            this.replacements = new LinkedHashMap<>(replacements);
            this.forcePlace = forcePlace;
        }

        public BlockRules() {
            this(Set.of(), Map.of(), false);
        }

        public BlockRules copy() {
            return new BlockRules(disabled, replacements, forcePlace);
        }

        /** True when generation can skip the rewrite entirely, which is the overwhelmingly common case. */
        public boolean isEmpty() {
            return disabled.isEmpty() && replacements.isEmpty();
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof BlockRules b)) return false;
            return disabled.equals(b.disabled) && replacements.equals(b.replacements)
                    && forcePlace == b.forcePlace;
        }

        @Override
        public int hashCode() {
            return Objects.hash(disabled, replacements, forcePlace);
        }
    }

    /** Ordered so exported files stay stable and diffable rather than reshuffling on every save. */
    private static Codec<Set<String>> stringSet() {
        return Codec.STRING.listOf().xmap(
                list -> new LinkedHashSet<>(list),
                set -> {
                    List<String> out = new ArrayList<>(set);
                    out.sort(String::compareTo);
                    return out;
                });
    }
}

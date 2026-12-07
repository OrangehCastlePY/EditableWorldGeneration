package com.customworldgen.client.preview;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.rules.DimensionSlot;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.FluidState;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generates a small patch of world using the real chunk generator, off the render thread.
 *
 * <p>Terrain, water level and biome placement come from the actual generator, so what the preview
 * shows is what the world will do. Vegetation is the one approximation: placing real trees requires
 * a live {@code WorldGenLevel} that does not exist during world creation, so trees are scattered
 * from each biome's tag-derived woodiness scaled by the vegetation rules. They track the sliders
 * faithfully but are not block-exact.
 */
public final class PreviewGenerator {

    /** Samples per side of the preview grid. */
    public static final int SIZE = 32;

    /**
     * Blocks between samples.
     *
     * <p>Sampling every block covered only a 32x32 patch — two chunks square — which is far too
     * little world to judge a rule set by, and reads as though the preview is zoomed enormously far
     * in. Striding covers {@value #SIZE}x{@value #STEP} = 128 blocks a side instead, four times the
     * reach in each direction, for exactly the same number of columns and so the same cost. Each
     * cell in the model is one sample, standing for a {@value #STEP}x{@value #STEP} block area.
     */
    public static final int STEP = 4;

    /** Blocks covered per side. */
    public static final int WORLD_SPAN = SIZE * STEP;

    private PreviewGenerator() {
    }

    public static PreviewData generate(RegistryAccess registries,
                                       ChunkGenerator generator,
                                       CustomRules rules,
                                       DimensionSlot dimension,
                                       long seed,
                                       Holder<NoiseGeneratorSettings> settingsHolder,
                                       ProgressSink progress) {
        NoiseGeneratorSettings settings = settingsHolder.value();
        NoiseSettings noise = settings.noiseSettings();
        RandomState randomState = RandomState.create(
                registries.lookupOrThrow(Registries.NOISE), seed, settings);
        // 26.3 answers biome queries through a resolver rather than one call at a time; building it
        // once here also saves rebuilding the climate sampler for every sampled column.
        BiomeResolver biomeResolver = generator.getBiomeSource().createUncachedResolver(randomState);
        LevelHeightAccessor heightAccessor = LevelHeightAccessor.create(noise.minY(), noise.height());

        int seaLevel = settings.seaLevel();
        // The End's fluid is air: it has no sea at all, so nothing below "sea level" is submerged.
        // Without this the End renders as a flooded overworld.
        boolean hasFluidSea = !settings.defaultFluid().isAir();
        // The End's interesting terrain — the outer islands and their chorus plants — is a thousand
        // blocks out; sampling the origin would only ever show the central island.
        long originSeed = seed * 0x9E3779B97F4A7C15L;
        int originX = sampleOriginX(dimension, originSeed);
        int originZ = sampleOriginZ(dimension, originSeed);
        int[] surfaceY = new int[SIZE * SIZE];
        int[] surfaceColor = new int[SIZE * SIZE];
        int[] waterColor = new int[SIZE * SIZE];
        boolean[] submerged = new boolean[SIZE * SIZE];
        boolean[] hasSurface = new boolean[SIZE * SIZE];
        List<PreviewData.Tree> trees = new ArrayList<>();

        int bottom = noise.minY();
        int top = bottom + noise.height();
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        Random treeRandom = new Random(seed ^ 0x5DEECE66DL);

        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int i = z * SIZE + x;

                int worldX = originX + x * STEP;
                int worldZ = originZ + z * STEP;

                NoiseColumn column = generator.getBaseColumn(worldX, worldZ, heightAccessor, randomState);
                int surface = surfaceY(column, bottom, top);
                hasSurface[i] = surface >= bottom;
                surfaceY[i] = hasSurface[i] ? surface : bottom;

                if (hasSurface[i]) {
                    minY = Math.min(minY, surface);
                    maxY = Math.max(maxY, surface);
                }

                Holder<Biome> biome = biomeResolver.getNoiseBiome(
                        worldX >> 2, surfaceY[i] >> 2, worldZ >> 2);

                BlockState surfaceBlock = hasSurface[i]
                        ? column.getBlock(surfaceY[i])
                        : Blocks.AIR.defaultBlockState();
                surfaceColor[i] = surfaceColour(dimension, biome, surfaceBlock, worldX, worldZ);
                waterColor[i] = fluidColour(dimension, biome);
                submerged[i] = hasFluidSea && hasSurface[i] && surfaceY[i] < seaLevel;

                if (hasSurface[i] && !submerged[i]) {
                    maybePlantTree(trees, biome, rules, dimension, x, z, surfaceY[i], treeRandom);
                }
            }
            progress.accept((z + 1) / (float) SIZE);
        }

        if (minY == Integer.MAX_VALUE) {
            // Entirely void — nothing generated in this patch at all.
            minY = maxY = seaLevel;
        }
        if (hasFluidSea) {
            // Sea level bounds the visible range too, or an all-ocean patch renders as a flat plate.
            minY = Math.min(minY, seaLevel);
            maxY = Math.max(maxY, seaLevel);
        }

        return new PreviewData(SIZE, seed, seaLevel, surfaceY, surfaceColor, submerged,
                waterColor, hasSurface, List.copyOf(trees), minY, maxY, originX, originZ);
    }

    /**
     * Where in the world to sample.
     *
     * <p>Only the End moves off the origin. Its central island is a lone disc surrounded by void,
     * and everything the End rules govern — outer islands, chorus plants, gateways — lives in the
     * outer ring past roughly a thousand blocks, so a preview taken at spawn would show none of it.
     * A random angle and distance within that ring gives a representative patch each time.
     */
    private static int sampleOriginX(DimensionSlot dimension, long seed) {
        if (dimension != DimensionSlot.END) {
            return 0;
        }
        return (int) Math.round(Math.cos(angle(seed)) * radius(seed));
    }

    private static int sampleOriginZ(DimensionSlot dimension, long seed) {
        if (dimension != DimensionSlot.END) {
            return 0;
        }
        return (int) Math.round(Math.sin(angle(seed)) * radius(seed));
    }

    private static double angle(long seed) {
        return (Math.floorMod(seed, 3600) / 3600.0) * Math.PI * 2.0;
    }

    /** Comfortably outside the central island, inside the densely populated part of the ring. */
    private static double radius(long seed) {
        return 1500.0 + Math.floorMod(seed >> 16, 3500);
    }

    /**
     * Finds the ground the player would stand on, or a value below {@code minY} when the column is
     * empty all the way down.
     *
     * <p>Scanning from the top is not enough on its own: the Nether has a bedrock ceiling, so a
     * naive top-down search reports the roof as the surface and the preview renders as a flat slab.
     * Descending past any ceiling first, then through the open space below it, lands on the actual
     * floor — and costs nothing in the Overworld or the End, where the top of the column is air.
     */
    private static int surfaceY(NoiseColumn column, int minY, int maxY) {
        int y = maxY - 1;
        while (y >= minY && isSolid(column, y)) {
            y--;
        }
        while (y >= minY && !isSolid(column, y)) {
            y--;
        }
        return y;
    }

    private static boolean isSolid(NoiseColumn column, int y) {
        BlockState state = column.getBlock(y);
        FluidState fluid = state.getFluidState();
        return !state.isAir() && fluid.isEmpty();
    }

    /**
     * Colours the surface in whatever way is actually meaningful for the dimension.
     *
     * <p>The overworld's base column is stone — the grass and dirt come later, from surface rules
     * the preview never runs — so it is coloured by the biome's grass tint, which already separates
     * lush from arid. In the Nether and the End the base column <em>is</em> the real surface
     * (netherrack, basalt, end stone), so the block's own map colour is both accurate and free.
     * Using the grass tint there would paint the whole Nether a meaningless green.
     */
    private static int surfaceColour(DimensionSlot dimension, Holder<Biome> biome,
                                     BlockState surface, int x, int z) {
        if (dimension != DimensionSlot.OVERWORLD) {
            return surface.getBlock().defaultMapColor().col;
        }
        if (biome.value().getBaseTemperature() < 0.15F) {
            return 0xEEF3F8;
        }
        return biome.value().getGrassColor(x, z);
    }

    /** The Nether's "sea" is lava, so tinting it with the biome's water colour would read wrong. */
    private static int fluidColour(DimensionSlot dimension, Holder<Biome> biome) {
        return dimension == DimensionSlot.NETHER ? 0xD45A12 : biome.value().getWaterColor();
    }

    /**
     * Scatters the dimension's equivalent of a tree: huge fungi in the Nether, chorus plants in the
     * End. Each follows its own density rule, so the markers respond to the slider the user is
     * actually looking at on that tab.
     */
    private static void maybePlantTree(List<PreviewData.Tree> trees, Holder<Biome> biome,
                                       CustomRules rules, DimensionSlot dimension,
                                       int x, int z, int y, Random random) {
        if (!rules.vegetation.treesEnabled) {
            return;
        }

        double chance;
        int colour;
        PreviewData.Shape shape;
        switch (dimension) {
            case NETHER -> {
                // Only the forest biomes grow fungi; wastes and basalt deltas are bare.
                chance = isNetherForest(biome) ? 0.09 * rules.vegetation.netherFungusDensity : 0.0;
                colour = biome.value().getFoliageColor();
                shape = PreviewData.Shape.TREE;
            }
            case END -> {
                chance = 0.02 * rules.vegetation.chorusPlantDensity;
                colour = 0xA96BC9;
                // Chorus plants are tall thin stems, not trees with a canopy.
                shape = PreviewData.Shape.STALK;
            }
            default -> {
                chance = woodiness(biome) * rules.vegetation.treeDensity;
                colour = biome.value().getFoliageColor();
                shape = PreviewData.Shape.TREE;
            }
        }

        if (chance <= 0 || random.nextDouble() >= chance) {
            return;
        }
        int height = 3 + random.nextInt(3);
        trees.add(new PreviewData.Tree(x, z, y, height, colour, shape));
    }

    private static boolean isNetherForest(Holder<Biome> biome) {
        String id = biome.unwrapKey().map(key -> key.identifier().getPath()).orElse("");
        return id.equals("crimson_forest") || id.equals("warped_forest");
    }

    /**
     * Baseline tree coverage per column, read from biome tags so modded biomes that declare the
     * usual tags are covered without a hardcoded biome list.
     */
    private static double woodiness(Holder<Biome> biome) {
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)) {
            return 0.0;
        }
        if (biome.is(BiomeTags.IS_JUNGLE)) {
            return 0.10;
        }
        if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_FOREST)) {
            return 0.08;
        }
        if (biome.is(BiomeTags.IS_BADLANDS)) {
            return 0.002;
        }
        if (biome.is(BiomeTags.IS_SAVANNA)) {
            return 0.008;
        }
        if (biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL)) {
            return 0.02;
        }
        // Plains, swamps and anything untagged: sparse scatter.
        return 0.012;
    }

    /** Reports 0..1 completion so the editor can show a progress bar instead of freezing. */
    @FunctionalInterface
    public interface ProgressSink {
        void accept(float fraction);
    }
}

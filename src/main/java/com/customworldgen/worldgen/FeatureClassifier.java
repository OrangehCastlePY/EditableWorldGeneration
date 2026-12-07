package com.customworldgen.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.AbstractHugeMushroomFeature;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.feature.BlockBlobFeature;
import net.minecraft.world.level.levelgen.feature.BlockColumnFeature;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.ChorusPlantFeature;
import net.minecraft.world.level.levelgen.feature.DeltaFeature;
import net.minecraft.world.level.levelgen.feature.EndGatewayFeature;
import net.minecraft.world.level.levelgen.feature.EndIslandFeature;
import net.minecraft.world.level.levelgen.feature.FallenTreeFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FossilFeature;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import net.minecraft.world.level.levelgen.feature.HugeFungusFeature;
import net.minecraft.world.level.levelgen.feature.IcebergFeature;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.world.level.levelgen.feature.MonsterRoomFeature;
import net.minecraft.world.level.levelgen.feature.RandomNeighborSpreadFeature;
import net.minecraft.world.level.levelgen.feature.ReplaceBlobsFeature;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import net.minecraft.world.level.levelgen.feature.SingleBlockPillarFeature;
import net.minecraft.world.level.levelgen.feature.SpringFeature;
import net.minecraft.world.level.levelgen.feature.SteppedColumnClusterFeature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.material.Fluids;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Works out what a placed feature actually is by inspecting its configuration.
 *
 * <p>Classifying by feature type and by the blocks a feature places — rather than by matching
 * registry names — means modded content is categorised on the same terms as vanilla: a mod's oak
 * variant is a tree because it is a tree feature, and its ore is copper because it places copper.
 *
 * <p>Results are cached per feature instance; the inspection walks nested selector features and is
 * far too expensive to repeat for every placement attempt.
 */
public final class FeatureClassifier {

    private static final Map<PlacedFeature, FeatureCategory> CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** Guards against a malformed datapack building a cycle of nested selector features. */
    private static final int MAX_DEPTH = 6;

    private static final RandomSource PROBE_RANDOM = RandomSource.create(0L);

    private FeatureClassifier() {
    }

    public static FeatureCategory classify(PlacedFeature placed) {
        return CACHE.computeIfAbsent(placed, key -> inspect(key.feature().value(), 0));
    }

    /**
     * 26.3 removed the configuration objects: a feature is now a record carrying its own settings, so
     * what used to be a look at the config is a look at the feature itself.
     *
     * <p>Selector features are followed through {@code getSubFeatures}, which every composite type
     * implements, rather than through a branch per configuration class as before.
     */
    private static FeatureCategory inspect(Feature feature, int depth) {
        if (depth > MAX_DEPTH) {
            return FeatureCategory.OTHER;
        }

        if (feature instanceof AbstractOreFeature ore) {
            return classifyOre(ore);
        }
        if (feature instanceof TreeFeature) {
            return FeatureCategory.TREE;
        }
        if (feature instanceof LakeFeature lake) {
            return isLava(lake) ? FeatureCategory.LAVA_LAKE : FeatureCategory.LAKE;
        }
        if (feature instanceof SpringFeature) {
            return FeatureCategory.SPRING;
        }
        if (feature instanceof GeodeFeature) {
            return FeatureCategory.GEODE;
        }
        if (feature instanceof MonsterRoomFeature) {
            return FeatureCategory.DUNGEON;
        }
        if (feature instanceof FossilFeature) {
            return FeatureCategory.FOSSIL;
        }
        if (feature instanceof BlockBlobFeature) {
            return FeatureCategory.BOULDER;
        }
        if (feature instanceof IcebergFeature) {
            return FeatureCategory.ICEBERG;
        }
        if (feature instanceof AbstractHugeMushroomFeature) {
            return FeatureCategory.MUSHROOM;
        }

        // --- Nether ---------------------------------------------------------------------------
        if (feature instanceof HugeFungusFeature) {
            return FeatureCategory.NETHER_FUNGUS;
        }
        if (feature instanceof DeltaFeature) {
            return FeatureCategory.BASALT;
        }

        // --- End ------------------------------------------------------------------------------
        if (feature instanceof FallenTreeFeature) {
            return FeatureCategory.FALLEN_TREE;
        }
        if (feature instanceof ChorusPlantFeature) {
            return FeatureCategory.CHORUS_PLANT;
        }
        if (feature instanceof EndIslandFeature) {
            return FeatureCategory.END_ISLAND;
        }
        if (feature instanceof EndGatewayFeature) {
            return FeatureCategory.END_GATEWAY;
        }

        // Several kinds that used to have a feature of their own — kelp, vines, basalt columns,
        // nether roots — are now generic block placers, so they are told apart by what they place.
        if (feature instanceof SimpleBlockFeature simple) {
            return classifyBlock(probe(simple.toPlace()));
        }
        if (feature instanceof SingleBlockPillarFeature pillar) {
            return classifyBlock(probe(pillar.block()));
        }
        if (feature instanceof RandomNeighborSpreadFeature spread) {
            return classifyBlock(probe(spread.block()));
        }
        if (feature instanceof SteppedColumnClusterFeature stepped) {
            return classifyBlock(probe(stepped.block()));
        }
        if (feature instanceof ReplaceBlobsFeature blobs) {
            return classifyBlock(blobs.replaceState());
        }
        if (feature instanceof BlockColumnFeature column && !column.layers().isEmpty()) {
            return classifyBlock(probe(column.layers().get(0).state()));
        }

        // Selector and sequence features wrap the thing that actually generates; follow the first
        // branch, which is representative because vanilla only groups features of the same kind.
        return feature.getSubFeatures()
                .findFirst()
                .map(sub -> inspect(sub.value(), depth + 1))
                .orElse(FeatureCategory.OTHER);
    }


    /**
     * Asks a state provider what it would place, outside of worldgen.
     *
     * <p>The provider now wants a level, which does not exist while classifying. Simple and weighted
     * providers ignore it; anything that does not is reported as unrecognised rather than risking a
     * failure part-way through chunk generation.
     */
    @Nullable
    private static BlockState probe(Holder<BlockStateProvider> provider) {
        try {
            return provider.value().getState(null, PROBE_RANDOM, BlockPos.ZERO);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static FeatureCategory classifyBlock(@Nullable BlockState state) {
        if (state == null) {
            return FeatureCategory.OTHER;
        }
        Block block = state.getBlock();
        if (block == Blocks.SHORT_GRASS || block == Blocks.TALL_GRASS || block == Blocks.FERN
                || block == Blocks.LARGE_FERN) {
            return FeatureCategory.GRASS;
        }
        if (block == Blocks.CACTUS || block == Blocks.DEAD_BUSH) {
            return FeatureCategory.CACTUS;
        }
        if (block == Blocks.SUGAR_CANE) {
            return FeatureCategory.SUGAR_CANE;
        }
        if (block == Blocks.BROWN_MUSHROOM || block == Blocks.RED_MUSHROOM) {
            return FeatureCategory.MUSHROOM;
        }
        if (block == Blocks.KELP || block == Blocks.SEAGRASS || block == Blocks.TALL_SEAGRASS) {
            return FeatureCategory.KELP;
        }
        if (block == Blocks.FIRE || block == Blocks.SOUL_FIRE) {
            return FeatureCategory.FIRE;
        }
        if (block == Blocks.NETHER_SPROUTS || block == Blocks.CRIMSON_ROOTS
                || block == Blocks.WARPED_ROOTS) {
            return FeatureCategory.NETHER_VEGETATION;
        }
        if (block == Blocks.VINE || block == Blocks.WEEPING_VINES || block == Blocks.TWISTING_VINES) {
            return FeatureCategory.VINES;
        }
        if (block == Blocks.GLOWSTONE) {
            return FeatureCategory.GLOWSTONE;
        }
        if (block == Blocks.BASALT || block == Blocks.SMOOTH_BASALT) {
            return FeatureCategory.BASALT;
        }
        if (block == Blocks.CHORUS_FLOWER || block == Blocks.CHORUS_PLANT) {
            return FeatureCategory.CHORUS_PLANT;
        }
        if (block == Blocks.LEAF_LITTER) {
            return FeatureCategory.LEAF_LITTER;
        }
        if (block == Blocks.WILDFLOWERS) {
            return FeatureCategory.WILDFLOWER;
        }
        if (block == Blocks.FIREFLY_BUSH) {
            return FeatureCategory.FIREFLY_BUSH;
        }
        if (block == Blocks.BUSH) {
            return FeatureCategory.BUSH;
        }
        if (block == Blocks.SHORT_DRY_GRASS || block == Blocks.TALL_DRY_GRASS) {
            return FeatureCategory.DRY_GRASS;
        }
        if (block == Blocks.CACTUS_FLOWER) {
            return FeatureCategory.CACTUS_FLOWER;
        }
        if (block == Blocks.OPEN_EYEBLOSSOM || block == Blocks.CLOSED_EYEBLOSSOM) {
            return FeatureCategory.EYEBLOSSOM;
        }
        if (block == Blocks.PALE_MOSS_CARPET || block == Blocks.PALE_HANGING_MOSS
                || block == Blocks.RESIN_CLUMP) {
            return FeatureCategory.PALE_MOSS;
        }
        // Flowers are a large, open-ended set including modded ones, so match on the block type
        // rather than enumerating every species.
        if (state.is(net.minecraft.tags.BlockTags.FLOWERS)
                || state.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)) {
            return FeatureCategory.FLOWER;
        }
        return FeatureCategory.OTHER;
    }

    private static FeatureCategory classifyOre(AbstractOreFeature ore) {
        for (BlockReplacement target : ore.targetStates()) {
            FeatureCategory category = oreCategory(target.state().getBlock());
            if (category != FeatureCategory.ORE_OTHER) {
                return category;
            }
        }
        return FeatureCategory.ORE_OTHER;
    }

    private static FeatureCategory oreCategory(Block block) {
        if (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE) {
            return FeatureCategory.ORE_COAL;
        }
        if (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE) {
            return FeatureCategory.ORE_IRON;
        }
        if (block == Blocks.COPPER_ORE || block == Blocks.DEEPSLATE_COPPER_ORE) {
            return FeatureCategory.ORE_COPPER;
        }
        if (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE
                || block == Blocks.NETHER_GOLD_ORE) {
            return FeatureCategory.ORE_GOLD;
        }
        if (block == Blocks.REDSTONE_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE) {
            return FeatureCategory.ORE_REDSTONE;
        }
        if (block == Blocks.LAPIS_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE) {
            return FeatureCategory.ORE_LAPIS;
        }
        if (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE) {
            return FeatureCategory.ORE_DIAMOND;
        }
        if (block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE) {
            return FeatureCategory.ORE_EMERALD;
        }
        if (block == Blocks.NETHER_QUARTZ_ORE) {
            return FeatureCategory.ORE_QUARTZ;
        }
        if (block == Blocks.ANCIENT_DEBRIS) {
            return FeatureCategory.ORE_ANCIENT_DEBRIS;
        }
        if (block == Blocks.NETHER_GOLD_ORE) {
            return FeatureCategory.ORE_NETHER_GOLD;
        }
        return FeatureCategory.ORE_OTHER;
    }

    private static boolean isLava(LakeFeature lake) {
        BlockState fluid = probe(lake.fluid());
        return fluid != null && fluid.getFluidState().getType() == Fluids.LAVA;
    }
}

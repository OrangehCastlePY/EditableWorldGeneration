package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * The chunk generator behind the "Custom" world type.
 *
 * <p>It extends the vanilla noise generator rather than replacing it, so everything Minecraft
 * already does well — surfaces, aquifers, structures, decoration — keeps working. The rules are
 * applied by handing the superclass a rewritten {@link NoiseGeneratorSettings} and a filtered
 * biome source, plus a few targeted overrides here for things that live outside the noise system.
 *
 * <p>The rules are part of the codec, which is what makes them stick: they are written into the
 * world's dimension data, so reopening the world regenerates chunks with the same settings and the
 * world stays consistent even if the mod's defaults change later.
 */
public class CustomChunkGenerator extends NoiseBasedChunkGenerator {

    public static final Identifier TYPE_ID = Identifier.fromNamespaceAndPath("customworldgen", "custom");

    public static final MapCodec<CustomChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(gen -> gen.baseBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(gen -> gen.baseSettings),
            CustomRules.CODEC.fieldOf("rules").forGetter(gen -> gen.rules)
    ).apply(instance, CustomChunkGenerator::new));

    private final BiomeSource baseBiomeSource;
    private final Holder<NoiseGeneratorSettings> baseSettings;
    private final CustomRules rules;
    private final BlockRewriter blockRewriter;
    private final boolean forcePlace;

    public CustomChunkGenerator(BiomeSource baseBiomeSource,
                                Holder<NoiseGeneratorSettings> baseSettings,
                                CustomRules rules) {
        super(new RuleBiomeSource(baseBiomeSource, rules), RuleNoiseSettings.apply(baseSettings, rules));
        this.baseBiomeSource = baseBiomeSource;
        this.baseSettings = baseSettings;
        this.rules = rules;
        this.blockRewriter = BlockRewriter.of(rules.blocks);
        this.forcePlace = rules.blocks.forcePlace;
        if (this.forcePlace) {
            ForcePlacement.arm();
        }
    }

    /**
     * Builds a generator from an existing overworld generator, reusing its biome source and noise
     * settings so datapacks that customise the overworld are respected.
     */
    public static CustomChunkGenerator from(RegistryAccess registries,
                                            ChunkGenerator existing,
                                            CustomRules rules) {
        BiomeSource biomeSource;
        Holder<NoiseGeneratorSettings> settings;

        if (existing instanceof CustomChunkGenerator custom) {
            // Re-editing: unwrap so rules are re-applied to the original vanilla base, not stacked
            // on top of the previous edit.
            biomeSource = custom.baseBiomeSource;
            settings = custom.baseSettings;
        } else if (existing instanceof NoiseBasedChunkGenerator noise) {
            biomeSource = noise.getBiomeSource();
            settings = noise.generatorSettings();
        } else {
            throw new IllegalArgumentException(
                    "Custom world generation needs a noise-based overworld, got " + existing.getClass().getName());
        }

        return new CustomChunkGenerator(biomeSource, baseSettingsFor(registries, settings, rules), rules);
    }

    /**
     * Terrain style presets swap the whole base noise settings rather than nudging sliders.
     *
     * <p>Only applies to overworld-style dimensions: swapping the Nether or the End onto the
     * amplified overworld preset would replace their terrain wholesale, which is not what an
     * overworld-flavoured toggle should do. The editor also hides these rules outside the overworld,
     * but the check belongs here too — settings files can be hand-edited.
     */
    private static Holder<NoiseGeneratorSettings> baseSettingsFor(RegistryAccess registries,
                                                                  Holder<NoiseGeneratorSettings> current,
                                                                  CustomRules rules) {
        if (!isOverworldFamily(current)) {
            return current;
        }
        ResourceKey<NoiseGeneratorSettings> wanted;
        if (rules.terrain.floatingIslands) {
            wanted = NoiseGeneratorSettings.FLOATING_ISLANDS;
        } else if (rules.terrain.amplified) {
            wanted = NoiseGeneratorSettings.AMPLIFIED;
        } else {
            return current.unwrapKey()
                    .filter(key -> key.equals(NoiseGeneratorSettings.AMPLIFIED)
                            || key.equals(NoiseGeneratorSettings.FLOATING_ISLANDS))
                    // Coming back off a style preset returns to plain overworld rather than sticking.
                    .map(key -> lookup(registries, NoiseGeneratorSettings.OVERWORLD))
                    .orElse(current);
        }
        return lookup(registries, wanted);
    }

    /**
     * Unkeyed settings (a datapack's inline generator) count as overworld-family: they are only
     * reachable here when the user is editing the overworld, and refusing to touch them would make
     * the style toggles silently do nothing on a modded overworld.
     */
    private static boolean isOverworldFamily(Holder<NoiseGeneratorSettings> settings) {
        return settings.unwrapKey()
                .map(key -> key.equals(NoiseGeneratorSettings.OVERWORLD)
                        || key.equals(NoiseGeneratorSettings.AMPLIFIED)
                        || key.equals(NoiseGeneratorSettings.LARGE_BIOMES)
                        || key.equals(NoiseGeneratorSettings.FLOATING_ISLANDS))
                .orElse(true);
    }

    private static Holder<NoiseGeneratorSettings> lookup(RegistryAccess registries,
                                                         ResourceKey<NoiseGeneratorSettings> key) {
        return registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(key);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /**
     * 26.3 merged noise, surface and carving into one terrain stage, so the post-terrain work hangs
     * off the future rather than off a separate surface hook.
     *
     * <p>Carving is scoped by a mixin on the private carve step instead of here: that stage runs on a
     * worker thread, so rules set around this call would not be visible to it.
     */
    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender,
                                                       RandomState randomState,
                                                       StructureManager structureManager,
                                                       BiomeManager biomeManager,
                                                       WorldGenRegion region,
                                                       Set<Holder<Biome>> biomes) {
        return super.buildTerrain(chunk, blender, randomState, structureManager, biomeManager, region, biomes)
                .thenApply(built -> {
                    if (rules.terrain.flatBedrock) {
                        flattenBedrock(built);
                    }
                    rewriteTerrain(built);
                    return built;
                });
    }

    /**
     * Applies the Blocks rules to terrain and surface.
     *
     * <p>Those are written directly into chunk sections for speed and never pass through the world
     * access features use, so they have to be swept afterwards. Skipped entirely unless the user set
     * a block rule, which keeps the cost at nothing for everyone else.
     */
    private void rewriteTerrain(ChunkAccess chunk) {
        if (blockRewriter.isEmpty()) {
            return;
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        ChunkPos pos = chunk.getPos();
        for (int y = chunk.getMinY(); y < chunk.getMaxY() + 1; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    cursor.set(pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z);
                    BlockState existing = chunk.getBlockState(cursor);
                    if (existing.isAir()) {
                        continue;
                    }
                    BlockState rewritten = blockRewriter.rewrite(existing);
                    if (rewritten != existing) {
                        chunk.setBlockState(cursor, rewritten);
                    }
                }
            }
        }
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        // Features write through the world access, which cannot see the generator; hand the rewriter
        // over on this thread for the duration of the call.
        ActiveBlockRewriter.push(blockRewriter);
        if (forcePlace) {
            ForcePlacement.push();
        }
        try {
            super.applyBiomeDecoration(level, chunk, structureManager);
        } finally {
            ActiveBlockRewriter.pop();
            if (forcePlace) {
                ForcePlacement.pop();
            }
        }
    }


    /**
     * Vanilla scatters bedrock through the lowest five layers via the surface rules. Rewriting those
     * rules would mean rebuilding the whole overworld rule tree, so the rough band is simply
     * levelled after the fact: one solid layer at the bottom, stone above it.
     */
    private void flattenBedrock(ChunkAccess chunk) {
        int minY = chunk.getMinY();
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        BlockState filler = generatorSettings().value().defaultBlock();
        ChunkPos pos = chunk.getPos();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int dy = 0; dy <= 5; dy++) {
                    int y = minY + dy;
                    cursor.set(pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z);
                    BlockState existing = chunk.getBlockState(cursor);
                    if (dy == 0) {
                        chunk.setBlockState(cursor, bedrock);
                    } else if (existing.is(Blocks.BEDROCK)) {
                        chunk.setBlockState(cursor, filler);
                    }
                }
            }
        }
    }

    public CustomRules rules() {
        return rules;
    }

    public BiomeSource baseBiomeSource() {
        return baseBiomeSource;
    }

    public Holder<NoiseGeneratorSettings> baseSettings() {
        return baseSettings;
    }
}

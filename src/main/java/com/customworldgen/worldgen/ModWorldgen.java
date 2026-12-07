package com.customworldgen.worldgen;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.core.registries.Registries;

import static com.customworldgen.CustomWorldGen.MOD_ID;

/** Registers the generator, biome source and density function types this mod serialises. */
public final class ModWorldgen {

    /** Matches {@code data/customworldgen/worldgen/world_preset/custom.json}. */
    public static final ResourceKey<WorldPreset> CUSTOM_PRESET =
            ResourceKey.create(Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(MOD_ID, "custom"));

    /**
     * The live world type. It has no editor at creation — the rules are configured in game — so it
     * deliberately has no entry in {@code getPresetEditor}, which is what hides the customise button.
     */
    public static final ResourceKey<WorldPreset> CUSTOM_LIVE_PRESET =
            ResourceKey.create(Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(MOD_ID, "custom_live"));

    private ModWorldgen() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, CustomChunkGenerator.TYPE_ID,
                CustomChunkGenerator.CODEC);
        Registry.register(BuiltInRegistries.BIOME_SOURCE, RuleBiomeSource.typeId(),
                RuleBiomeSource.CODEC);
        // No mod-owned density function on 26.3: landmass size is applied by rewriting the vanilla
        // noise nodes, so there is no extra type to register.
    }
}

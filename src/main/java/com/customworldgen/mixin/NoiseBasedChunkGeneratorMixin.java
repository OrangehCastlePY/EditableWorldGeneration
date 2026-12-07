package com.customworldgen.mixin;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.worldgen.CarverRules;
import com.customworldgen.worldgen.CustomChunkGenerator;
import com.customworldgen.worldgen.RuleNoiseSettings;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies the underground lava level rule.
 *
 * <p>Vanilla hardcodes the deep lava surface at y=-54 inside a private helper, so unlike sea level
 * it cannot be set through {@link NoiseGeneratorSettings}. The settings instance identifies which
 * rule set produced it, which keeps this scoped to custom worlds.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {

    @Inject(method = "createFluidPicker", at = @At("HEAD"), cancellable = true)
    private static void customworldgen$customLavaLevel(NoiseGeneratorSettings settings,
                                                       CallbackInfoReturnable<Aquifer.FluidPicker> cir) {
        Integer lavaLevel = RuleNoiseSettings.lavaLevelFor(settings);
        if (lavaLevel == null) {
            return;
        }
        int seaLevel = settings.seaLevel();
        Aquifer.FluidStatus lava = new Aquifer.FluidStatus(lavaLevel, Blocks.LAVA.defaultBlockState());
        Aquifer.FluidStatus sea = new Aquifer.FluidStatus(seaLevel, settings.defaultFluid());
        int threshold = Math.min(lavaLevel, seaLevel);
        cir.setReturnValue((x, y, z) -> y < threshold ? lava : sea);
    }

    /**
     * Scopes the carver rules to the generator doing the carving, and skips carving entirely when
     * the rules ask for no caves.
     *
     * <p>26.3 folded carving into the terrain stage, which runs on a worker thread, so setting the
     * rules around the call from outside would not reach it. Setting them here instead puts them on
     * the thread that actually carves.
     *
     * <p>The value is assigned on every entry — cleared for a vanilla generator rather than merely
     * popped afterwards — so a carver can never read a value left behind by an earlier chunk on the
     * same pooled thread, even if carving threw.
     */
    @Inject(method = "generateCarvers", at = @At("HEAD"), cancellable = true)
    private void customworldgen$scopeCarvers(ChunkAccess chunk, Blender blender, NoiseChunk noiseChunk,
                                             RandomState randomState, BiomeManager biomeManager,
                                             WorldGenRegion region, MaterialRule materialRule,
                                             CallbackInfo ci) {
        CustomRules rules = (Object) this instanceof CustomChunkGenerator custom ? custom.rules() : null;
        if (rules == null) {
            CarverRules.pop();
            return;
        }
        if (!rules.caves.carvers) {
            CarverRules.pop();
            ci.cancel();
            return;
        }
        CarverRules.push(rules);
    }

    @Inject(method = "generateCarvers", at = @At("RETURN"))
    private void customworldgen$releaseCarvers(ChunkAccess chunk, Blender blender, NoiseChunk noiseChunk,
                                               RandomState randomState, BiomeManager biomeManager,
                                               WorldGenRegion region, MaterialRule materialRule,
                                               CallbackInfo ci) {
        CarverRules.pop();
    }
}

package com.customworldgen.mixin;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.worldgen.RuleAwareStructureState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Re-spaces structures according to the frequency and spacing rules.
 *
 * <p>Vanilla's grid maths is repeated here with adjusted spacing rather than the result being
 * filtered afterwards, because filtering can only ever remove structures — this way the frequency
 * slider genuinely works in both directions. The placement object itself is shared across worlds,
 * so the adjusted values are derived per call from the state being placed into and nothing is
 * mutated.
 */
@Mixin(RandomSpreadStructurePlacement.class)
public abstract class RandomSpreadStructurePlacementMixin {

    @Shadow
    @Final
    private int spacing;

    @Shadow
    @Final
    private int separation;

    @Shadow
    @Final
    private RandomSpreadType spreadType;

    @Inject(method = "isPlacementChunk", at = @At("HEAD"), cancellable = true)
    private void customworldgen$respace(ChunkGeneratorStructureState state, int chunkX, int chunkZ,
                                        CallbackInfoReturnable<Boolean> cir) {
        if (!(state instanceof RuleAwareStructureState aware)) {
            return;
        }
        CustomRules rules = aware.customworldgen$rules();
        if (rules == null) {
            return;
        }
        double frequency = Math.max(rules.structures.frequency, 0.01);
        double spread = Math.max(rules.structures.separation, 0.01);
        if (Math.abs(frequency - 1.0) < 1.0e-4 && Math.abs(spread - 1.0) < 1.0e-4) {
            return;
        }

        // More frequent means a tighter grid; wider spacing means a looser one.
        int newSpacing = Mth.clamp((int) Math.round(spacing / frequency * spread), 1, 4096);
        int newSeparation = Mth.clamp((int) Math.round(separation * spread), 0, newSpacing - 1);

        int cellX = Math.floorDiv(chunkX, newSpacing);
        int cellZ = Math.floorDiv(chunkZ, newSpacing);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureWithSalt(state.getLevelSeed(), cellX, cellZ,
                ((AbstractSpreadingStructurePlacement) (Object) this).salt());

        int range = newSpacing - newSeparation;
        int offsetX = spreadType.evaluate(random, range);
        int offsetZ = spreadType.evaluate(random, range);

        cir.setReturnValue(cellX * newSpacing + offsetX == chunkX
                && cellZ * newSpacing + offsetZ == chunkZ);
    }
}

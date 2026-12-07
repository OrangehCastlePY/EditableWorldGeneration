package com.customworldgen.mixin;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.worldgen.RuleAwareStructureState;
import com.customworldgen.worldgen.RuleBiomeSource;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Removes structure sets the rules switch off, and exposes the rules to placement code.
 *
 * <p>Filtering the set list is exact: a structure that is not in the list is never positioned, never
 * searched for, and never referenced by chunks — which is cleaner than rejecting it later and
 * leaving dangling references behind.
 */
@Mixin(ChunkGeneratorStructureState.class)
public abstract class ChunkGeneratorStructureStateMixin implements RuleAwareStructureState {

    @Shadow
    @Final
    private BiomeSource biomeSource;

    @Shadow
    @Final
    private List<Holder<StructureSet>> possibleStructureSets;

    @Unique
    private List<Holder<StructureSet>> customworldgen$filtered;

    /** The vanilla structure set holding every stronghold placement. */
    @Unique
    private static final String customworldgen$STRONGHOLDS = "minecraft:strongholds";

    @Nullable
    @Override
    public CustomRules customworldgen$rules() {
        return biomeSource instanceof RuleBiomeSource rule ? rule.rules() : null;
    }

    @Inject(method = "possibleStructureSets", at = @At("HEAD"), cancellable = true)
    private void customworldgen$filterSets(CallbackInfoReturnable<List<Holder<StructureSet>>> cir) {
        CustomRules rules = customworldgen$rules();
        if (rules == null) {
            return;
        }
        if (customworldgen$filtered == null) {
            customworldgen$filtered = customworldgen$compute(rules);
        }
        cir.setReturnValue(customworldgen$filtered);
    }

    @Unique
    private List<Holder<StructureSet>> customworldgen$compute(CustomRules rules) {
        if (!rules.structures.enabled) {
            return List.of();
        }
        return possibleStructureSets.stream()
                .filter(holder -> {
                    String id = holder.unwrapKey().map(key -> key.identifier().toString()).orElse("");
                    if (rules.structures.disabledSets.contains(id)) {
                        return false;
                    }
                    return rules.structures.strongholds || !id.equals(customworldgen$STRONGHOLDS);
                })
                .toList();
    }
}

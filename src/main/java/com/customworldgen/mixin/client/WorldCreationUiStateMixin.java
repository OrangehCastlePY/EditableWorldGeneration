package com.customworldgen.mixin.client;

import com.customworldgen.client.gui.RulesEditorScreen;
import com.customworldgen.rules.DimensionSlot;
import com.customworldgen.rules.WorldRules;
import com.customworldgen.worldgen.CustomChunkGenerator;
import com.customworldgen.worldgen.ModWorldgen;
import com.customworldgen.worldgen.WorldDimensionsSupport;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Supplies the editor for the "Custom" world type.
 *
 * <p>Hooking the vanilla preset-editor lookup rather than adding a parallel button means the
 * existing Customize button wiring — when it is shown, when it is enabled, what it does — applies
 * to this mod for free. {@code PresetEditor.EDITORS} is an immutable map, so this is also the only
 * place it can be extended without rewriting vanilla state.
 */
@Mixin(WorldCreationUiState.class)
public abstract class WorldCreationUiStateMixin {

    @Inject(method = "getPresetEditor", at = @At("HEAD"), cancellable = true)
    private void customworldgen$provideEditor(CallbackInfoReturnable<PresetEditor> cir) {
        WorldCreationUiState self = (WorldCreationUiState) (Object) this;
        Holder<WorldPreset> preset = self.getWorldType().preset();
        if (preset == null || !preset.is(ModWorldgen.CUSTOM_PRESET)) {
            return;
        }
        cir.setReturnValue((screen, context) ->
                new RulesEditorScreen(screen, context, customworldgen$currentRules(context)));
    }

    /**
     * Reopening the editor should show what is already configured, so existing rules are read back
     * off each dimension's generator rather than resetting to defaults every time. Dimensions that
     * are still vanilla simply keep their default rule set.
     */
    private static WorldRules customworldgen$currentRules(WorldCreationContext context) {
        WorldRules rules = WorldRules.defaults();
        for (DimensionSlot slot : DimensionSlot.values()) {
            ChunkGenerator generator = WorldDimensionsSupport.generatorFor(
                    context.selectedDimensions(), slot.stem());
            if (generator instanceof CustomChunkGenerator custom) {
                rules.set(slot, custom.rules().copy());
            }
        }
        return rules;
    }
}

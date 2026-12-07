package com.customworldgen.mixin.client;

import com.customworldgen.worldgen.LiveWorldSetup;
import com.customworldgen.worldgen.ModWorldgen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Turns a live world's dimensions into custom ones as it is created.
 *
 * <p>The live type has no editor, so nothing else would ever wrap its generators. Done here rather
 * than when the type is selected, because selecting a type is reversible and rewriting the dimensions
 * on every click of the world-type button would fight vanilla's own state handling.
 */
@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenLiveMixin {

    @Inject(method = "onCreate", at = @At("HEAD"))
    private void customworldgen$prepareLiveWorld(CallbackInfo ci) {
        CreateWorldScreen self = (CreateWorldScreen) (Object) this;
        Holder<WorldPreset> preset = self.getUiState().getWorldType().preset();
        if (preset == null || !preset.is(ModWorldgen.CUSTOM_LIVE_PRESET)) {
            return;
        }
        self.getUiState().updateDimensions(LiveWorldSetup::wrap);
    }
}

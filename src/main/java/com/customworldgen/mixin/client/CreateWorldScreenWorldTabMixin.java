package com.customworldgen.mixin.client;

import com.customworldgen.worldgen.ModWorldgen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Relabels the world type's customise button to "Edit Rules" while the Custom world type is
 * selected, so the button reads as belonging to this mod without adding a second control that would
 * have to duplicate vanilla's show/hide logic.
 */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab")
public abstract class CreateWorldScreenWorldTabMixin {

    @Shadow
    @Final
    private Button customizeTypeButton;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void customworldgen$trackWorldType(CreateWorldScreen parent, CallbackInfo ci) {
        customworldgen$applyLabel(parent);
        parent.getUiState().addListener(state -> customworldgen$applyLabel(parent));
    }

    private void customworldgen$applyLabel(CreateWorldScreen parent) {
        Holder<WorldPreset> preset = parent.getUiState().getWorldType().preset();
        boolean custom = preset != null && preset.is(ModWorldgen.CUSTOM_PRESET);
        customizeTypeButton.setMessage(custom
                ? Component.translatable("customworldgen.button.edit_rules")
                : Component.translatable("selectWorld.customizeType"));
    }
}

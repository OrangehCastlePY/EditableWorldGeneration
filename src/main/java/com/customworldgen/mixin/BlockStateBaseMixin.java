package com.customworldgen.mixin;

import com.customworldgen.worldgen.ForcePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets features place on ground that would normally reject them.
 *
 * <p>This is the single gate behind most of what goes missing when the surface is substituted away.
 * A tree is placed only where a sapling could survive, and grass, flowers and mushrooms each test
 * the same way, so ignoring it here covers all of them at once rather than needing a mixin per
 * feature.
 *
 * <p>Only active while a custom world with the rule enabled is decorating, so ordinary block
 * behaviour is untouched.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {

    @Inject(method = "canSurvive(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z",
            at = @At("HEAD"), cancellable = true)
    private void customworldgen$forcePlace(LevelReader level, BlockPos pos,
                                           CallbackInfoReturnable<Boolean> cir) {
        if (ForcePlacement.active()) {
            cir.setReturnValue(true);
        }
    }
}

package com.customworldgen.mixin;

import com.customworldgen.worldgen.ActiveBlockRewriter;
import com.customworldgen.worldgen.BlockRewriter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Applies the Blocks rules to everything features, structures and carvers place.
 *
 * <p>Terrain and surface blocks are handled by a sweep over the finished chunk instead — those are
 * written straight into chunk sections for speed and never come through here.
 */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin {

    @ModifyVariable(method = "setBlock", at = @At("HEAD"), argsOnly = true)
    private BlockState customworldgen$rewrite(BlockState state, BlockPos pos) {
        BlockRewriter rewriter = ActiveBlockRewriter.current();
        return rewriter == null ? state : rewriter.rewrite(state);
    }
}

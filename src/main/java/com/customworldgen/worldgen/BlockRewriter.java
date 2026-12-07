package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/**
 * Applies the Blocks rules to every state generation tries to place.
 *
 * <p>Ids are resolved to blocks once, when the generator is built, rather than on every placement —
 * a chunk writes hundreds of thousands of states and a registry lookup per block would be felt.
 *
 * <p>Substitutions map whole blocks rather than exact states, so replacing oak leaves catches every
 * variant of them. The replacement keeps its own default state; carrying properties across would
 * mean guessing which ones correspond, and most pairs share none.
 */
public final class BlockRewriter {

    /** Shared no-op, so worlds without block rules pay nothing. */
    public static final BlockRewriter EMPTY = new BlockRewriter(Map.of());

    private final Map<Block, BlockState> rewrites;

    private BlockRewriter(Map<Block, BlockState> rewrites) {
        this.rewrites = rewrites;
    }

    public static BlockRewriter of(CustomRules.BlockRules rules) {
        if (rules.isEmpty()) {
            return EMPTY;
        }
        Map<Block, BlockState> map = new HashMap<>();

        // Replacements first, so an explicit substitution for a block the user also disabled is not
        // silently overwritten by the blanket "becomes air" rule below.
        rules.replacements.forEach((from, to) -> {
            Block source = lookup(from);
            Block target = lookup(to);
            if (source != null && target != null && source != target) {
                map.put(source, target.defaultBlockState());
            }
        });
        for (String id : rules.disabled) {
            Block block = lookup(id);
            if (block != null) {
                map.put(block, Blocks.AIR.defaultBlockState());
            }
        }
        return map.isEmpty() ? EMPTY : new BlockRewriter(map);
    }

    private static Block lookup(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null) {
            return null;
        }
        // An id from a mod that is no longer installed simply resolves to nothing, which is ignored
        // rather than failing the world.
        return BuiltInRegistries.BLOCK.get(key).map(Holder.Reference::value).orElse(null);
    }

    public boolean isEmpty() {
        return rewrites.isEmpty();
    }

    /** Returns the state to place, which is the original when no rule applies. */
    public BlockState rewrite(BlockState state) {
        if (rewrites.isEmpty()) {
            return state;
        }
        BlockState replacement = rewrites.get(state.getBlock());
        return replacement == null ? state : replacement;
    }
}

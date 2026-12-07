package com.customworldgen.worldgen;

import org.jetbrains.annotations.Nullable;

/**
 * Makes the active block rewriter visible to feature placement.
 *
 * <p>Features write through {@code WorldGenRegion}, which has no reference back to the chunk
 * generator, and worldgen runs chunks in parallel — so the rewriter rides on the thread doing the
 * decorating, exactly as the carver rules do. Set and cleared around the vanilla call in
 * {@link CustomChunkGenerator#applyBiomeDecoration}, which bounds it to custom worlds.
 */
public final class ActiveBlockRewriter {

    private static final ThreadLocal<BlockRewriter> CURRENT = new ThreadLocal<>();

    private ActiveBlockRewriter() {
    }

    public static void push(BlockRewriter rewriter) {
        CURRENT.set(rewriter);
    }

    public static void pop() {
        CURRENT.remove();
    }

    @Nullable
    public static BlockRewriter current() {
        return CURRENT.get();
    }
}

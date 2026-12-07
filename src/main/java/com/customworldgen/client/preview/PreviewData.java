package com.customworldgen.client.preview;

import java.util.List;

/**
 * A generated preview patch, ready to draw.
 *
 * <p>Flat arrays indexed {@code z * size + x}: the renderer walks these every frame, so keeping the
 * data primitive avoids per-frame allocation while the model spins.
 */
public record PreviewData(
        int size,
        long seed,
        int seaLevel,
        /** Y of the highest solid block in each column. */
        int[] surfaceY,
        /** Packed 0xRRGGBB surface colour per column. */
        int[] surfaceColor,
        /** Columns whose surface sits below sea level. */
        boolean[] submerged,
        /** Water tint per column, used where {@link #submerged} is set. */
        int[] waterColor,
        /** False where the column is empty all the way down — the End's void between islands. */
        boolean[] hasSurface,
        List<Tree> trees,
        int minSurfaceY,
        int maxSurfaceY,
        /** World coordinates this patch was sampled at; non-zero for the End's outer ring. */
        int originX,
        int originZ
) {

    /** How a plant marker is drawn. */
    public enum Shape {
        /** Trunk with a canopy: overworld trees and the Nether's capped fungi. */
        TREE,
        /** A tall thin stem with a small bud — chorus plants, which have no canopy at all. */
        STALK
    }

    /** An indicative plant marker — see {@link PreviewGenerator} for why these are approximate. */
    public record Tree(int x, int z, int baseY, int height, int leafColor, Shape shape) {
    }

    public int index(int x, int z) {
        return z * size + x;
    }

    public int surfaceAt(int x, int z) {
        return surfaceY[index(x, z)];
    }

    public boolean solidAt(int x, int z) {
        return hasSurface[index(x, z)];
    }

    /** Height span of the patch, floored at 1 so a perfectly flat world still scales sanely. */
    public int verticalRange() {
        return Math.max(1, maxSurfaceY - minSurfaceY);
    }
}

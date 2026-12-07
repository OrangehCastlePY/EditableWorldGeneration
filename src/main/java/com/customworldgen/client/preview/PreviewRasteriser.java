package com.customworldgen.client.preview;

import java.util.Arrays;

/**
 * Draws a {@link PreviewMesh} into a pixel buffer on the CPU.
 *
 * <p>This exists because Minecraft's GUI stopped being able to draw arbitrary 3D geometry: from
 * 1.21.6 the GUI is strictly 2D and 3D content goes through a closed set of "picture in picture"
 * render states with no hook for a custom mesh. Rasterising here sidesteps that entirely — the
 * result is an ordinary image, and every version can blit an image.
 *
 * <p>It also removes a whole class of bug. The GPU path had to borrow global {@code RenderSystem}
 * state and hand it back exactly as found; getting that subtly wrong is what once left the editor's
 * rule list smeared. Nothing here touches renderer state at all.
 *
 * <p>Depth is resolved by painter's algorithm rather than a depth buffer: quads are sorted back to
 * front and drawn in that order, which is also what makes translucent water blend correctly against
 * the terrain behind it.
 */
public final class PreviewRasteriser {

    /** Scratch buffers, reused across frames — this runs every frame while the model spins. */
    private float[] projX = new float[0];
    private float[] projY = new float[0];
    private float[] depth = new float[0];
    private Integer[] order = new Integer[0];

    /**
     * Projects, sorts and fills the mesh into {@code pixels} (0xAARRGGBB, row-major).
     *
     * @param spinDegrees rotation about the vertical axis
     * @param tiltDegrees camera pitch; 90 looks straight down
     */
    public void render(PreviewMesh mesh, int[] pixels, int width, int height,
                       float spinDegrees, float tiltDegrees, int background) {
        Arrays.fill(pixels, background);
        int quads = mesh.count();
        if (quads == 0) {
            return;
        }

        ensureCapacity(quads);

        float[] xyz = mesh.vertices();
        double spin = Math.toRadians(spinDegrees);
        double tilt = Math.toRadians(tiltDegrees);
        float sinS = (float) Math.sin(spin), cosS = (float) Math.cos(spin);
        float sinT = (float) Math.sin(tilt), cosT = (float) Math.cos(tilt);

        float scale = fitScale(mesh, width, height, sinT, cosT);
        float centreX = width / 2.0f;
        float centreY = height / 2.0f;

        for (int q = 0; q < quads; q++) {
            float sumDepth = 0;
            for (int v = 0; v < 4; v++) {
                int i = q * 12 + v * 3;
                float x = xyz[i], y = xyz[i + 1], z = xyz[i + 2];

                // Spin about Y, then pitch about X. The camera looks along -Z afterwards, so the
                // remaining z is depth with larger values nearer the viewer.
                float x1 = x * cosS + z * sinS;
                float z1 = -x * sinS + z * cosS;
                float y2 = y * cosT - z1 * sinT;
                float z2 = y * sinT + z1 * cosT;

                projX[q * 4 + v] = centreX + x1 * scale;
                projY[q * 4 + v] = centreY - y2 * scale;
                sumDepth += z2;
            }
            depth[q] = sumDepth * 0.25f;
            order[q] = q;
        }

        // Farthest first. Boxed indices so the comparator can sort without a primitive sort helper;
        // a few thousand elements once per frame is not worth hand-rolling a quicksort for.
        Arrays.sort(order, 0, quads, (a, b) -> Float.compare(depth[a], depth[b]));

        int[] colours = mesh.colours();
        for (int i = 0; i < quads; i++) {
            int q = order[i];
            fillQuad(pixels, width, height, q, colours[q]);
        }
    }

    private void ensureCapacity(int quads) {
        if (order.length < quads) {
            projX = new float[quads * 4];
            projY = new float[quads * 4];
            depth = new float[quads];
            order = new Integer[quads];
        }
    }

    /**
     * Largest scale at which the model still fits the panel, at any spin angle.
     *
     * <p>Bounding the model by its horizontal radius alone is not enough. Spinning sweeps a point at
     * radius r through every horizontal offset up to r, but tilting then folds terrain height into
     * the vertical extent as well: a point ends up at most {@code height*cos(tilt) + r*sin(tilt)}
     * from the centre vertically. Ignoring that term is what let tall terrain overflow the panel.
     *
     * <p>Both bounds are worst-case over spin, so the scale is constant as the model turns. Deriving
     * it from the current angle instead would make the model breathe in and out while spinning.
     */
    private static float fitScale(PreviewMesh mesh, int width, int height, float sinT, float cosT) {
        float maxRadius = 0.001f;
        float maxHeight = 0.0f;
        float[] xyz = mesh.vertices();
        int floats = mesh.count() * 12;
        for (int i = 0; i < floats; i += 3) {
            maxRadius = Math.max(maxRadius, (float) Math.hypot(xyz[i], xyz[i + 2]));
            maxHeight = Math.max(maxHeight, Math.abs(xyz[i + 1]));
        }

        float spanX = maxRadius * 2.0f;
        float spanY = (maxHeight * Math.abs(cosT) + maxRadius * Math.abs(sinT)) * 2.0f;
        // A little breathing room so edges are never flush against the panel border.
        return Math.min(width / spanX, height / Math.max(spanY, 0.001f)) * 0.92f;
    }

    /**
     * Scanline fill of one convex quad.
     *
     * <p>Works edge by edge rather than splitting into triangles: for a convex polygon each scanline
     * crosses exactly two edges, so the span is simply the min and max of the crossings.
     */
    private void fillQuad(int[] pixels, int width, int height, int quad, int colour) {
        int base = quad * 4;
        float minYf = Float.MAX_VALUE, maxYf = -Float.MAX_VALUE;
        for (int v = 0; v < 4; v++) {
            minYf = Math.min(minYf, projY[base + v]);
            maxYf = Math.max(maxYf, projY[base + v]);
        }

        int yStart = Math.max(0, (int) Math.floor(minYf));
        int yEnd = Math.min(height - 1, (int) Math.ceil(maxYf));
        if (yStart > yEnd) {
            return;
        }

        int alpha = (colour >>> 24) & 0xFF;
        if (alpha == 0) {
            return;
        }

        for (int y = yStart; y <= yEnd; y++) {
            float sampleY = y + 0.5f;
            float spanLeft = Float.MAX_VALUE;
            float spanRight = -Float.MAX_VALUE;

            for (int e = 0; e < 4; e++) {
                float ax = projX[base + e], ay = projY[base + e];
                int next = base + ((e + 1) & 3);
                float bx = projX[next], by = projY[next];
                if (ay == by) {
                    continue;
                }
                // Half-open test, so a vertex shared by two edges is not counted twice.
                if ((sampleY >= ay && sampleY < by) || (sampleY >= by && sampleY < ay)) {
                    float t = (sampleY - ay) / (by - ay);
                    float x = ax + t * (bx - ax);
                    spanLeft = Math.min(spanLeft, x);
                    spanRight = Math.max(spanRight, x);
                }
            }
            if (spanLeft > spanRight) {
                continue;
            }

            int xStart = Math.max(0, (int) Math.floor(spanLeft));
            int xEnd = Math.min(width - 1, (int) Math.ceil(spanRight) - 1);
            int row = y * width;
            if (alpha == 255) {
                for (int x = xStart; x <= xEnd; x++) {
                    pixels[row + x] = colour;
                }
            } else {
                for (int x = xStart; x <= xEnd; x++) {
                    pixels[row + x] = blend(pixels[row + x], colour, alpha);
                }
            }
        }
    }

    private static int blend(int dst, int src, int alpha) {
        int inv = 255 - alpha;
        int r = (((src >> 16) & 0xFF) * alpha + ((dst >> 16) & 0xFF) * inv) / 255;
        int g = (((src >> 8) & 0xFF) * alpha + ((dst >> 8) & 0xFF) * inv) / 255;
        int b = ((src & 0xFF) * alpha + (dst & 0xFF) * inv) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}

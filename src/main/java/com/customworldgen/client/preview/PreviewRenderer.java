package com.customworldgen.client.preview;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Draws the spinning preview by rasterising it to a texture and blitting that texture.
 *
 * <p>All the geometry work happens in {@link PreviewRasteriser}, which touches no rendering API at
 * all. This class is the only version-specific part: create a texture, copy pixels into it, blit
 * it. That keeps the interesting code identical across every Minecraft version the mod supports,
 * and it is the only approach that still works from 1.21.6 on, where the GUI became strictly 2D.
 */
public final class PreviewRenderer implements AutoCloseable {

    /** Rasterise at a fixed resolution and let the blit scale it; panels are small and vary. */
    private static final int TEXTURE_SIZE = 256;
    private static final int BACKGROUND = 0x00000000;

    private final PreviewRasteriser rasteriser = new PreviewRasteriser();
    private final int[] pixels = new int[TEXTURE_SIZE * TEXTURE_SIZE];

    private DynamicTexture texture;
    private Identifier textureId;
    private PreviewMesh mesh;
    private PreviewData meshSource;

    public void render(GuiGraphicsExtractor graphics, PreviewData data,
                       int panelX, int panelY, int panelWidth, int panelHeight,
                       float spinDegrees, float tiltDegrees) {
        // Geometry only changes when a new patch is generated; the camera moving is not a reason to
        // rebuild several thousand quads.
        if (mesh == null || meshSource != data) {
            mesh = PreviewMesh.build(data);
            meshSource = data;
        }

        rasteriser.render(mesh, pixels, TEXTURE_SIZE, TEXTURE_SIZE, spinDegrees, tiltDegrees, BACKGROUND);
        upload();

        // The shorter blit overloads take the drawn size as the sampled size too, which crops the
        // texture to the panel's top-left corner instead of scaling it down — the whole image has to
        // be named explicitly as the source region.
        graphics.blit(RenderPipelines.GUI_TEXTURED, textureId, panelX, panelY, 0.0f, 0.0f,
                panelWidth, panelHeight, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    private void upload() {
        if (texture == null) {
            texture = new DynamicTexture("customworldgen_preview", TEXTURE_SIZE, TEXTURE_SIZE, false);
            textureId = Identifier.fromNamespaceAndPath("customworldgen", "preview");
            Minecraft.getInstance().getTextureManager().register(textureId, texture);
        }
        NativeImage image = texture.getPixels();
        if (image == null) {
            return;
        }
        for (int y = 0; y < TEXTURE_SIZE; y++) {
            int row = y * TEXTURE_SIZE;
            for (int x = 0; x < TEXTURE_SIZE; x++) {
                image.setPixel(x, y, pixels[row + x]);
            }
        }
        texture.upload();
    }

    @Override
    public void close() {
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }
}

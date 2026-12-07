package com.customworldgen.client.preview;

/**
 * The preview as a flat list of coloured quads in model space.
 *
 * <p>Built once per generated patch and reused for every frame: only the camera moves, so there is
 * no reason to rebuild geometry while the model spins. Quads are stored in primitive arrays because
 * the rasteriser walks them several thousand times a second.
 *
 * <p>Model space is centred on the patch: x and z run from {@code -size/2} to {@code +size/2}, and
 * y is the world height scaled and re-centred so the whole patch fits a fixed vertical budget.
 */
public final class PreviewMesh {

    /** Face shading, brightest on top — the usual voxel trick for readable relief without lighting. */
    private static final float SHADE_TOP = 1.00f;
    private static final float SHADE_X = 0.78f;
    private static final float SHADE_Z = 0.62f;

    private static final int TRUNK_COLOR = 0x6B4A2F;
    /** Caps how tall the patch can draw so extreme height rules stay inside the panel. */
    private static final float MAX_MODEL_HEIGHT = 22.0f;

    /** 12 floats per quad: four corners, each x/y/z. */
    private final float[] xyz;
    /** Packed 0xAARRGGBB per quad. */
    private final int[] argb;
    private int count;

    private PreviewMesh(int capacity) {
        this.xyz = new float[capacity * 12];
        this.argb = new int[capacity];
    }

    public int count() {
        return count;
    }

    public float[] vertices() {
        return xyz;
    }

    public int[] colours() {
        return argb;
    }

    public static PreviewMesh build(PreviewData data) {
        int size = data.size();
        // Worst case per column: one top face, four side faces, one water face. Plants add a box
        // each. Over-allocating slightly is far cheaper than growing mid-build.
        int capacity = size * size * 6 + data.trees().size() * 12 + 16;
        PreviewMesh mesh = new PreviewMesh(capacity);

        float yScale = Math.min(1.0f, MAX_MODEL_HEIGHT / data.verticalRange());
        float centreY = (data.minSurfaceY() + data.maxSurfaceY()) / 2.0f;
        float half = size / 2.0f;

        mesh.addTerrain(data, yScale, centreY, half);
        mesh.addPlants(data, yScale, centreY, half);
        mesh.addWater(data, yScale, centreY, half);
        return mesh;
    }

    private void addTerrain(PreviewData data, float yScale, float centreY, float half) {
        int size = data.size();
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                if (!data.solidAt(x, z)) {
                    // Void column — the End between islands. Drawing it would floor the whole patch.
                    continue;
                }
                int height = data.surfaceAt(x, z);
                int colour = data.surfaceColor()[data.index(x, z)];
                float top = (height + 1 - centreY) * yScale;
                float x0 = x - half, x1 = x + 1 - half;
                float z0 = z - half, z1 = z + 1 - half;

                quad(x0, top, z0, x1, top, z0, x1, top, z1, x0, top, z1, colour, SHADE_TOP, 255);

                side(data, x, z, x - 1, z, top, colour, SHADE_X, yScale, centreY, half);
                side(data, x, z, x + 1, z, top, colour, SHADE_X, yScale, centreY, half);
                side(data, x, z, x, z - 1, top, colour, SHADE_Z, yScale, centreY, half);
                side(data, x, z, x, z + 1, top, colour, SHADE_Z, yScale, centreY, half);
            }
        }
    }

    private void side(PreviewData data, int x, int z, int nx, int nz, float top, int colour,
                      float shade, float yScale, float centreY, float half) {
        int size = data.size();
        int neighbour;
        if (nx < 0 || nz < 0 || nx >= size || nz >= size || !data.solidAt(nx, nz)) {
            // At the patch edge — or against void — drop a skirt to the lowest point, so the model
            // reads as a solid block and End islands get visible sides rather than floating tops.
            neighbour = data.minSurfaceY();
        } else {
            neighbour = data.surfaceAt(nx, nz);
        }
        if (neighbour >= data.surfaceAt(x, z)) {
            return;
        }
        float bottom = (neighbour + 1 - centreY) * yScale;
        float x0 = x - half, x1 = x + 1 - half;
        float z0 = z - half, z1 = z + 1 - half;

        if (nx != x) {
            float wall = nx < x ? x0 : x1;
            quad(wall, top, z0, wall, top, z1, wall, bottom, z1, wall, bottom, z0, colour, shade, 255);
        } else {
            float wall = nz < z ? z0 : z1;
            quad(x0, top, wall, x1, top, wall, x1, bottom, wall, x0, bottom, wall, colour, shade, 255);
        }
    }

    private void addWater(PreviewData data, float yScale, float centreY, float half) {
        int size = data.size();
        float surface = (data.seaLevel() + 1 - centreY) * yScale;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int i = data.index(x, z);
                if (!data.submerged()[i]) {
                    continue;
                }
                // Deeper water reads darker, which is what makes coastlines legible.
                int depth = data.seaLevel() - data.surfaceY()[i];
                int alpha = Math.min(217, 89 + depth * 5);
                float x0 = x - half, x1 = x + 1 - half;
                float z0 = z - half, z1 = z + 1 - half;
                quad(x0, surface, z0, x1, surface, z0, x1, surface, z1, x0, surface, z1,
                        data.waterColor()[i], SHADE_TOP, alpha);
            }
        }
    }

    private void addPlants(PreviewData data, float yScale, float centreY, float half) {
        for (PreviewData.Tree plant : data.trees()) {
            float x = plant.x() - half;
            float z = plant.z() - half;
            float base = (plant.baseY() + 1 - centreY) * yScale;

            if (plant.shape() == PreviewData.Shape.STALK) {
                // Chorus plants are tall thin stalks, not trees — a canopy would misrepresent them.
                float top = (plant.baseY() + 1 + plant.height() * 1.6f - centreY) * yScale;
                box(x + 0.40f, base, z + 0.40f, x + 0.60f, top, z + 0.60f, plant.leafColor());
                // A small bud at the tip, the one part that does flare out.
                float budBottom = (plant.baseY() + plant.height() * 1.6f - centreY) * yScale;
                box(x + 0.25f, budBottom, z + 0.25f, x + 0.75f, top, z + 0.75f, plant.leafColor());
                continue;
            }

            float trunkTop = (plant.baseY() + 1 + plant.height() - centreY) * yScale;
            box(x + 0.35f, base, z + 0.35f, x + 0.65f, trunkTop, z + 0.65f, TRUNK_COLOR);

            float canopyBottom = (plant.baseY() + plant.height() - 1 - centreY) * yScale;
            float canopyTop = (plant.baseY() + plant.height() + 1 - centreY) * yScale;
            box(x - 0.6f, canopyBottom, z - 0.6f, x + 1.6f, canopyTop, z + 1.6f, plant.leafColor());
        }
    }

    private void box(float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
        quad(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, colour, SHADE_TOP, 255);
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, colour, SHADE_Z, 255);
        quad(x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, colour, SHADE_X, 255);
        quad(x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, colour, SHADE_X, 255);
        quad(x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, colour, SHADE_Z, 255);
        quad(x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, colour, SHADE_Z, 255);
    }

    private void quad(float ax, float ay, float az, float bx, float by, float bz,
                      float cx, float cy, float cz, float dx, float dy, float dz,
                      int colour, float shade, int alpha) {
        if (count >= argb.length) {
            return;
        }
        int base = count * 12;
        xyz[base] = ax;      xyz[base + 1] = ay;  xyz[base + 2] = az;
        xyz[base + 3] = bx;  xyz[base + 4] = by;  xyz[base + 5] = bz;
        xyz[base + 6] = cx;  xyz[base + 7] = cy;  xyz[base + 8] = cz;
        xyz[base + 9] = dx;  xyz[base + 10] = dy; xyz[base + 11] = dz;

        int r = Math.min(255, (int) (((colour >> 16) & 0xFF) * shade));
        int g = Math.min(255, (int) (((colour >> 8) & 0xFF) * shade));
        int b = Math.min(255, (int) ((colour & 0xFF) * shade));
        argb[count] = (alpha << 24) | (r << 16) | (g << 8) | b;
        count++;
    }
}

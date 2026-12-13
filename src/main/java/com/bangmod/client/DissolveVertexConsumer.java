package com.bangmod.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Wraps the buffers a doomed mob draws into and changes its color and alpha. Depending on the mode it:
 *  - PLANE: keeps only one side of a cut plane (the mob is drawn once per half), with a ragged inked cut edge
 *    and a dark crimson accent just behind it
 *  - BAND: (huge mobs) erases a ragged oval band where Bang hit instead
 *  - NONE: leaves the shape alone
 * On top of any mode, darkness creeps out from the impact, and later a ragged edge eats the model away.
 * Most mob models use a cutout shader that throws away pixels with alpha under 0.1. Faces are split into
 * small tiles here so holes and cuts can open in the middle of big faces (like a zombie's torso).
 */
public class DissolveVertexConsumer implements VertexConsumer {

    private static final int MODE_NONE = 0, MODE_PLANE = 1, MODE_BAND = 2;

    /** Per-frame settings shared by every buffer of one mob. Positions are relative to the mob. */
    public static final class Params {
        final int mode;
        final float hx, hy, hz;                       // impact point
        final float px, py, pz, nx, ny, nz, side, halfGap; // cut plane (PLANE)
        final float chunkY, invRx, invRy;             // erased band (BAND)
        final float invMaxR;                          // 1 / size of the mob, so distances go 0..1
        final float spread;                           // how far the darkness has spread (0..1.3)
        final float darkMax;                          // how dark the creeping ink gets (0..1)
        final float front;                            // how far the dissolve edge has eaten
        final boolean dissolving;

        private Params(int mode, Vec3 impact, Vec3 p, Vec3 n, float side, float gap,
                       float chunkY, float rx, float ry, float maxR, float spread, float darkMax, float front, boolean dissolving) {
            this.mode = mode;
            this.hx = (float) impact.x;
            this.hy = (float) impact.y;
            this.hz = (float) impact.z;
            this.px = (float) p.x;
            this.py = (float) p.y;
            this.pz = (float) p.z;
            this.nx = (float) n.x;
            this.ny = (float) n.y;
            this.nz = (float) n.z;
            this.side = side;
            this.halfGap = gap * 0.5F;
            this.chunkY = chunkY;
            this.invRx = 1.0F / Math.max(0.05F, rx);
            this.invRy = 1.0F / Math.max(0.05F, ry);
            this.invMaxR = 1.0F / Math.max(0.1F, maxR);
            this.spread = spread;
            this.darkMax = darkMax;
            this.front = front;
            this.dissolving = dissolving;
        }

        /** Keep the half of the mob on `side` (+1 or -1) of the plane through p with normal n. */
        public static Params plane(Vec3 impact, Vec3 p, Vec3 n, float side, float gap,
                                   float maxR, float spread, float darkMax, float front, boolean dissolving) {
            return new Params(MODE_PLANE, impact, p, n, side, gap, 0, 1, 1, maxR, spread, darkMax, front, dissolving);
        }

        public static Params band(Vec3 impact, float chunkY, float rx, float ry,
                                  float maxR, float spread, float darkMax, float front, boolean dissolving) {
            return new Params(MODE_BAND, impact, Vec3.ZERO, new Vec3(0, 1, 0), 1, 0, chunkY, rx, ry, maxR, spread, darkMax, front, dissolving);
        }

        public static Params none(Vec3 impact, float maxR, float spread, float darkMax, float front, boolean dissolving) {
            return new Params(MODE_NONE, impact, Vec3.ZERO, new Vec3(0, 1, 0), 1, 0, 0, 1, 1, maxR, spread, darkMax, front, dissolving);
        }

        boolean needsTiling() {
            return mode != MODE_NONE || dissolving;
        }
    }

    private static final float TILE = 0.06F;   // tile size in blocks
    private static final int MAX_TILES = 12;   // per side of one face

    private final VertexConsumer delegate;
    private final Matrix4f toLocal;
    private final Params p;
    private final Vector3f tmp = new Vector3f();
    private final float[] mod = new float[4];   // r, g, b, a multipliers
    private float lx, ly, lz;
    private final float[] edgeColor = BloodPalette.edge();
    private final float[] accentColor = BloodPalette.cutAccent();

    // One face (4 corners) collected from the fast path before tiling
    private final float[][] q = new float[4][15]; // x y z  r g b a  u v  nx ny nz  lx ly lz
    private final int[] qOverlay = new int[4];
    private final int[] qLight = new int[4];
    private int qCount;
    private final float[] v = new float[15];

    public DissolveVertexConsumer(VertexConsumer delegate, Matrix4f toLocal, Params params) {
        this.delegate = delegate;
        this.toLocal = toLocal;
        this.p = params;
    }

    private void setPos(float x, float y, float z) {
        toLocal.transformPosition(tmp.set(x, y, z));
        lx = tmp.x;
        ly = tmp.y;
        lz = tmp.z;
    }

    /** Fills `mod` with color/alpha multipliers for local position (x, y, z). */
    private void computeMods(float x, float y, float z) {
        float n = noise(x, y, z);
        float alpha = 1.0F;
        float ink = 0.0F;      // 0..1 how much this vertex is inked black (cut edges, dissolve edge)
        float crimson = 0.0F;  // 0..1 dark crimson accent

        if (p.mode == MODE_PLANE) {
            float s = ((x - p.px) * p.nx + (y - p.py) * p.ny + (z - p.pz) * p.nz) * p.side;
            float vs = s - p.halfGap + n * 0.8F;                 // < 0 = on the removed side
            alpha = Mth.clamp(vs * 10.0F + 0.1F, 0.0F, 1.0F);
            ink = Mth.clamp(1.0F - vs * 5.0F, 0.0F, 1.0F);       // black right at the cut
            crimson = Mth.clamp(1.0F - Math.abs(vs - 0.28F) * 6.0F, 0.0F, 1.0F) * 0.8F;
        } else if (p.mode == MODE_BAND) {
            float cx = x * p.invRx, cy = (y - p.chunkY) * p.invRy, cz = z * p.invRx;
            float vc = Mth.sqrt(cx * cx + cy * cy + cz * cz) + n * 1.2F - 1.0F;   // < 0 = inside the band
            alpha = Mth.clamp(vc * 7.0F + 0.1F, 0.0F, 1.0F);
            ink = Mth.clamp(1.0F - Math.abs(vc) * 4.0F, 0.0F, 1.0F);
            crimson = Mth.clamp(1.0F - Math.abs(vc - 0.25F) * 6.0F, 0.0F, 1.0F) * 0.6F;
        }

        // Darkness creeping out from the impact
        float dx = x - p.hx, dy = y - p.hy, dz = z - p.hz;
        float d = Mth.sqrt(dx * dx + dy * dy + dz * dz) * p.invMaxR;
        float dark = Mth.clamp((p.spread - d - n * 0.5F) * 3.0F, 0.0F, 1.0F) * p.darkMax;

        // Final dissolve
        if (p.dissolving) {
            float vd = d + n - p.front;
            alpha = Math.min(alpha, Mth.clamp(vd * 6.0F + 0.1F, 0.0F, 1.0F));
            ink = Math.max(ink, Mth.clamp(1.0F - Math.abs(vd) * 6.0F, 0.0F, 1.0F));
        }

        float shade = 1.0F - dark * 0.92F;
        float r = shade + (accentColor[0] - shade) * crimson;
        float g = shade + (accentColor[1] - shade) * crimson;
        float b = shade + (accentColor[2] - shade) * crimson;
        r += (edgeColor[0] - r) * ink;                       // wet edge, like manga linework
        g += (edgeColor[1] - g) * ink;
        b += (edgeColor[2] - b) * ink;
        mod[0] = r;
        mod[1] = g;
        mod[2] = b;
        mod[3] = alpha;
    }

    private static float noise(float x, float y, float z) {
        return 0.09F * Mth.sin(x * 9.1F + y * 3.7F) * Mth.sin(y * 7.3F - z * 5.9F)
                + 0.06F * Mth.sin(z * 11.7F + x * 4.3F + y * 2.1F);
    }

    // ---- Fast path used by entity models: collect a face, then draw it as tiles ----
    @Override
    public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                       float texU, float texV, int overlayUV, int lightmapUV, float normalX, float normalY, float normalZ) {
        setPos(x, y, z);
        if (!p.needsTiling()) {
            computeMods(lx, ly, lz);
            delegate.vertex(x, y, z, red * mod[0], green * mod[1], blue * mod[2], alpha * mod[3],
                    texU, texV, overlayUV, lightmapUV, normalX, normalY, normalZ);
            return;
        }
        float[] c = q[qCount];
        c[0] = x; c[1] = y; c[2] = z;
        c[3] = red; c[4] = green; c[5] = blue; c[6] = alpha;
        c[7] = texU; c[8] = texV;
        c[9] = normalX; c[10] = normalY; c[11] = normalZ;
        c[12] = lx; c[13] = ly; c[14] = lz;
        qOverlay[qCount] = overlayUV;
        qLight[qCount] = lightmapUV;
        qCount++;
        if (qCount == 4) {
            emitFace();
            qCount = 0;
        }
    }

    private void emitFace() {
        int ns = tiles(q[0], q[1]);
        int nt = tiles(q[0], q[3]);
        for (int j = 0; j < nt; j++) {
            float t0 = j / (float) nt, t1 = (j + 1) / (float) nt;
            for (int i = 0; i < ns; i++) {
                float s0 = i / (float) ns, s1 = (i + 1) / (float) ns;
                emitCorner(s0, t0);
                emitCorner(s1, t0);
                emitCorner(s1, t1);
                emitCorner(s0, t1);
            }
        }
    }

    private static int tiles(float[] a, float[] b) {
        float dx = a[12] - b[12], dy = a[13] - b[13], dz = a[14] - b[14];
        int n = (int) Math.ceil(Mth.sqrt(dx * dx + dy * dy + dz * dz) / TILE);
        return Mth.clamp(n, 1, MAX_TILES);
    }

    /** Bilinear blend of the face's 4 corners at (s, t), then draw it. */
    private void emitCorner(float s, float t) {
        for (int k = 0; k < 15; k++) {
            float top = q[0][k] + (q[1][k] - q[0][k]) * s;
            float bottom = q[3][k] + (q[2][k] - q[3][k]) * s;
            v[k] = top + (bottom - top) * t;
        }
        computeMods(v[12], v[13], v[14]);
        delegate.vertex(v[0], v[1], v[2], v[3] * mod[0], v[4] * mod[1], v[5] * mod[2], v[6] * mod[3],
                v[7], v[8], qOverlay[0], qLight[0], v[9], v[10], v[11]);
    }

    // ---- Step-by-step path used by a few layers: per-vertex only ----
    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        setPos((float) x, (float) y, (float) z);
        delegate.vertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        computeMods(lx, ly, lz);
        delegate.color((int) (red * mod[0]), (int) (green * mod[1]), (int) (blue * mod[2]), (int) (alpha * mod[3]));
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        delegate.uv(u, v);
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {
        delegate.overlayCoords(u, v);
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {
        delegate.uv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        delegate.normal(x, y, z);
        return this;
    }

    @Override
    public void endVertex() {
        delegate.endVertex();
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha) {
        delegate.defaultColor(red, green, blue, alpha);
    }

    @Override
    public void unsetDefaultColor() {
        delegate.unsetDefaultColor();
    }
}

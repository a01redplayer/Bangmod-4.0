package com.bangmod.impact;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The crater: a slightly ragged oval standing on the wall, deepest in the middle (a bowl).
 * Built only from the BangImpact, so the server (removing blocks) and every client (cracks, ink on the wall)
 * get exactly the same shape.
 */
public final class CraterShape {

    private final BlockPos center;
    private final Direction face;
    private final float rx, ry, depth;
    private final long seed;
    private final int[] u, v, n;
    private final double ph1, ph2, ph3; // phases of the rim's lobes, from the seed

    private CraterShape(BlockPos center, Direction face, float rx, float ry, float depth, long seed) {
        this.center = center;
        this.face = face;
        this.rx = rx;
        this.ry = ry;
        this.depth = depth;
        this.seed = seed;
        this.ph1 = (seed & 0xFFL) * 0.0245;
        this.ph2 = ((seed >> 8) & 0xFFL) * 0.0245;
        this.ph3 = ((seed >> 16) & 0xFFL) * 0.0245;
        this.n = new int[]{face.getStepX(), face.getStepY(), face.getStepZ()};
        switch (face.getAxis()) {
            case X -> { u = new int[]{0, 0, 1}; v = new int[]{0, 1, 0}; }
            case Z -> { u = new int[]{1, 0, 0}; v = new int[]{0, 1, 0}; }
            default -> { u = new int[]{1, 0, 0}; v = new int[]{0, 0, 1}; }
        }
    }

    public static CraterShape of(BlockPos center, Direction face, float rx, float ry, float depth, long seed) {
        return new CraterShape(center, face, rx, ry, depth, seed);
    }

    public static CraterShape of(BangImpact impact) {
        return new CraterShape(impact.wallPos(), impact.wallFace(), impact.craterRx(), impact.craterRy(),
                impact.craterDepth(), impact.seed());
    }

    public BlockPos center() {
        return center;
    }

    public Direction face() {
        return face;
    }

    /** Unit vector across the wall. */
    public Vec3 uAxis() {
        return new Vec3(u[0], u[1], u[2]);
    }

    /** Unit vector up the wall (the crater is taller along this one). */
    public Vec3 vAxis() {
        return new Vec3(v[0], v[1], v[2]);
    }

    /** Outward normal of the wall face. */
    public Vec3 normal() {
        return new Vec3(n[0], n[1], n[2]);
    }

    /** Layers removed at the very middle. */
    public int centerDepth() {
        return depthAt(0, 0);
    }

    /** Position on the wall's surface layer at crater coordinates (a across, b up). */
    public BlockPos surface(int a, int b) {
        return center.offset(u[0] * a + v[0] * b, u[1] * a + v[1] * b, u[2] * a + v[2] * b);
    }

    private BlockPos at(int a, int b, int layer) {
        return surface(a, b).offset(-n[0] * layer, -n[1] * layer, -n[2] * layer);
    }

    /** Distance from the middle, where 1.0 is the edge (before the ragged noise). */
    private double baseRadius(int a, int b) {
        double ea = a / (rx + 0.5), eb = b / (ry + 0.5);
        return Math.sqrt(ea * ea + eb * eb);
    }

    /** How far the rim wanders in or out at this spot: big lobes plus per-block jaggedness (a shattered edge). */
    private double rimWander(int a, int b) {
        double ang = Math.atan2(b / (ry + 0.5), a / (rx + 0.5));
        double lobes = 0.07 * Math.sin(5 * ang + ph1) + 0.05 * Math.sin(9 * ang + ph2) + 0.03 * Math.sin(14 * ang + ph3);
        return lobes + 0.2 * noise(a, b, 1);
    }

    private int depthAt(int a, int b) {
        double e = baseRadius(a, b) + rimWander(a, b);
        if (e >= 1.0) return 0;
        // A funnel: steep near the rim, deepest in the middle
        int k = (int) Math.round(depth * Math.pow(1.0 - e, 0.75) + 0.3);
        return Math.max(1, Math.min(k, (int) Math.ceil(depth) + 1));
    }

    /** Every block the crater removes (surface layer first, then deeper). */
    public List<BlockPos> blocks() {
        List<BlockPos> out = new ArrayList<>();
        int range = (int) Math.ceil(Math.max(rx, ry)) + 1;
        for (int a = -range; a <= range; a++) {
            for (int b = -range; b <= range; b++) {
                int k = depthAt(a, b);
                for (int layer = 0; layer < k; layer++) {
                    out.add(at(a, b, layer));
                }
            }
        }
        return out;
    }

    /**
     * Blocks just outside the crater that should look cracked, with how cracked (1-9):
     * a ring of cracks around the rim, plus long streaks running outward from it.
     */
    public Map<BlockPos, Integer> crackStages() {
        Map<BlockPos, Integer> out = new HashMap<>();
        int range = (int) Math.ceil(Math.max(rx, ry)) + 5;

        // A wide halo of cracks around the rim, thinning out with distance (like cracked glass)
        for (int a = -range; a <= range; a++) {
            for (int b = -range; b <= range; b++) {
                if (depthAt(a, b) != 0) continue;
                double e = baseRadius(a, b);
                if (e < 1.7) {
                    out.merge(surface(a, b), Math.max(3, 8 - (int) ((e - 1.0) * 8.0)), Math::max);
                }
            }
        }

        // Long cracks running outward from the rim
        Random rnd = new Random(seed ^ 0x1234ABCDL);
        int streaks = 12;
        for (int i = 0; i < streaks; i++) {
            double angle = (i + rnd.nextDouble() * 0.8) / streaks * Math.PI * 2.0;
            double length = 3.0 + rnd.nextDouble() * 4.0;
            double cos = Math.cos(angle), sin = Math.sin(angle);
            double rimA = (rx + 0.5) * cos, rimB = (ry + 0.5) * sin;
            for (double s = 0.0; s <= length; s += 0.5) {
                int a = (int) Math.round(rimA + cos * s);
                int b = (int) Math.round(rimB + sin * s);
                if (depthAt(a, b) != 0) continue;
                out.merge(surface(a, b), Math.max(2, 7 - (int) s), Math::max);
            }
        }
        return out;
    }

    /** Deterministic pseudo-random value in -1..1 for a block column. */
    private double noise(int a, int b, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L + a * 0xBF58476D1CE4E5B9L + b * 0x94D049BB133111EBL + salt * 0x2545F4914F6CDD1DL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 32;
        return ((h & 0xFFFFFFL) / (double) 0xFFFFFFL) * 2.0 - 1.0;
    }
}

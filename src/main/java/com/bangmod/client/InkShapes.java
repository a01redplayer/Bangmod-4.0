package com.bangmod.client;

import java.util.Random;

/**
 * Plain-Java generators for the manga-style ink shapes used by Bang:
 *  - burst(): a splatter with a ragged core, tapering spikes, thin streaks and flung droplets
 *  - craterRing(): the shattered rim and long radial streaks/cracks drawn on a wall around a crater
 *  - capBlob(): the solid black cut face of a separated target, with drips
 * Each returns an ink layer (how much black) plus a crimson layer (which ink should carry a dark crimson accent).
 * No Minecraft code here, so the shapes can be previewed outside the game.
 */
public final class InkShapes {

    private InkShapes() {}

    /** ink: 0..1 coverage. crimson: 0..1, where the ink should be dark crimson instead of black. */
    public record Layers(float[][] ink, float[][] crimson) {}

    private record Spike(double angle, double length, double width, double wobble, boolean crimsonTip) {}
    private record Drop(double x, double y, double radial, double side, double angle, boolean crimson) {}
    private record Zig(double angle, double r0, double r1, double phase, boolean crimson) {}

    @FunctionalInterface
    private interface Painter {
        /** Returns 0 = nothing, 1 = black ink, 2 = crimson ink, 3 = light ink (thin crack). */
        int paint(double x, double y);
    }

    // ---------------------------------------------------------------- burst

    public static Layers burst(int size, long seed) {
        Random rnd = new Random(seed);

        Spike[] spikes = new Spike[20];
        for (int i = 0; i < spikes.length; i++) {
            double angle = (i + rnd.nextDouble() * 0.8) / spikes.length * Math.PI * 2.0;
            double len = 0.3 + Math.pow(rnd.nextDouble(), 0.6) * 0.68;
            double width = 0.018 + Math.pow(rnd.nextDouble(), 1.5) * 0.06;
            spikes[i] = new Spike(angle, len, width, rnd.nextDouble() * Math.PI * 2.0, rnd.nextDouble() < 0.3);
        }
        Spike[] streaks = new Spike[22];
        for (int i = 0; i < streaks.length; i++) {
            streaks[i] = new Spike(rnd.nextDouble() * Math.PI * 2.0, 0.45 + rnd.nextDouble() * 0.52,
                    0.005 + rnd.nextDouble() * 0.007, rnd.nextDouble() * Math.PI * 2.0, rnd.nextDouble() < 0.35);
        }
        Drop[] drops = makeDrops(rnd, spikes, 70, 0.35, 0.6, 0.04, 0.028, 0.3);
        double[] cw = {rnd.nextDouble() * 6.28, rnd.nextDouble() * 6.28, rnd.nextDouble() * 6.28};

        Painter painter = (x, y) -> {
            double r = Math.sqrt(x * x + y * y);
            if (r > 1.0) return 0;
            double t = Math.atan2(y, x);
            double core = 0.12 * (1.0 + 0.22 * Math.sin(3 * t + cw[0]) + 0.14 * Math.sin(7 * t + cw[1]) + 0.08 * Math.sin(13 * t + cw[2]));
            if (r < core) return 1;
            for (Spike s : spikes) {
                int hit = spikeHit(x, y, s, 1.15, 0.05);
                if (hit > 0) return s.crimsonTip && hit == 2 ? 2 : 1;
            }
            for (Spike s : streaks) {
                if (spikeHit(x, y, s, 0.2, 0.05) > 0) return s.crimsonTip ? 2 : 1;
            }
            for (Drop d : drops) {
                if (dropHit(x, y, d)) return d.crimson ? 2 : 1;
            }
            return 0;
        };
        return render(size, painter);
    }

    // ---------------------------------------------------------------- wall crater ring

    /** Fraction of the half-size where the crater's edge sits (inside this the wall decal is empty). */
    public static final double RING_INNER = 0.38;

    public static Layers craterRing(int size, long seed) {
        Random rnd = new Random(seed ^ 0x5DEECE66DL);

        Spike[] streaks = new Spike[30];
        double clump = rnd.nextDouble() * 6.28;
        for (int i = 0; i < streaks.length; i++) {
            double angle = (i + rnd.nextDouble() * 0.7) / streaks.length * Math.PI * 2.0;
            angle += 0.55 * Math.sin(2.0 * angle + clump);           // bunch them up, not evenly spaced
            double len = RING_INNER + 0.10 + Math.pow(rnd.nextDouble(), 1.7) * (0.99 - RING_INNER - 0.10);
            streaks[i] = new Spike(angle, len, 0.02 + rnd.nextDouble() * 0.05, rnd.nextDouble() * 6.28, rnd.nextDouble() < 0.3);
        }
        Zig[] cracks = new Zig[30];
        for (int i = 0; i < cracks.length; i++) {
            cracks[i] = new Zig(rnd.nextDouble() * Math.PI * 2.0, RING_INNER + 0.01, RING_INNER + 0.18 + rnd.nextDouble() * 0.44,
                    rnd.nextDouble() * 6.28, rnd.nextDouble() < 0.2);
        }
        Drop[] drops = new Drop[40];
        for (int i = 0; i < drops.length; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0;
            double r = RING_INNER + 0.08 + rnd.nextDouble() * (0.98 - RING_INNER - 0.08);
            double s = (0.03 - (r - RING_INNER) * 0.03) * (0.4 + rnd.nextDouble() * 0.6);
            drops[i] = new Drop(Math.cos(a) * r, Math.sin(a) * r, Math.max(0.006, s * 1.7), Math.max(0.006, s), a, rnd.nextDouble() < 0.3);
        }
        double[] rim = {rnd.nextDouble() * 6.28, rnd.nextDouble() * 6.28, rnd.nextDouble() * 6.28};
        // Concentric cracks joining the radial ones, like cracked glass: straight-ish chords between random knots
        final int knots = 14;
        double[][] web = new double[5][knots + 1];
        double[] webGap = new double[5];
        for (int i = 0; i < web.length; i++) {
            double base = RING_INNER + 0.08 + i * 0.105;
            for (int k = 0; k < knots; k++) web[i][k] = base + (rnd.nextDouble() - 0.5) * 0.045;
            web[i][knots] = web[i][0];
            webGap[i] = rnd.nextDouble() * 6.28;
        }

        Painter painter = (x, y) -> {
            double r = Math.sqrt(x * x + y * y);
            if (r > 1.0 || r < RING_INNER - 0.005) return 0;
            double t = Math.atan2(y, x);
            // Shattered rim: a dark band with a jagged outer edge
            double band = 0.03 + 0.05 * Math.max(0.0, Math.sin(9 * t + rim[0]) * Math.sin(5 * t + rim[1]) + 0.3 * Math.sin(17 * t + rim[2]));
            if (r < RING_INNER + band) return 1;
            for (Spike s : streaks) {
                int hit = spikeHit(x, y, s, 0.9, RING_INNER);
                if (hit > 0) return s.crimsonTip && hit == 2 ? 2 : 1;
            }
            for (Zig z : cracks) {
                if (zigHit(x, y, z)) return z.crimson ? 2 : 3;
            }
            for (int wi = 0; wi < web.length; wi++) {
                double pos = (t + Math.PI) / (2.0 * Math.PI) * knots;
                int k0 = Math.min(knots - 1, (int) Math.floor(pos));
                double f = pos - k0;
                double ringR = web[wi][k0] + (web[wi][k0 + 1] - web[wi][k0]) * f;
                boolean present = Math.sin(3 * t + webGap[wi]) > -0.3; // arcs come and go, they are not full rings
                if (present && Math.abs(r - ringR) < 0.0042) return 3;
            }
            for (Drop d : drops) {
                if (dropHit(x, y, d)) return d.crimson ? 2 : 1;
            }
            return 0;
        };
        return render(size, painter);
    }

    // ---------------------------------------------------------------- cut face

    /** Solid, ragged black disc with short spikes and drips, for the cut face of a separated target. */
    public static Layers capBlob(int size, long seed) {
        Random rnd = new Random(seed ^ 0xBB67AE85L);
        double[] w = {rnd.nextDouble() * 6.28, rnd.nextDouble() * 6.28, rnd.nextDouble() * 6.28};

        Spike[] spikes = new Spike[18];
        for (int i = 0; i < spikes.length; i++) {
            double angle = (i + rnd.nextDouble() * 0.8) / spikes.length * Math.PI * 2.0;
            spikes[i] = new Spike(angle, 0.62 + rnd.nextDouble() * 0.35, 0.025 + rnd.nextDouble() * 0.05,
                    rnd.nextDouble() * 6.28, rnd.nextDouble() < 0.3);
        }
        Drop[] drops = makeDrops(rnd, spikes, 30, 0.6, 0.35, 0.035, 0.02, 0.3);

        Painter painter = (x, y) -> {
            double r = Math.sqrt(x * x + y * y);
            if (r > 1.0) return 0;
            double t = Math.atan2(y, x);
            double edge = 0.55 * (1.0 + 0.10 * Math.sin(4 * t + w[0]) + 0.07 * Math.sin(9 * t + w[1]) + 0.04 * Math.sin(15 * t + w[2]));
            if (r < edge) {
                // A thin crimson wet edge just inside the rim
                return r > edge - 0.05 && Math.sin(6 * t + w[0]) > 0.35 ? 2 : 1;
            }
            for (Spike s : spikes) {
                int hit = spikeHit(x, y, s, 1.0, 0.4);
                if (hit > 0) return s.crimsonTip && hit == 2 ? 2 : 1;
            }
            for (Drop d : drops) {
                if (dropHit(x, y, d)) return d.crimson ? 2 : 1;
            }
            return 0;
        };
        return render(size, painter);
    }

    // ---------------------------------------------------------------- helpers

    private static Drop[] makeDrops(Random rnd, Spike[] near, int count, double rMin, double rSpan,
                                    double sBase, double sFall, double crimsonChance) {
        Drop[] drops = new Drop[count];
        for (int i = 0; i < count; i++) {
            Spike s = near[rnd.nextInt(near.length)];
            double angle = s.angle + (rnd.nextDouble() - 0.5) * 0.35;
            double r = rMin + rnd.nextDouble() * rSpan;
            double size = Math.max(0.006, (sBase - r * sFall) * (0.35 + rnd.nextDouble() * 0.65));
            drops[i] = new Drop(Math.cos(angle) * r, Math.sin(angle) * r, size * 1.8, size, angle, rnd.nextDouble() < crimsonChance);
        }
        return drops;
    }

    private static Layers render(int size, Painter painter) {
        float[][] ink = new float[size][size];
        float[][] crimson = new float[size][size];
        int ss = 3; // 3x3 supersampling for smooth edges
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                float black = 0, red = 0, light = 0;
                for (int sy = 0; sy < ss; sy++) {
                    for (int sx = 0; sx < ss; sx++) {
                        double x = (px + (sx + 0.5) / ss) / size * 2.0 - 1.0;
                        double y = (py + (sy + 0.5) / ss) / size * 2.0 - 1.0;
                        int hit = painter.paint(x, y);
                        if (hit == 1) black++;
                        else if (hit == 2) red++;
                        else if (hit == 3) light++;
                    }
                }
                float n = ss * ss;
                ink[py][px] = (black + red + light * 0.75F) / n;
                crimson[py][px] = (black + red) > 0 ? red / (black + red) : 0.0F;
            }
        }
        return new Layers(ink, crimson);
    }

    /** Returns 0 = miss, 1 = body of the spike, 2 = the outer part (tip). */
    private static int spikeHit(double x, double y, Spike s, double taperPower, double start) {
        double c = Math.cos(s.angle), sn = Math.sin(s.angle);
        double along = x * c + y * sn;
        if (along <= start || along >= s.length) return 0;
        double side = -x * sn + y * c;
        side += 0.012 * Math.sin(along * 14.0 + s.wobble);
        double k = (along - start) / (s.length - start);
        double half = s.width * Math.pow(1.0 - k, taperPower) * (0.55 + 0.45 * Math.min(1.0, (along - start) / 0.25));
        if (Math.abs(side) >= half) return 0;
        return k > 0.6 ? 2 : 1;
    }

    private static boolean dropHit(double x, double y, Drop d) {
        double dx = x - d.x, dy = y - d.y;
        double c = Math.cos(d.angle), sn = Math.sin(d.angle);
        double along = dx * c + dy * sn, side = -dx * sn + dy * c;
        double e = (along * along) / (d.radial * d.radial) + (side * side) / (d.side * d.side);
        return e < 1.0;
    }

    /** A thin zig-zag crack line going outward. */
    private static boolean zigHit(double x, double y, Zig z) {
        double c = Math.cos(z.angle), sn = Math.sin(z.angle);
        double along = x * c + y * sn;
        if (along <= z.r0 || along >= z.r1) return false;
        double side = -x * sn + y * c;
        double zig = 0.008 * Math.sin(along * 26.0 + z.phase) + 0.004 * Math.sin(along * 71.0 + z.phase * 2.0);
        double thin = 0.0065 * (1.0 - (along - z.r0) / (z.r1 - z.r0) * 0.6);
        return Math.abs(side - zig) < thin;
    }
}

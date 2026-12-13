package com.bangmod.client;

import com.bangmod.config.BangConfig;

/**
 * The colours of Bang's splashes, in one place. In the manga the black ink is blood, so by default it is dark
 * blood red with brighter red droplets; set redBlood=false in the config for black ink with red accents.
 * (Read once, so changing the config needs a game restart.)
 */
public final class BloodPalette {

    private static Boolean red;

    private BloodPalette() {}

    public static boolean red() {
        if (red == null) {
            red = BangConfig.RED_BLOOD.get();
        }
        return red;
    }

    /** Main colour of splashes and streaks. */
    public static float[] main() {
        return red() ? new float[]{0.30F, 0.010F, 0.030F} : new float[]{0.03F, 0.030F, 0.035F};
    }

    /** Accent colour for droplets and streak tips. */
    public static float[] accent() {
        return red() ? new float[]{0.62F, 0.040F, 0.060F} : new float[]{0.30F, 0.015F, 0.035F};
    }

    /** Colour of the wet edge right at a cut or dissolve edge on a mob (multiplies the mob's colours). */
    public static float[] edge() {
        return red() ? new float[]{0.22F, 0.010F, 0.025F} : new float[]{0.04F, 0.040F, 0.040F};
    }

    /** Colour of the band just behind a cut edge. */
    public static float[] cutAccent() {
        return red() ? new float[]{0.60F, 0.050F, 0.070F} : new float[]{0.34F, 0.030F, 0.050F};
    }
}

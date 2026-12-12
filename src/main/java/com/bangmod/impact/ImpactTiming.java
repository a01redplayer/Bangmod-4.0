package com.bangmod.impact;

/**
 * Timing shared by every effect, so sound, separation, ink, cracks and decals all agree.
 * Time zero is the tick Bang is released (BangImpact.gameTime).
 */
public final class ImpactTiming {
    /** The Bang sound plays at release (time 0). */
    public static final int SOUND_AT = 0;
    /** Ticks for the cut halves to finish moving apart. */
    public static final int SEPARATION_TICKS = 5;
    /** The ink burst holds at full strength until here, then fades out by BURST_END. */
    public static final int BURST_HOLD = 12;
    public static final int BURST_END = 26;
    /** Wall cracks stay at full strength this long, then lose one stage every CRACK_FADE_STEP ticks. */
    public static final int CRACK_HOLD = 50;
    public static final int CRACK_FADE_STEP = 4;
    /** Ink marks on the wall last a minute, then fade over five seconds. */
    public static final int DECAL_LIFE = 1200;
    public static final int DECAL_FADE = 100;

    private ImpactTiming() {}
}

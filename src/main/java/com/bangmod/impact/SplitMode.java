package com.bangmod.impact;

/** How a hit mob is drawn after Bang. */
public enum SplitMode {
    /** Not split (tiny mobs): just the ink and the slow dissolve. */
    NONE,
    /** Cut in two along a plane; the two halves are displaced. */
    SPLIT,
    /** Fallback for huge mobs: a ragged band is erased instead of cutting them in two. */
    BAND
}

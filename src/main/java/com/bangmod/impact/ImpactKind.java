package com.bangmod.impact;

/** What a Bang activation ended up hitting. */
public enum ImpactKind {
    /** Nothing in range. The sound still plays. */
    MISS,
    /** A wall or floor. */
    WALL,
    /** A mob that is consumed over time. */
    MOB,
    /** Something else alive (a player, an armor stand): instant crush. */
    ENTITY
}

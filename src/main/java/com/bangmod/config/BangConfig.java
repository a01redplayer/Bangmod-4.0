package com.bangmod.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Settings file: config/bangmod-common.toml (created the first time the game runs with the mod). */
public final class BangConfig {

    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue TERRAIN_DESTRUCTION;
    public static final ForgeConfigSpec.DoubleValue CRATER_RADIUS;
    public static final ForgeConfigSpec.DoubleValue CRATER_DEPTH;
    public static final ForgeConfigSpec.IntValue MAX_BLOCKS;
    public static final ForgeConfigSpec.DoubleValue MAX_HARDNESS;
    public static final ForgeConfigSpec.DoubleValue BLOCK_DROP_CHANCE;
    public static final ForgeConfigSpec.BooleanValue RESPECT_MOB_GRIEFING;
    public static final ForgeConfigSpec.IntValue WALL_REACH;
    public static final ForgeConfigSpec.BooleanValue RED_BLOOD;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("terrain");
        TERRAIN_DESTRUCTION = b
                .comment("If false, Bang never removes blocks (only cracks and ink are shown).")
                .define("terrainDestruction", true);
        CRATER_RADIUS = b
                .comment("Horizontal radius of the crater in blocks. It is about 1.5 times taller than wide, like the oval in the manga.")
                .defineInRange("craterRadius", 2.4, 0.5, 6.0);
        CRATER_DEPTH = b
                .comment("How many blocks deep the crater goes at its centre.")
                .defineInRange("craterDepth", 3.0, 1.0, 8.0);
        MAX_BLOCKS = b
                .comment("Hard cap on blocks removed by one Bang.")
                .defineInRange("maxBlocks", 160, 1, 1000);
        MAX_HARDNESS = b
                .comment("Blocks harder than this are left alone (stone is 1.5, obsidian is 50, bedrock can never be broken).")
                .defineInRange("maxBlockHardness", 25.0, 0.0, 100.0);
        BLOCK_DROP_CHANCE = b
                .comment("Chance (0 to 1) that each removed block drops its item. 0 = no drops at all.")
                .defineInRange("blockDropChance", 0.0, 0.0, 1.0);
        RESPECT_MOB_GRIEFING = b
                .comment("If true, the mobGriefing game rule also controls whether Bang can break blocks.")
                .define("respectMobGriefingRule", false);
        WALL_REACH = b
                .comment("How far behind a target (in blocks) Bang still reaches a wall.")
                .defineInRange("wallReach", 8, 1, 32);
        b.pop();
        b.push("visuals");
        RED_BLOOD = b
                .comment("true = the splashes are dark blood red (the manga's black ink is blood). false = black ink with red accents. Needs a game restart.")
                .define("redBlood", true);
        b.pop();
        SPEC = b.build();
    }

    private BangConfig() {}
}

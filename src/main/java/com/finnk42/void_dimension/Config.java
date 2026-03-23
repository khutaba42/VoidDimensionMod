package com.finnk42.void_dimension;

import net.neoforged.neoforge.common.ModConfigSpec;

// This tells NeoForge to automatically watch this class for config changes
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // 1. Define your settings
    public static final ModConfigSpec.IntValue MONOLITH_LIGHT_LEVEL;
    public static final ModConfigSpec.DoubleValue MONOLITH_STRENGTH;
    public static final ModConfigSpec.BooleanValue ENABLE_TELEPORTER_GLOW;

    static {
        BUILDER.push("Monolith Settings"); // Creates a [Monolith Settings] section in the file

        MONOLITH_LIGHT_LEVEL = BUILDER
                .comment("How bright the monolith is when active (0-15)")
                .defineInRange("lightLevel", 15, 0, 15);

        MONOLITH_STRENGTH = BUILDER
                .comment("The mining hardness of the monolith")
                .defineInRange("hardness", 5.0, 0.1, 100.0);

        BUILDER.pop(); // Close the section

        BUILDER.push("Teleporter Settings");
        
        ENABLE_TELEPORTER_GLOW = BUILDER
                .comment("Whether the teleporter should glow when active")
                .define("enableGlow", true);

        BUILDER.pop();
    }

    // The actual "Spec" object NeoForge uses to build the file
    static final ModConfigSpec SPEC = BUILDER.build();
}
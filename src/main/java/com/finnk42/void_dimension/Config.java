package com.finnk42.void_dimension;

import net.neoforged.neoforge.common.ModConfigSpec;

// This tells NeoForge to automatically watch this class for config changes
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // ── Monolith Settings ──
    public static final ModConfigSpec.IntValue MONOLITH_LIGHT_LEVEL;
    public static final ModConfigSpec.DoubleValue MONOLITH_STRENGTH;
    public static final ModConfigSpec.BooleanValue MONOLITH_PARTICLES_ENABLED;
    public static final ModConfigSpec.IntValue MONOLITH_MAX_AUGMENT_LEVEL;
    public static final ModConfigSpec.IntValue MONOLITH_BASE_CHUNK_RADIUS;

    // ── Teleporter Settings ──
    public static final ModConfigSpec.BooleanValue ENABLE_TELEPORTER_GLOW;
    public static final ModConfigSpec.IntValue MULTIPLAYER_SPAWN_OFFSET;
    public static final ModConfigSpec.IntValue MULTIPLAYER_PLAYER_THRESHOLD;

    // ── Levitator Settings ──
    public static final ModConfigSpec.IntValue LEVITATOR_BASE_RANGE;
    public static final ModConfigSpec.IntValue LEVITATOR_RANGE_PER_LEVEL;
    public static final ModConfigSpec.IntValue LEVITATOR_MAX_AUGMENT_LEVEL;
    public static final ModConfigSpec.IntValue LEVITATOR_VERTICAL_RANGE;
    public static final ModConfigSpec.DoubleValue LEVITATOR_LIFT_STRENGTH;
    public static final ModConfigSpec.BooleanValue LEVITATOR_PARTICLES_ENABLED;

    static {
        // ── Monolith ──
        BUILDER.push("Monolith Settings");

        MONOLITH_LIGHT_LEVEL = BUILDER
                .comment("How bright the monolith is when active (0-15)")
                .defineInRange("lightLevel", 15, 0, 15);

        MONOLITH_STRENGTH = BUILDER
                .comment("The mining hardness of the monolith")
                .defineInRange("hardness", 5.0, 0.1, 100.0);

        MONOLITH_PARTICLES_ENABLED = BUILDER
                .comment("Whether the monolith should emit ambient particles when active")
                .define("particlesEnabled", true);

        MONOLITH_MAX_AUGMENT_LEVEL = BUILDER
                .comment("Maximum augmentation level for the monolith (each level adds a ring of forced chunks)")
                .defineInRange("maxAugmentLevel", 3, 1, 5);

        MONOLITH_BASE_CHUNK_RADIUS = BUILDER
                .comment("Base chunk radius forced when not augmented (0 = just the chunk it is in)")
                .defineInRange("baseChunkRadius", 0, 0, 2);

        BUILDER.pop();

        // ── Teleporter ──
        BUILDER.push("Teleporter Settings");

        ENABLE_TELEPORTER_GLOW = BUILDER
                .comment("Whether the teleporter item should glow like an enchanted item")
                .define("enableGlow", true);

        MULTIPLAYER_SPAWN_OFFSET = BUILDER
                .comment("How far apart (in blocks) each player's void spawn is on a multiplayer server")
                .defineInRange("multiplayerSpawnOffset", 1000, 100, 10000);

        MULTIPLAYER_PLAYER_THRESHOLD = BUILDER
                .comment("Minimum number of online players before per-player spawn offsets activate (1 = always, 2+ = only in multiplayer)")
                .defineInRange("multiplayerPlayerThreshold", 2, 1, 100);

        BUILDER.pop();

        // ── Levitator ──
        BUILDER.push("Levitator Settings");

        LEVITATOR_BASE_RANGE = BUILDER
                .comment("Horizontal radius (in blocks) of the anti-gravity field at augment level 0")
                .defineInRange("baseRange", 8, 1, 32);

        LEVITATOR_RANGE_PER_LEVEL = BUILDER
                .comment("Additional horizontal radius per augmentation level")
                .defineInRange("rangePerLevel", 4, 1, 16);

        LEVITATOR_MAX_AUGMENT_LEVEL = BUILDER
                .comment("Maximum augmentation level for the levitator")
                .defineInRange("maxAugmentLevel", 4, 1, 8);

        LEVITATOR_VERTICAL_RANGE = BUILDER
                .comment("How many blocks above (and below) the levitator the anti-gravity field extends")
                .defineInRange("verticalRange", 32, 4, 128);

        LEVITATOR_LIFT_STRENGTH = BUILDER
                .comment("Upward velocity applied to entities each tick (0.05 = gentle float, 0.15 = strong lift)")
                .defineInRange("liftStrength", 0.08, 0.01, 0.5);

        LEVITATOR_PARTICLES_ENABLED = BUILDER
                .comment("Whether the levitator should emit ambient particles when active")
                .define("particlesEnabled", true);

        BUILDER.pop();
    }

    // The actual "Spec" object NeoForge uses to build the file
    static final ModConfigSpec SPEC = BUILDER.build();
}

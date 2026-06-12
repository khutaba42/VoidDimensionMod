package com.finnk42.void_dimension;

import net.neoforged.neoforge.common.ModConfigSpec;

// This tells NeoForge to automatically watch this class for config changes.
// Every entry carries a .translation() key so NeoForge's built-in config
// screen (Mods -> Void Dimension -> Config) shows proper names/tooltips —
// the labels live in assets/void_dimension/lang/en_us.json.
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final String LANG = "void_dimension.configgui.";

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
    public static final ModConfigSpec.BooleanValue LEVITATOR_PARTICLES_ENABLED;
    public static final ModConfigSpec.BooleanValue LEVITATOR_CORE_GLOW_ENABLED;
    public static final ModConfigSpec.IntValue LEVITATOR_PARTICLE_DENSITY;
    public static final ModConfigSpec.IntValue LEVITATOR_CHARGE_TICKS;
    public static final ModConfigSpec.DoubleValue LEVITATOR_LAUNCH_POWER;
    public static final ModConfigSpec.BooleanValue LEVITATOR_LAUNCH_SAFETY;
    public static final ModConfigSpec.BooleanValue LEVITATOR_SHOW_BOUNDARY;
    public static final ModConfigSpec.BooleanValue LEVITATOR_RESCUE_ENABLED;
    public static final ModConfigSpec.IntValue LEVITATOR_RESCUE_DEPTH;

    static {
        // ── Monolith ──
        BUILDER.translation(LANG + "section.monolith").push("Monolith Settings");

        MONOLITH_LIGHT_LEVEL = BUILDER
                .comment("How bright the monolith is when active (0-15)")
                .translation(LANG + "monolithLightLevel")
                .defineInRange("lightLevel", 15, 0, 15);

        MONOLITH_STRENGTH = BUILDER
                .comment("The mining hardness of the monolith")
                .translation(LANG + "monolithHardness")
                .defineInRange("hardness", 5.0, 0.1, 100.0);

        MONOLITH_PARTICLES_ENABLED = BUILDER
                .comment("Whether the monolith should emit ambient particles when active")
                .translation(LANG + "monolithParticles")
                .define("particlesEnabled", true);

        MONOLITH_MAX_AUGMENT_LEVEL = BUILDER
                .comment("Maximum augmentation level for the monolith (each level adds a ring of forced chunks)")
                .translation(LANG + "monolithMaxAugment")
                .defineInRange("maxAugmentLevel", 3, 1, 5);

        MONOLITH_BASE_CHUNK_RADIUS = BUILDER
                .comment("Base chunk radius forced when not augmented (0 = just the chunk it is in)")
                .translation(LANG + "monolithChunkRadius")
                .defineInRange("baseChunkRadius", 0, 0, 2);

        BUILDER.pop();

        // ── Teleporter ──
        BUILDER.translation(LANG + "section.teleporter").push("Teleporter Settings");

        ENABLE_TELEPORTER_GLOW = BUILDER
                .comment("Whether the teleporter item should glow like an enchanted item")
                .translation(LANG + "teleporterGlow")
                .define("enableGlow", true);

        MULTIPLAYER_SPAWN_OFFSET = BUILDER
                .comment("How far apart (in blocks) each player's void spawn is on a multiplayer server")
                .translation(LANG + "teleporterSpawnOffset")
                .defineInRange("multiplayerSpawnOffset", 1000, 100, 10000);

        MULTIPLAYER_PLAYER_THRESHOLD = BUILDER
                .comment("Minimum number of online players before per-player spawn offsets activate (1 = always, 2+ = only in multiplayer)")
                .translation(LANG + "teleporterPlayerThreshold")
                .defineInRange("multiplayerPlayerThreshold", 2, 1, 100);

        BUILDER.pop();

        // ── Levitator ──
        BUILDER.translation(LANG + "section.levitator").push("Levitator Settings");

        LEVITATOR_PARTICLES_ENABLED = BUILDER
                .comment("Whether the levitator should emit ambient particles when active")
                .translation(LANG + "levitatorParticles")
                .define("particlesEnabled", true);

        LEVITATOR_CORE_GLOW_ENABLED = BUILDER
                .comment("Whether the levitator block itself should emit the glowing particles on top of it")
                .translation(LANG + "levitatorCoreGlow")
                .define("coreGlowParticles", true);

        LEVITATOR_PARTICLE_DENSITY = BUILDER
                .comment("Particle density multiplier for the levitator (1 = sparse, 3 = default, 10 = heavy, 50 = blizzard)")
                .translation(LANG + "levitatorParticleDensity")
                .defineInRange("particleDensity", 3, 1, 50);

        LEVITATOR_CHARGE_TICKS = BUILDER
                .comment("Ticks of holding jump for a full-power launch (20 ticks = 1 second)")
                .translation(LANG + "levitatorChargeTicks")
                .defineInRange("chargeTicks", 25, 5, 100);

        LEVITATOR_LAUNCH_POWER = BUILDER
                .comment("Launch speed at full charge")
                .translation(LANG + "levitatorLaunchPower")
                .defineInRange("launchPower", 1.9, 0.5, 4.0);

        LEVITATOR_LAUNCH_SAFETY = BUILDER
                .comment("Cap launches so the predicted landing point stays inside the field (sneak while releasing always bypasses the cap)")
                .translation(LANG + "levitatorLaunchSafety")
                .define("launchSafetyClamp", true);

        LEVITATOR_SHOW_BOUNDARY = BUILDER
                .comment("Draw a wireframe box around the edge of each levitator field so the boundary is clearly visible")
                .translation(LANG + "levitatorShowBoundary")
                .define("showFieldBoundary", true);

        LEVITATOR_RESCUE_ENABLED = BUILDER
                .comment("Catch players falling through the field's column below the net (e.g. after relogging while chunks load) and reel them back up")
                .translation(LANG + "levitatorRescue")
                .define("rescueCatch", true);

        LEVITATOR_RESCUE_DEPTH = BUILDER
                .comment("How far below the net plane (in blocks) the rescue catch can still grab a falling player")
                .translation(LANG + "levitatorRescueDepth")
                .defineInRange("rescueDepth", 128, 8, 512);

        BUILDER.pop();
    }

    // The actual "Spec" object NeoForge uses to build the file
    static final ModConfigSpec SPEC = BUILDER.build();
}

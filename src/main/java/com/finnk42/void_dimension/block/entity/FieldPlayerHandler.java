package com.finnk42.void_dimension.block.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * Handles all player physics inside the Void Levitator field.
 * Completely independent of item logic — safe to edit one without touching the other.
 *
 * The field is a slow-motion zone:
 *   - Idle:  gentle downward drift
 *   - Shift: sink faster
 *   - Space: rise slowly; at the top boundary -> LAUNCH in look direction
 *
 * The player NEVER falls through the bottom.  Creative flight bypasses everything.
 * Rising from below passes through normally.
 *
 * We do NOT set onGround — the player floats.  Jump key is detected directly
 * via reflection on LivingEntity.jumping.  All movement is controlled through
 * deltaMovement only (no potion effects, no teleportation).
 */
public final class FieldPlayerHandler {

    private FieldPlayerHandler() {} // utility class

    // ── Jump-key detection via reflection ──
    // We read LivingEntity.jumping directly because we do NOT set onGround
    // (which would cause MC's jump system to fight our velocity control).
    private static final java.lang.reflect.Field JUMPING_FIELD;
    static {
        java.lang.reflect.Field f = null;
        // NeoForge 1.21.1 uses Mojang mappings at runtime → field is "jumping"
        for (String name : new String[]{"jumping", "f_20899_"}) {
            try {
                f = LivingEntity.class.getDeclaredField(name);
                f.setAccessible(true);
                break;
            } catch (Exception ignored) {}
        }
        JUMPING_FIELD = f;
    }

    private static boolean isHoldingJump(Player player) {
        if (JUMPING_FIELD == null) return false;
        try { return JUMPING_FIELD.getBoolean(player); }
        catch (Exception e) { return false; }
    }

    // ── Player Physics Constants ──
    private static final double FIELD_H_DRAG    = 0.4;    // heavy horizontal drag (sluggish)
    private static final double FIELD_H_CAP     = 0.03;   // max horizontal speed inside field
    private static final double FIELD_SINK_RATE = -0.02;  // gentle downward drift (no input)
    private static final double SNEAK_SINK_RATE = -0.06;  // faster sink while sneaking
    private static final double SPACE_RISE_RATE = 0.10;   // upward speed while holding space
    private static final double ENTRY_DECEL     = 0.15;   // velocity multiplier for entry braking (kills 85%/tick)
    private static final double ENTRY_THRESHOLD = -0.5;   // vel below this = still decelerating from entry
    private static final double LAUNCH_SPEED    = 1.2;    // speed magnitude applied on jump-exit
    private static final double LAUNCH_MIN_UP   = 0.15;   // minimum upward component of launch

    /**
     * Process one player inside (or entering) the field.
     *
     * @param be      the levitator block entity (provides field geometry + captured set)
     * @param player  the player to process
     * @param alive   set to register this entity's ID into (for cleanup bookkeeping)
     */
    public static void tick(VoidLevitatorBlockEntity be, Player player, Set<Integer> alive) {
        int id = player.getId();
        Vec3 vel = player.getDeltaMovement();
        double y = player.getY();
        boolean captured = be.isCaptured(id);

        double top = be.fieldTop();
        double bot = be.fieldBot();
        int range  = be.getRange();
        double cx  = be.fieldCenterX();
        double cz  = be.fieldCenterZ();

        // ── Creative flight — ignore entirely ──
        if (player.getAbilities().flying) {
            be.removeCaptured(id);
            return;
        }

        // ── Capture players falling in from above ──
        if (!captured && be.inHoriz(player) && vel.y < 0 && y < top && y >= bot - 0.5) {
            be.addCaptured(id);
            captured = true;
        }

        if (!captured) return;

        alive.add(id);
        player.fallDistance = 0f;
        player.hurtMarked = true;

        // ── Emergency floor correction ──
        if (y < bot) {
            player.setPos(player.getX(), bot, player.getZ());
            y = bot;
        }

        boolean holdingJump  = isHoldingJump(player);
        boolean holdingShift = player.isShiftKeyDown();

        // ─────────────────────────────────────────────
        //  VERTICAL VELOCITY
        // ─────────────────────────────────────────────
        double vy;

        if (vel.y < ENTRY_THRESHOLD) {
            // ▸ ENTRY DECELERATION — still has high-speed fall velocity.
            vy = vel.y * ENTRY_DECEL;
            double maxFall = y - bot;
            if (maxFall <= 0) {
                vy = 0;
            } else if (-vy > maxFall) {
                vy = -maxFall;
            }
        } else if (holdingJump) {
            // ▸ SPACE — rise upward
            vy = SPACE_RISE_RATE;
        } else if (holdingShift) {
            // ▸ SHIFT — sink faster
            vy = SNEAK_SINK_RATE;
        } else {
            // ▸ IDLE — gentle drift downward
            vy = FIELD_SINK_RATE;
        }

        // ── Floor clamp (sealed bottom) ──
        if (y + vy < bot) {
            if (y <= bot + 0.005) {
                vy = 0;
            } else {
                vy = bot - y;
            }
        }

        // ── Ceiling check / LAUNCH ──
        if (y + vy >= top) {
            if (holdingJump) {
                // ▸ LAUNCH — eject in look direction
                Vec3 look = player.getLookAngle();
                double launchY = Math.max(look.y, LAUNCH_MIN_UP);
                Vec3 launchDir = new Vec3(look.x, launchY, look.z).normalize();

                player.setDeltaMovement(
                        launchDir.x * LAUNCH_SPEED,
                        launchDir.y * LAUNCH_SPEED,
                        launchDir.z * LAUNCH_SPEED);
                be.removeCaptured(id);
                player.hurtMarked = true;
                return;
            }
            // Not holding jump — clamp to ceiling
            vy = Math.max(top - y - 0.01, 0);
        }

        // ─────────────────────────────────────────────
        //  HORIZONTAL MOVEMENT (sluggish)
        // ─────────────────────────────────────────────
        double hx = vel.x * FIELD_H_DRAG;
        double hz = vel.z * FIELD_H_DRAG;

        double hSpeed = Math.sqrt(hx * hx + hz * hz);
        if (hSpeed > FIELD_H_CAP) {
            double scale = FIELD_H_CAP / hSpeed;
            hx *= scale;
            hz *= scale;
        }

        // ─────────────────────────────────────────────
        //  CONTAINMENT WALLS (all horizontal edges)
        // ─────────────────────────────────────────────
        double nextX = player.getX() + hx;
        double nextZ = player.getZ() + hz;

        if (nextX < cx - range) { hx = (cx - range) - player.getX(); }
        if (nextX > cx + range) { hx = (cx + range) - player.getX(); }
        if (nextZ < cz - range) { hz = (cz - range) - player.getZ(); }
        if (nextZ > cz + range) { hz = (cz + range) - player.getZ(); }

        // ─────────────────────────────────────────────
        //  APPLY — deltaMovement only, no setOnGround
        // ─────────────────────────────────────────────
        player.setDeltaMovement(hx, vy, hz);
    }
}

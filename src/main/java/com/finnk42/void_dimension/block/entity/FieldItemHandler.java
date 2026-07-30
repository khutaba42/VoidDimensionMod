package com.finnk42.void_dimension.block.entity;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * Handles all item physics inside the Void Levitator field.
 * Completely independent of player logic — safe to edit one without touching the other.
 *
 * Items use setNoGravity(true) while captured so our velocity sticks between ticks
 * (MC item gravity is 0.04/tick and would undo our setDeltaMovement, causing oscillation).
 *
 * Deceleration formula (constant decel to stop at bottom):
 *   a = v^2 / (2 * dist)
 *   newVel = vel + a    (clamped to <= 0)
 */
public final class FieldItemHandler {

    private FieldItemHandler() {} // utility class

    // ── Item Physics Constants ──
    private static final double H_DRAG     = 0.9;   // horizontal drag per tick
    private static final double MAX_ASCENT  = 0.15;  // max upward speed during ascent
    private static final double ASCENT_K    = 0.4;   // gap-proportional ascent scaling
    private static final double SNAP        = 0.06;  // snap-to-position distance

    /**
     * Process one item entity inside (or entering) the field.
     *
     * @param be      the levitator block entity (provides field geometry + captured set)
     * @param item    the item entity to process
     * @param alive   set to register this entity's ID into (for cleanup bookkeeping)
     */
    public static void tick(VoidLevitatorBlockEntity be, ItemEntity item, Set<Integer> alive) {
        int id = item.getId();
        Vec3 vel = item.getDeltaMovement();
        double y = item.getY();
        boolean captured = be.isCaptured(id);

        double top = be.fieldTop();
        double bot = be.fieldBot();

        // ── Release if drifted out of horizontal bounds ──
        if (captured && !be.inHoriz(item)) {
            be.removeCaptured(id);
            item.setNoGravity(false);
            item.hurtMarked = true;
            return;
        }

        // ── Re-acquire after chunk reload (item still has noGravity from before) ──
        if (!captured && be.inHoriz(item) && item.isNoGravity() && y >= top - 0.2 && y <= top + 0.1) {
            be.addCaptured(id);
            captured = true;
        }

        // ── Capture new items entering from above ──
        // Include a plane-crossing test (previous Y above the net, current Y below it)
        // so items falling fast enough to skip the [bot-0.5, top+0.1] window in a
        // single tick are still caught instead of tunnelling through into the void.
        boolean crossedTop = item.yo >= top && y < top;
        boolean inWindow   = y <= top + 0.1 && y >= bot - 0.5;
        if (!captured && be.inHoriz(item) && vel.y < 0 && (inWindow || crossedTop)) {
            be.addCaptured(id);
            captured = true;
        }

        if (!captured) return;

        alive.add(id);
        item.setNoGravity(true);
        item.fallDistance = 0f;
        item.hurtMarked = true;
        extendLifespan(item);

        double hx = vel.x * H_DRAG;
        double hz = vel.z * H_DRAG;

        // ▸ FLOATING — at (or very near) top with non-negative velocity
        if (y >= top - SNAP && vel.y >= 0) {
            item.setPos(item.getX(), top, item.getZ());
            item.setDeltaMovement(hx, 0, hz);
            return;
        }

        // ▸ DECELERATING — still falling (velY < 0)
        if (vel.y < 0) {
            double dist = y - bot;
            if (dist <= SNAP) {
                // Close to bottom — snap, begin ascent next tick
                item.setPos(item.getX(), bot, item.getZ());
                item.setDeltaMovement(hx, 0, hz);
            } else {
                double decel = (vel.y * vel.y) / (2.0 * dist);
                double nv = vel.y + decel;
                item.setDeltaMovement(hx, Math.min(nv, 0), hz);
            }
            return;
        }

        // ▸ ASCENDING — below top, moving upward or stationary
        double gap = top - y;
        if (gap <= SNAP) {
            item.setPos(item.getX(), top, item.getZ());
            item.setDeltaMovement(hx, 0, hz);
        } else {
            double up = Math.min(MAX_ASCENT, gap * ASCENT_K);
            item.setDeltaMovement(hx, up, hz);
        }
    }

    private static void extendLifespan(ItemEntity item) {
        item.lifespan = Math.max(item.lifespan, item.getAge() + 1200);
    }
}

package com.finnk42.void_dimension.client;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.VoidDimensionMod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Client-side "safety net + launcher" physics for the Void Levitator.
 *
 * WHY CLIENT-SIDE: player movement in Minecraft is client-authoritative.
 * The old server-side approach (setDeltaMovement + hurtMarked every tick)
 * fought the client's own physics (rubber-banding), and the server can
 * never know whether a walking player is holding the jump key in 1.21.1,
 * so jump-based mechanics silently did nothing. Here we simulate the
 * LOCAL player only — every other client does the same for theirs, and
 * the server just strips fall damage (see VoidLevitatorBlockEntity).
 *
 * THE MECHANIC:
 *   - The field is a flat "net" at the levitator's top face (block Y + 1).
 *   - Fall onto it from above -> soft catch: the net stretches under you
 *     proportionally to entry speed, then eases you back up to the plane.
 *   - On the plane you stand and walk like on solid ground (we set the
 *     onGround flag, so normal walk/sprint physics apply — no floaty drift).
 *   - Hold SPACE -> you press down into the net while charge builds.
 *   - Release SPACE -> launched along your look direction (with a minimum
 *     upward component). A quick tap is just a small hop; you get re-caught.
 *   - Launches are capped so your predicted landing point stays inside the
 *     field (assuming worst-case air-strafing), so a badly aimed launch
 *     can't accidentally throw you off the net. Hold SNEAK while releasing
 *     to launch unclamped on purpose.
 *   - Walk past the field edge -> you simply fall off the net.
 *
 * Active levitators "claim" their field every client tick via
 * {@link #registerField}; if a claim goes stale (block broken, chunk
 * unloaded, deactivated) the player is released automatically.
 */
@EventBusSubscriber(modid = VoidDimensionMod.MODID, value = Dist.CLIENT)
public final class LevitatorClientHandler {

    private LevitatorClientHandler() {}

    // ── Net feel ──
    private static final double CATCH_DECEL     = 0.40; // fraction of fall speed kept per tick while the net stretches
    private static final double NET_MAX_STRETCH = 2.0;  // hard limit on how deep the net can dip (blocks)
    private static final double RECOVER_K       = 0.35; // ease-back-up strength (per block of stretch)
    private static final double RECOVER_MAX     = 0.30; // max upward recover speed
    private static final double SNAP            = 0.03; // close enough to the plane to settle

    // ── Rescue catch (relog races, falling into the column) ──
    // (toggle and reach are configurable: Config -> Levitator -> Rescue Catch)
    private static final double RESCUE_REEL_SPEED = 0.6;  // minimum reel-up speed for deep rescues
    private static final double RESCUE_REEL_K     = 0.02; // deep rescues reel proportionally faster
    private static final int    GROUND_SCAN_DEPTH = 24;   // only rescue if this many blocks below are pure air

    // ── Launcher feel ──
    // (charge time, full-charge launch power and the safety cap toggle are
    //  configurable in-game: Mods -> Void Dimension -> Config -> Levitator)
    private static final double CHARGE_DIP    = 0.45; // how deep you press into the net at full charge
    private static final int    HOP_THRESHOLD = 3;    // releases shorter than this are just a hop
    private static final double HOP_SPEED     = 0.45;
    private static final double LAUNCH_MIN    = 0.6;  // launch speed at zero charge
    private static final double LAUNCH_MIN_UP = 0.35; // minimum upward component of the launch direction

    // ── Launch safety clamp ──
    private static final double LAND_MARGIN  = 1.0;  // land at least this far inside the field edge
    private static final double STRAFE_ACCEL = 0.02; // assumed worst-case forward air-strafing per tick
    private static final int    SIM_MAX_TICKS = 400; // ballistic prediction horizon

    // ══════════════════════════════════════════════════════════════
    //  Field registry — active levitators re-claim their field every
    //  client tick from VoidLevitatorBlockEntity.clientTick
    // ══════════════════════════════════════════════════════════════

    record FieldInfo(double cx, double cz, int range, double netY, long lastSeen) {}

    private static final Map<BlockPos, FieldInfo> FIELDS = new HashMap<>();

    public static void registerField(BlockPos pos, int range, long gameTime) {
        FIELDS.put(pos.immutable(),
                new FieldInfo(pos.getX() + 0.5, pos.getZ() + 0.5, range, pos.getY() + 1.0, gameTime));
    }

    /** Fields claimed within the last couple of ticks (used by the boundary renderer). */
    static List<FieldInfo> activeFields(long now) {
        List<FieldInfo> list = new ArrayList<>();
        for (FieldInfo f : FIELDS.values()) {
            if (now - f.lastSeen() <= 2) list.add(f);
        }
        return list;
    }

    // ══════════════════════════════════════════════════════════════
    //  Local player state machine
    // ══════════════════════════════════════════════════════════════

    private enum State { IDLE, CATCHING, RESTING, CHARGING }

    private static State    state       = State.IDLE;
    private static BlockPos activeField = null;
    private static int      chargeTicks = 0;
    private static double   catchFloor  = 0;   // lowest Y the current catch may sink to

    @SubscribeEvent
    public static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) return;
        if (player != Minecraft.getInstance().player) return;

        // While on the net the player is not on real ground. Clearing the flag
        // before vanilla's tick stops it from firing its own jump when space is
        // pressed — space means "charge the launcher" here, not "jump".
        if ((state == State.RESTING || state == State.CHARGING) && jumpDown()) {
            player.setOnGround(false);
        }
    }

    @SubscribeEvent
    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) return;
        if (player != Minecraft.getInstance().player) return;

        long now = player.level().getGameTime();
        FIELDS.values().removeIf(f -> now - f.lastSeen() > 40);

        if (state == State.IDLE) {
            tryCapture(player, now);
            return;
        }

        FieldInfo field = activeFieldInfo(now);
        if (field == null || !inHoriz(field, player) || cannotBeCaptured(player)) {
            // Field gone/deactivated, walked off the edge, or mode change.
            release(player);
            return;
        }

        boolean jump = jumpDown();
        switch (state) {
            case CATCHING -> tickCatching(player, field);
            case RESTING  -> tickResting(player, field, jump);
            case CHARGING -> tickCharging(player, field, jump);
            default -> {}
        }
    }

    // ── IDLE -> CATCHING: did we cross a net plane while falling? ──

    private static void tryCapture(LocalPlayer player, long now) {
        if (cannotBeCaptured(player)) return;
        if (player.getDeltaMovement().y >= -0.01) return; // must be falling

        double y = player.getY();
        double prevY = player.yo;

        for (Map.Entry<BlockPos, FieldInfo> entry : FIELDS.entrySet()) {
            FieldInfo f = entry.getValue();
            if (now - f.lastSeen() > 2) continue; // live fields only
            if (!inHoriz(f, player)) continue;

            // Normal catch: crossed the plane top-to-bottom during this tick
            // (also true when falling fast enough to "tunnel" past it).
            boolean crossed = prevY >= f.netY() && y < f.netY();

            // Rescue catch: already below the plane with nothing but air
            // underneath. Happens after relogging — the player falls while
            // the levitator's chunk is still loading, so the plane crossing
            // is never observed — or when falling into the field's column.
            // The air check avoids grabbing players who are jumping around
            // on platforms legitimately built underneath the net.
            boolean rescue = !crossed
                    && Config.LEVITATOR_RESCUE_ENABLED.get()
                    && y < f.netY() && y > f.netY() - Config.LEVITATOR_RESCUE_DEPTH.get()
                    && nothingButAirBelow(player);

            if (!crossed && !rescue) continue;

            state = State.CATCHING;
            activeField = entry.getKey();
            chargeTicks = 0;
            catchFloor = Math.min(f.netY() - NET_MAX_STRETCH, y - 0.5);
            player.setNoGravity(true);
            player.fallDistance = 0f;
            playLocal(player, SoundEvents.AMETHYST_BLOCK_FALL, 0.7f, 0.7f);
            return;
        }
    }

    /** True if the next {@value GROUND_SCAN_DEPTH} blocks under the player are all air. */
    private static boolean nothingButAirBelow(LocalPlayer player) {
        Level level = player.level();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int x = (int) Math.floor(player.getX());
        int z = (int) Math.floor(player.getZ());
        int feet = (int) Math.floor(player.getY());
        for (int dy = 1; dy <= GROUND_SCAN_DEPTH; dy++) {
            cursor.set(x, feet - dy, z);
            if (!level.getBlockState(cursor).isAir()) return false;
        }
        return true;
    }

    // ── CATCHING: net stretches, bleeds off speed, eases back to the plane ──

    private static void tickCatching(LocalPlayer player, FieldInfo f) {
        player.setNoGravity(true);
        player.fallDistance = 0f;

        Vec3 vel = player.getDeltaMovement();
        double depth = f.netY() - player.getY();

        if (player.getY() < catchFloor) { // hard floor for this catch
            player.setPos(player.getX(), catchFloor, player.getZ());
            vel = new Vec3(vel.x, 0, vel.z);
            depth = f.netY() - catchFloor;
        }

        if (vel.y < -0.05) {
            // Still sinking — the net soaks up fall speed
            player.setDeltaMovement(vel.x, vel.y * CATCH_DECEL, vel.z);
        } else if (depth > SNAP) {
            // Net reels you back, slowing near the plane (no overshoot).
            // Deep rescues reel faster so a relog save doesn't take ages.
            double cap = depth > NET_MAX_STRETCH
                    ? Math.max(RESCUE_REEL_SPEED, depth * RESCUE_REEL_K)
                    : RECOVER_MAX;
            double up = Math.min(cap, depth * RECOVER_K);
            player.setDeltaMovement(vel.x, up, vel.z);
        } else {
            player.setPos(player.getX(), f.netY(), player.getZ());
            player.setDeltaMovement(vel.x, 0, vel.z);
            state = State.RESTING;
        }
    }

    // ── RESTING: stand on the net like solid ground ──

    private static void tickResting(LocalPlayer player, FieldInfo f, boolean jump) {
        double y = player.getY();

        if (y > f.netY() + 0.05) {
            // Standing on real blocks above the plane — vanilla takes over.
            release(player);
            return;
        }
        if (y < f.netY() - 0.05) {
            state = State.CATCHING; // pushed down somehow — ease back up
            return;
        }

        player.setNoGravity(true);
        player.fallDistance = 0f;
        player.setOnGround(true); // normal walk/sprint physics on the net
        if (y != f.netY()) player.setPos(player.getX(), f.netY(), player.getZ());

        Vec3 vel = player.getDeltaMovement();
        player.setDeltaMovement(vel.x, 0, vel.z);

        if (jump) {
            state = State.CHARGING;
            chargeTicks = 0;
        }
    }

    // ── CHARGING: press into the net while space is held ──

    private static void tickCharging(LocalPlayer player, FieldInfo f, boolean jump) {
        player.setNoGravity(true);
        player.fallDistance = 0f;

        if (!jump) {
            launch(player, f);
            return;
        }

        chargeTicks = Math.min(chargeTicks + 1, Config.LEVITATOR_CHARGE_TICKS.get());
        double frac = charge();

        // Sink toward the dip target, planted in place
        double targetY = f.netY() - CHARGE_DIP * frac;
        double vy = (targetY - player.getY()) * 0.4;

        Vec3 vel = player.getDeltaMovement();
        player.setDeltaMovement(vel.x * 0.5, vy, vel.z * 0.5);

        if (chargeTicks % 5 == 1) {
            playLocal(player, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5f, 0.5f + (float) frac * 0.9f);
        }
        spawnChargeParticles(player, frac);
    }

    // ── CHARGING -> launch on release ──

    private static void launch(LocalPlayer player, FieldInfo f) {
        double frac = charge();
        boolean tap = chargeTicks < HOP_THRESHOLD;
        release(player);

        if (tap) {
            // Small hop — falls back through the plane and is re-caught
            Vec3 vel = player.getDeltaMovement();
            player.setDeltaMovement(vel.x, HOP_SPEED, vel.z);
            return;
        }

        Vec3 look = player.getLookAngle();
        Vec3 dir = new Vec3(look.x, Math.max(look.y, LAUNCH_MIN_UP), look.z).normalize();
        double maxSpeed = Config.LEVITATOR_LAUNCH_POWER.get();
        Vec3 v = dir.scale(LAUNCH_MIN + (maxSpeed - LAUNCH_MIN) * frac);

        // Safety: cap the horizontal throw so the landing stays on the net.
        // Sneaking while releasing skips the cap (deliberate long-range launch).
        if (Config.LEVITATOR_LAUNCH_SAFETY.get() && !player.isShiftKeyDown()) {
            v = clampLaunchToField(player, f, v);
        }

        player.setDeltaMovement(v);
        player.fallDistance = 0f;

        playLocal(player, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 1.1f);
        spawnLaunchBurst(player);
    }

    /**
     * Scales the horizontal part of the launch velocity (vertical untouched)
     * until the predicted landing point is inside the field. Bisection over
     * the scale factor — landing distance grows monotonically with it.
     */
    private static Vec3 clampLaunchToField(LocalPlayer player, FieldInfo f, Vec3 v) {
        double allowed = f.range() - LAND_MARGIN;
        if (allowed <= 0) return new Vec3(0, v.y, 0);
        if (predictLandingDist(player, f, v) <= allowed) return v;

        double lo = 0, hi = 1;
        for (int i = 0; i < 10; i++) {
            double mid = (lo + hi) * 0.5;
            if (predictLandingDist(player, f, new Vec3(v.x * mid, v.y, v.z * mid)) <= allowed) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return new Vec3(v.x * lo, v.y, v.z * lo);
    }

    /**
     * Ballistic simulation with vanilla air physics (gravity 0.08, vertical
     * drag 0.98, horizontal friction 0.91), pessimistically assuming the
     * player holds forward the whole flight. Returns the Chebyshev distance
     * from the field center where the arc re-crosses the net plane — the
     * field is square, so that is exactly the inHoriz containment metric.
     */
    private static double predictLandingDist(LocalPlayer player, FieldInfo f, Vec3 v) {
        double x = player.getX() - f.cx();
        double z = player.getZ() - f.cz();
        double y = player.getY();
        double vx = v.x, vy = v.y, vz = v.z;

        for (int t = 0; t < SIM_MAX_TICKS; t++) {
            x += vx; y += vy; z += vz;
            if (vy < 0 && y <= f.netY()) break; // re-crossed the plane: landed

            double h = Math.sqrt(vx * vx + vz * vz);
            if (h > 1.0E-4) { // worst case: full forward strafe all flight
                vx += (vx / h) * STRAFE_ACCEL;
                vz += (vz / h) * STRAFE_ACCEL;
            }
            vx *= 0.91;
            vz *= 0.91;
            vy = (vy - 0.08) * 0.98;
        }
        return Math.max(Math.abs(x), Math.abs(z));
    }

    private static void release(LocalPlayer player) {
        state = State.IDLE;
        activeField = null;
        chargeTicks = 0;
        player.setNoGravity(false);
        player.setOnGround(false);
    }

    // ── Helpers ──

    private static boolean jumpDown() {
        return Minecraft.getInstance().options.keyJump.isDown();
    }

    private static double charge() {
        return (double) chargeTicks / Config.LEVITATOR_CHARGE_TICKS.get();
    }

    private static boolean inHoriz(FieldInfo f, LocalPlayer p) {
        return Math.abs(p.getX() - f.cx()) <= f.range()
            && Math.abs(p.getZ() - f.cz()) <= f.range();
    }

    private static boolean cannotBeCaptured(LocalPlayer p) {
        return p.isSpectator() || p.getAbilities().flying || p.isFallFlying()
            || p.isPassenger() || p.isRemoved();
    }

    private static FieldInfo activeFieldInfo(long now) {
        if (activeField == null) return null;
        FieldInfo f = FIELDS.get(activeField);
        return (f == null || now - f.lastSeen() > 2) ? null : f;
    }

    private static void playLocal(LocalPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playLocalSound(player.getX(), player.getY(), player.getZ(),
                sound, SoundSource.BLOCKS, volume, pitch, false);
    }

    private static void spawnChargeParticles(LocalPlayer player, double frac) {
        Level level = player.level();
        int count = 1 + (int) (frac * 3);
        for (int i = 0; i < count; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double radius = 0.5 + level.random.nextDouble() * 0.3;
            level.addParticle(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(angle) * radius,
                    player.getY() + 0.05,
                    player.getZ() + Math.sin(angle) * radius,
                    0, 0.05 + frac * 0.15, 0);
        }
    }

    private static void spawnLaunchBurst(LocalPlayer player) {
        Level level = player.level();
        for (int i = 0; i < 16; i++) {
            double angle = (Math.PI * 2 / 16) * i;
            level.addParticle(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(angle) * 0.6,
                    player.getY() + 0.1,
                    player.getZ() + Math.sin(angle) * 0.6,
                    Math.cos(angle) * 0.15, 0.1, Math.sin(angle) * 0.15);
        }
    }
}

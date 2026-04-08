package com.finnk42.void_dimension.block.entity;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.block.VoidLevitatorBlock;
import com.finnk42.void_dimension.init.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class VoidLevitatorBlockEntity extends BlockEntity {

    // ══════════════════════════════════════════════════════════════
    //  Range Tiers (Echo Shard upgrades)
    //
    //  0 shards  ->  8x8   (half-width  4)
    //  1 shard   -> 16x16  (half-width  8)
    //  2 shards  -> 32x32  (half-width 16)
    //  3 shards  -> 64x64  (half-width 32)
    // ══════════════════════════════════════════════════════════════

    private int shardTier = 0;
    public static final int MAX_TIER = 3;
    private static final int[] TIER_HALF_WIDTHS = {4, 8, 16, 32};

    // Entities currently managed by the field (entered from above while falling)
    private final Set<Integer> capturedEntities = new HashSet<>();

    // ── Physics Constants ──
    private static final double PLAYER_GRAVITY  = 0.08;   // MC default gravity/tick for living entities
    private static final double ITEM_H_DRAG     = 0.9;    // horizontal drag per tick (items)
    private static final double WALK_H_DRAG     = 0.85;   // horizontal drag per tick (players, not sprinting)
    private static final double SPRINT_H_DRAG   = 0.95;   // horizontal drag per tick (players, sprinting)
    private static final double MAX_ASCENT      = 0.15;   // max upward speed during ascent phase
    private static final double ASCENT_K        = 0.4;    // gap-proportional ascent scaling
    private static final double SNAP            = 0.06;   // snap-to-position distance (items)
    private static final double P_SNAP          = 0.15;   // snap-to-position distance (players, larger to absorb gravity drift)
    private static final double FLOAT_VEL_GATE  = -0.12;  // at top: vel above this = floating, below = genuinely falling
    private static final double JUMP_VEL_GATE   = 0.08;   // at top: vel above this = jumping out
    private static final double LAUNCH_Y        = 0.5;    // sprint-launch vertical impulse
    private static final double LAUNCH_H_MULT   = 2.0;    // sprint-launch horizontal multiplier
    private static final double SPRINT_MIN_H    = 0.05;   // minimum horizontal speed to trigger launch

    public VoidLevitatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VOID_LEVITATOR_BE.get(), pos, state);
    }

    // ── Tier Accessors ──

    public int  getShardTier() { return shardTier; }
    public int  getRange()     { return TIER_HALF_WIDTHS[shardTier]; }
    public int  getDiameter()  { return TIER_HALF_WIDTHS[shardTier] * 2; }

    /** Consume one echo shard to upgrade the tier.  Returns false at max. */
    public boolean addShard() {
        if (shardTier >= MAX_TIER) return false;
        shardTier++;
        setChanged();
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        return true;
    }

    // ── Field Geometry ──
    // The field is exactly 1 block tall at the block's Y level.
    // Top = blockY + 1, Bottom = blockY.  Entities float at the top.

    private double top() { return worldPosition.getY() + 1.0; }
    private double bot() { return (double) worldPosition.getY(); }

    private boolean inHoriz(Entity e) {
        int r = getRange();
        double cx = worldPosition.getX() + 0.5, cz = worldPosition.getZ() + 0.5;
        return e.getX() >= cx - r && e.getX() <= cx + r
            && e.getZ() >= cz - r && e.getZ() <= cz + r;
    }

    // ══════════════════════════════════════════════════════════════
    //  SERVER TICK
    //
    //  For each entity in (or just above) the field:
    //    - Items:   decelerate -> ascend -> float at top boundary
    //    - Players: decelerate -> ascend -> float / sprint-launch
    //
    //  Only entities falling from above are captured (velY < 0).
    //  Entities rising from below are left alone.
    // ══════════════════════════════════════════════════════════════

    public static void serverTick(Level level, BlockPos pos, BlockState state, VoidLevitatorBlockEntity be) {
        if (!(level instanceof ServerLevel) || !state.getValue(VoidLevitatorBlock.ACTIVE)) return;

        int r = be.getRange();
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;

        // Scan area: field + 1-block horizontal buffer + 2 blocks above (catch fast fallers)
        AABB scan = new AABB(
                cx - r - 1, be.bot() - 1, cz - r - 1,
                cx + r + 1, be.top() + 2, cz + r + 1);

        Set<Integer> alive = new HashSet<>();

        for (Entity entity : level.getEntities(null, scan)) {
            if (entity.isRemoved()) continue;
            if (entity instanceof ItemEntity item)
                be.tickItem(item, alive);
            else if (entity instanceof Player player && !player.isSpectator())
                be.tickPlayer(player, alive);
        }

        // Purge IDs for entities that left the scan area or despawned
        be.capturedEntities.retainAll(alive);
    }

    // ── Item: decelerate -> ascend -> float ──────────────────────
    //
    //  Uses setNoGravity(true) while captured so our velocity sticks
    //  between ticks (MC item gravity is 0.04/tick and would undo our
    //  setDeltaMovement otherwise, causing oscillation).
    //
    //  Deceleration formula (constant decel to stop at bottom):
    //    a = v^2 / (2 * dist)
    //    newVel = vel + a          (clamped to <= 0)

    private void tickItem(ItemEntity item, Set<Integer> alive) {
        int id = item.getId();
        Vec3 vel = item.getDeltaMovement();
        double y  = item.getY();
        boolean captured = capturedEntities.contains(id);

        // ── Release if drifted out of horizontal bounds ──
        if (captured && !inHoriz(item)) {
            capturedEntities.remove(id);
            item.setNoGravity(false);
            item.hurtMarked = true;
            return;
        }

        // ── Re-acquire after chunk reload (item still has noGravity from before) ──
        if (!captured && inHoriz(item) && item.isNoGravity() && y >= top() - 0.2 && y <= top() + 0.1) {
            capturedEntities.add(id);
            captured = true;
        }

        // ── Capture new items entering from above ──
        if (!captured && inHoriz(item) && vel.y < 0 && y <= top() + 0.1 && y >= bot() - 0.5) {
            capturedEntities.add(id);
            captured = true;
        }

        if (!captured) return;

        alive.add(id);
        item.setNoGravity(true);
        item.fallDistance = 0f;
        item.hurtMarked = true;
        extendLifespan(item);

        double hx = vel.x * ITEM_H_DRAG;
        double hz = vel.z * ITEM_H_DRAG;
        double top = top(), bot = bot();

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

    // ── Player: decelerate -> ascend -> float / sprint-launch ────
    //
    //  NO potion effects, NO teleportation — physics only.
    //  Uses setOnGround(true) at the float position so the player
    //  can walk and jump normally.  Gravity compensation (+0.08)
    //  is added during decel/ascent because MC applies gravity
    //  after the entity moves each tick.

    private void tickPlayer(Player player, Set<Integer> alive) {
        int id = player.getId();
        Vec3 vel = player.getDeltaMovement();
        double y  = player.getY();
        boolean captured = capturedEntities.contains(id);

        // ── Release if out of horizontal bounds ──
        if (captured && !inHoriz(player)) {
            capturedEntities.remove(id);
            return;
        }

        // ── Capture players entering from above ──
        if (!captured && inHoriz(player) && vel.y < 0 && y <= top() + 0.1 && y >= bot() - 0.5) {
            capturedEntities.add(id);
            captured = true;
        }

        if (!captured) return;

        alive.add(id);
        player.fallDistance = 0f;
        player.hurtMarked = true;

        boolean sprinting = player.isSprinting();
        double drag = sprinting ? SPRINT_H_DRAG : WALK_H_DRAG;
        double hx = vel.x * drag;
        double hz = vel.z * drag;
        double top = top(), bot = bot();

        // ─────────────────────────────────────────────
        //  TOP ZONE — player is at or near the top boundary
        // ─────────────────────────────────────────────
        if (y >= top - P_SNAP) {

            // Jumping — let vanilla physics take over, release
            if (vel.y > JUMP_VEL_GATE) {
                capturedEntities.remove(id);
                return;
            }

            // Genuinely falling fast — skip to deceleration code below
            if (vel.y < FLOAT_VEL_GATE) {
                // fall through (don't return)
            } else {
                // ▸ SPRINT-LAUNCH: sprinting + meaningful horizontal velocity
                Vec3 horiz = new Vec3(vel.x, 0, vel.z);
                if (sprinting && horiz.length() > SPRINT_MIN_H) {
                    Vec3 dir = horiz.normalize();
                    double speed = horiz.length() * LAUNCH_H_MULT;
                    player.setDeltaMovement(dir.x * speed, LAUNCH_Y, dir.z * speed);
                    capturedEntities.remove(id);
                    player.hurtMarked = true;
                    return;
                }

                // ▸ NORMAL FLOAT: invisible floor
                player.setPos(player.getX(), top, player.getZ());
                player.setDeltaMovement(hx, 0, hz);
                player.setOnGround(true);
                return;
            }
        }

        // ─────────────────────────────────────────────
        //  DECELERATING — falling inside (or into) the field
        // ─────────────────────────────────────────────
        if (vel.y < 0) {
            double dist = y - bot;
            if (dist <= SNAP) {
                player.setPos(player.getX(), bot, player.getZ());
                player.setDeltaMovement(hx, 0, hz);
            } else {
                // Constant deceleration + gravity compensation
                double decel = (vel.y * vel.y) / (2.0 * dist) + PLAYER_GRAVITY;
                double nv = vel.y + decel;
                player.setDeltaMovement(hx, Math.min(nv, 0), hz);
            }
            return;
        }

        // ─────────────────────────────────────────────
        //  ASCENDING — below top, rising back up
        // ─────────────────────────────────────────────
        double gap = top - y;
        if (gap <= P_SNAP) {
            player.setPos(player.getX(), top, player.getZ());
            player.setDeltaMovement(hx, 0, hz);
            player.setOnGround(true);
        } else {
            double up = Math.min(MAX_ASCENT, gap * ASCENT_K) + PLAYER_GRAVITY;
            player.setDeltaMovement(hx, up, hz);
        }
    }

    // ── Cleanup (called from VoidLevitatorBlock.onRemove) ──

    /** Restore noGravity on all items currently floating in the field. */
    public void releaseAll() {
        if (level == null || level.isClientSide()) return;
        AABB area = new AABB(
                worldPosition.getX() + 0.5 - getRange() - 1,
                bot() - 1,
                worldPosition.getZ() + 0.5 - getRange() - 1,
                worldPosition.getX() + 0.5 + getRange() + 1,
                top() + 2,
                worldPosition.getZ() + 0.5 + getRange() + 1);
        for (Entity entity : level.getEntities(null, area)) {
            if (entity instanceof ItemEntity item && capturedEntities.contains(item.getId())) {
                item.setNoGravity(false);
                item.hurtMarked = true;
            }
        }
        capturedEntities.clear();
    }

    private static void extendLifespan(ItemEntity item) {
        item.lifespan = Math.max(item.lifespan, item.getAge() + 1200);
    }

    // ══════════════════════════════════════════════════════════════
    //  CLIENT TICK — Particle Ring
    //
    //  1-block-tall horizontal ring of blue dust at the block's Y,
    //  radius scales with range tier.  Core End Rod glow near block.
    // ══════════════════════════════════════════════════════════════

    public static void clientTick(Level level, BlockPos pos, BlockState state, VoidLevitatorBlockEntity be) {
        if (!state.getValue(VoidLevitatorBlock.ACTIVE)) return;
        if (!Config.LEVITATOR_PARTICLES_ENABLED.get()) return;

        int range = be.getRange();
        int density = Config.LEVITATOR_PARTICLE_DENSITY.get(); // 1-10

        // Gentle upward flowing particles within the field
        // At density 1: ~1 in 3 chance per tick.  At density 10: ~10 particles per tick.
        int liftCount = Math.max(1, density / 3);
        for (int i = 0; i < liftCount; i++) {
            if (level.random.nextInt(Math.max(1, 4 - density)) == 0) {
                double x = pos.getX() + 0.5 + (level.random.nextDouble() - 0.5) * range * 2;
                double y = pos.getY() - 2 + level.random.nextDouble() * 4;
                double z = pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * range * 2;

                DustParticleOptions liftDust = new DustParticleOptions(
                        new Vector3f(0.7F, 0.85F, 0.95F), 0.8F);
                level.addParticle(liftDust, x, y, z, 0, 0.04, 0);
            }
        }

        // Core glow around the block itself
        int coreChance = Math.max(1, 6 - density);
        if (level.random.nextInt(coreChance) == 0) {
            level.addParticle(ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8,
                    pos.getY() + 0.5 + level.random.nextDouble() * 0.5,
                    pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8,
                    0, 0.03, 0);
        }

        // At higher tiers, show the field boundary
        if (be.shardTier >= 2) {
            int edgeChance = Math.max(1, 9 - density);
            if (level.random.nextInt(edgeChance) == 0) {
                double angle = level.random.nextDouble() * Math.PI * 2;
                double edgeX = pos.getX() + 0.5 + range * Math.cos(angle);
                double edgeZ = pos.getZ() + 0.5 + range * Math.sin(angle);
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        edgeX, pos.getY() + level.random.nextDouble() * 2, edgeZ,
                        0, 0.02, 0);
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  NBT Persistence
    // ══════════════════════════════════════════════════════════════

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("ShardTier", shardTier);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        shardTier = Math.min(tag.getInt("ShardTier"), MAX_TIER);
    }

    // ── Client Sync ──

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("ShardTier", shardTier);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

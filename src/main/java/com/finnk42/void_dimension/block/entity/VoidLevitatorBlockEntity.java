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
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

public class VoidLevitatorBlockEntity extends BlockEntity {

    // ══════════════════════════════════════════════════════════════
    //  Range Tiers (Amethyst Shard upgrades)
    //
    //  0 shards  ->  4 each side  ( 9x9)
    //  1 shard   -> 16 each side (33x33)
    //  2 shards  -> 32 each side (65x65)
    //  3 shards  -> 64 each side (129x129)
    // ══════════════════════════════════════════════════════════════

    private int shardTier = 0;
    public static final int MAX_TIER = 3;
    private static final int[] TIER_HALF_WIDTHS = {4, 16, 32, 64};

    // Item entities currently managed by the field (entered from above while
    // falling). Players are NOT tracked here — their physics run client-side
    // in LevitatorClientHandler, because player movement is client-authoritative.
    private final Set<Integer> capturedEntities = new HashSet<>();

    public VoidLevitatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VOID_LEVITATOR_BE.get(), pos, state);
    }

    // ── Tier Accessors ──

    public int  getShardTier() { return shardTier; }
    public int  getRange()     { return TIER_HALF_WIDTHS[shardTier]; }
    public int  getDiameter()  { return TIER_HALF_WIDTHS[shardTier] * 2; }

    /** Consume one amethyst shard to upgrade the tier.  Returns false at max. */
    public boolean addShard() {
        if (shardTier >= MAX_TIER) return false;
        shardTier++;
        setChanged();
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        return true;
    }

    /** Drop one tier back down, refunding a shard.  Returns false at base tier 0. */
    public boolean removeShard() {
        if (shardTier <= 0) return false;
        shardTier--;
        setChanged();
        if (level != null && !level.isClientSide())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        return true;
    }

    // ══════════════════════════════════════════════════════════════
    //  Field Geometry — used by FieldItemHandler (server) and the
    //  fall-damage strip in serverTick. The net plane players stand
    //  on is fieldTop(), the same height items float at.
    // ══════════════════════════════════════════════════════════════

    public double fieldTop()     { return worldPosition.getY() + 1.0; }
    public double fieldBot()     { return (double) worldPosition.getY(); }
    public double fieldCenterX() { return worldPosition.getX() + 0.5; }
    public double fieldCenterZ() { return worldPosition.getZ() + 0.5; }

    public boolean inHoriz(Entity e) {
        int r = getRange();
        double cx = fieldCenterX(), cz = fieldCenterZ();
        return e.getX() >= cx - r && e.getX() <= cx + r
            && e.getZ() >= cz - r && e.getZ() <= cz + r;
    }

    // ══════════════════════════════════════════════════════════════
    //  Captured-entity bookkeeping — shared between both handlers
    // ══════════════════════════════════════════════════════════════

    public boolean isCaptured(int entityId)  { return capturedEntities.contains(entityId); }
    public void    addCaptured(int entityId) { capturedEntities.add(entityId); }
    public void    removeCaptured(int entityId) { capturedEntities.remove(entityId); }

    // ══════════════════════════════════════════════════════════════
    //  SERVER TICK — items via FieldItemHandler; players only get
    //  fall-damage immunity here (their motion is simulated by each
    //  client in LevitatorClientHandler, where jump input is known
    //  and movement is authoritative — no rubber-banding)
    // ══════════════════════════════════════════════════════════════

    public static void serverTick(Level level, BlockPos pos, BlockState state, VoidLevitatorBlockEntity be) {
        if (!(level instanceof ServerLevel) || !state.getValue(VoidLevitatorBlock.ACTIVE)) return;

        int r = be.getRange();
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;

        // Scan area: field + 1-block horizontal buffer; a few blocks vertically
        // (the net stretches up to ~2 below the plane while catching)
        AABB scan = new AABB(
                cx - r - 1, be.fieldBot() - 3, cz - r - 1,
                cx + r + 1, be.fieldTop() + 3, cz + r + 1);

        Set<Integer> alive = new HashSet<>();

        for (Entity entity : level.getEntities(null, scan)) {
            if (entity.isRemoved()) continue;
            if (entity instanceof ItemEntity item) {
                FieldItemHandler.tick(be, item, alive);
            } else if (entity instanceof Player player && !player.isSpectator()) {
                if (be.inHoriz(player)) {
                    player.fallDistance = 0f;
                    // One-time cleanup for players saved with noGravity by older builds
                    if (player.isNoGravity()) player.setNoGravity(false);
                }
            }
        }

        // Purge IDs for items that left the scan area or despawned
        be.capturedEntities.retainAll(alive);
    }

    // ── Cleanup (called from VoidLevitatorBlock.onRemove) ──

    /** Restore noGravity on items currently floating in the field. */
    public void releaseAll() {
        if (level == null || level.isClientSide()) return;
        AABB area = new AABB(
                worldPosition.getX() + 0.5 - getRange() - 1,
                fieldBot() - 1,
                worldPosition.getZ() + 0.5 - getRange() - 1,
                worldPosition.getX() + 0.5 + getRange() + 1,
                fieldTop() + 2,
                worldPosition.getZ() + 0.5 + getRange() + 1);
        for (Entity entity : level.getEntities(null, area)) {
            if (entity instanceof ItemEntity item && capturedEntities.contains(item.getId())) {
                item.setNoGravity(false);
                item.hurtMarked = true;
            }
        }
        capturedEntities.clear();
    }

    // ══════════════════════════════════════════════════════════════
    //  CLIENT TICK — Particle Ring
    //
    //  Cyan-white upward dust, End Rod core glow, soul fire boundary
    //  at tier 2+.  Density is configurable (1-10).
    // ══════════════════════════════════════════════════════════════

    public static void clientTick(Level level, BlockPos pos, BlockState state, VoidLevitatorBlockEntity be) {
        if (!state.getValue(VoidLevitatorBlock.ACTIVE)) return;

        // Claim this field for the client-side net physics (must happen even
        // when particles are disabled). Only ever runs on the client — the
        // server ticker is wired separately in VoidLevitatorBlock.getTicker.
        com.finnk42.void_dimension.client.LevitatorClientHandler
                .registerField(pos, be.getRange(), level.getGameTime());

        if (!Config.LEVITATOR_PARTICLES_ENABLED.get()) return;

        int range = be.getRange();
        int density = Config.LEVITATOR_PARTICLE_DENSITY.get(); // 1-50

        // Gentle upward flowing particles within the field (~density/3 per tick)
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

        // Core glow around the block itself — count keeps scaling at high density
        // (can be turned off separately via "Levitator Glow Particles" in the config)
        int coreCount = 1 + density / 10;
        if (Config.LEVITATOR_CORE_GLOW_ENABLED.get()
                && level.random.nextInt(Math.max(1, 6 - density)) == 0) {
            for (int i = 0; i < coreCount; i++) {
                level.addParticle(ParticleTypes.END_ROD,
                        pos.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8,
                        pos.getY() + 0.5 + level.random.nextDouble() * 0.5,
                        pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8,
                        0, 0.03, 0);
            }
        }

        // At higher tiers, show the field boundary — count also scales
        if (be.shardTier >= 2) {
            int edgeCount = 1 + density / 12;
            if (level.random.nextInt(Math.max(1, 9 - density)) == 0) {
                for (int i = 0; i < edgeCount; i++) {
                    double angle = level.random.nextDouble() * Math.PI * 2;
                    double edgeX = pos.getX() + 0.5 + range * Math.cos(angle);
                    double edgeZ = pos.getZ() + 0.5 + range * Math.sin(angle);
                    level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            edgeX, pos.getY() + level.random.nextDouble() * 2, edgeZ,
                            0, 0.02, 0);
                }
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
        // Clamp to the valid tier range. Only out-of-range (corrupted/edited) NBT is
        // affected — normal tiers 0..MAX_TIER pass through unchanged, so the upgrade
        // mechanics are untouched; this just prevents a negative tier from indexing
        // TIER_HALF_WIDTHS out of bounds and crashing on load.
        shardTier = Math.max(0, Math.min(tag.getInt("ShardTier"), MAX_TIER));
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

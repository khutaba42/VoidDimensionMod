package com.finnk42.void_dimension.block.entity;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.block.VoidMonolithBlock;
import com.finnk42.void_dimension.init.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

public class VoidMonolithBlockEntity extends BlockEntity {

    private int augmentLevel = 0;

    // Exact chunk positions (packed longs) this monolith currently force-loads.
    // Persisted so removal releases precisely what was acquired, regardless of any
    // later config or augment change. Cross-monolith reference counting lives in
    // MonolithChunkLoader, so overlapping fields never cancel each other out.
    private final LongOpenHashSet forcedChunks = new LongOpenHashSet();

    public VoidMonolithBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VOID_MONOLITH_BE.get(), pos, state);
    }

    // ── Augmentation ──

    public int getAugmentLevel() {
        return augmentLevel;
    }

    /**
     * Attempt to augment the monolith. Returns true if successful (not maxed out).
     */
    public boolean augment() {
        int maxLevel = Config.MONOLITH_MAX_AUGMENT_LEVEL.get();
        if (augmentLevel >= maxLevel) {
            return false;
        }

        augmentLevel++;
        setChanged();

        // Re-apply forcing for the now-larger ring. applyChunkForcing diffs against
        // the chunks we already hold, so only the new outer ring is acquired (inner
        // chunks are never dropped), and reference counting keeps overlapping
        // monoliths safe.
        if (level instanceof ServerLevel serverLevel && getBlockState().getValue(VoidMonolithBlock.ACTIVE)) {
            applyChunkForcing(serverLevel, true);
        }

        // Sync to clients so particles update
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }

        return true;
    }

    // ── Chunk Force-Loading ──

    /**
     * Reconcile this monolith's force-loaded chunks with what it should hold.
     * The exact set it currently holds is tracked in {@link #forcedChunks} and
     * persisted, so releasing always matches what was acquired even if the config
     * radius changed in between (no leaks). All (un)forcing goes through
     * {@link MonolithChunkLoader}, a per-level reference counter, so overlapping
     * monoliths never release a chunk another one still needs.
     *
     * @param active true = hold the ring for the current radius; false = release all.
     */
    public void applyChunkForcing(ServerLevel serverLevel, boolean active) {
        LongOpenHashSet target = new LongOpenHashSet();
        if (active) {
            int radius = Config.MONOLITH_BASE_CHUNK_RADIUS.get() + augmentLevel;
            ChunkPos center = new ChunkPos(worldPosition);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    target.add(ChunkPos.asLong(center.x + dx, center.z + dz));
                }
            }
        }

        MonolithChunkLoader tracker = MonolithChunkLoader.get(serverLevel);

        // Release chunks we hold but no longer need.
        LongIterator held = forcedChunks.iterator();
        while (held.hasNext()) {
            long c = held.nextLong();
            if (!target.contains(c)) {
                tracker.unforce(serverLevel, c);
            }
        }
        // Acquire chunks we need but don't hold yet.
        LongIterator wanted = target.iterator();
        while (wanted.hasNext()) {
            long c = wanted.nextLong();
            if (!forcedChunks.contains(c)) {
                tracker.force(serverLevel, c);
            }
        }

        forcedChunks.clear();
        forcedChunks.addAll(target);
        setChanged();
    }

    // ── Client-side Tick (Particles) ──

    public static void clientTick(Level level, BlockPos pos, BlockState state, VoidMonolithBlockEntity be) {
        if (!state.getValue(VoidMonolithBlock.ACTIVE)) return;

        // Report to the client-side boundary renderer (must happen even when particles
        // are off, so both the "always shown" mode and the click preview can find us).
        com.finnk42.void_dimension.client.MonolithBoundaryRenderer
                .registerActive(pos, be.getAugmentLevel(), level.getGameTime());

        if (!Config.MONOLITH_PARTICLES_ENABLED.get()) return;

        // Particle intensity scales with augmentation level
        int particleCount = 1 + be.augmentLevel;

        // Slow orbit of dark void particles around the block
        long gameTime = level.getGameTime();
        for (int i = 0; i < particleCount; i++) {
            double angle = (gameTime * 0.05) + (i * (Math.PI * 2.0 / particleCount));
            double radius = 1.0 + (be.augmentLevel * 0.15);
            double x = pos.getX() + 0.5 + radius * Math.cos(angle);
            double y = pos.getY() + 0.5 + (Math.sin(gameTime * 0.03 + i) * 0.4);
            double z = pos.getZ() + 0.5 + radius * Math.sin(angle);

            // Dark void dust
            net.minecraft.core.particles.DustParticleOptions darkDust =
                    new net.minecraft.core.particles.DustParticleOptions(
                            new org.joml.Vector3f(0.1F, 0.1F, 0.15F), 1.2F);
            level.addParticle(darkDust, x, y, z, 0, 0.01, 0);
        }

        // Occasional end rod spark at higher levels
        if (be.augmentLevel >= 2 && level.random.nextInt(10) == 0) {
            level.addParticle(ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 1.5,
                    pos.getY() + 0.5 + level.random.nextDouble(),
                    pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 1.5,
                    0, 0.02, 0);
        }

        // Reverse portal particles at max level
        if (be.augmentLevel >= Config.MONOLITH_MAX_AUGMENT_LEVEL.get() && level.random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.REVERSE_PORTAL,
                    pos.getX() + 0.5 + (level.random.nextDouble() - 0.5),
                    pos.getY() + 1.2,
                    pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5),
                    0, -0.05, 0);
        }
    }

    // ── NBT Save / Load ──

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("AugmentLevel", augmentLevel);
        tag.putLongArray("ForcedChunks", forcedChunks.toLongArray());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        augmentLevel = tag.getInt("AugmentLevel");
        forcedChunks.clear();
        for (long c : tag.getLongArray("ForcedChunks")) {
            forcedChunks.add(c);
        }
    }

    // ── Client Sync ──

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("AugmentLevel", augmentLevel);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

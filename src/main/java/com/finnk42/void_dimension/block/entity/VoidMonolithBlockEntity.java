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
import org.jetbrains.annotations.Nullable;

public class VoidMonolithBlockEntity extends BlockEntity {

    private int augmentLevel = 0;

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

        // If active (in void dimension), unforce old chunk pattern before changing level
        if (level instanceof ServerLevel serverLevel && getBlockState().getValue(VoidMonolithBlock.ACTIVE)) {
            setChunksForced(serverLevel, false);
        }

        augmentLevel++;
        setChanged();

        // Force-load the new, larger chunk pattern
        if (level instanceof ServerLevel serverLevel && getBlockState().getValue(VoidMonolithBlock.ACTIVE)) {
            setChunksForced(serverLevel, true);
        }

        // Sync to clients so particles update
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }

        return true;
    }

    // ── Chunk Force-Loading ──

    /**
     * Force or unforce all chunks in the monolith's radius.
     * Radius 0 = just the chunk it sits in, 1 = 3×3, 2 = 5×5, etc.
     */
    public void setChunksForced(ServerLevel serverLevel, boolean forced) {
        int radius = Config.MONOLITH_BASE_CHUNK_RADIUS.get() + augmentLevel;
        ChunkPos center = new ChunkPos(worldPosition);

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                serverLevel.setChunkForced(center.x + dx, center.z + dz, forced);
            }
        }
    }

    // ── Client-side Tick (Particles) ──

    public static void clientTick(Level level, BlockPos pos, BlockState state, VoidMonolithBlockEntity be) {
        if (!state.getValue(VoidMonolithBlock.ACTIVE)) return;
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
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        augmentLevel = tag.getInt("AugmentLevel");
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

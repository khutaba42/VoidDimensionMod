package com.finnk42.void_dimension.block.entity;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.block.VoidLevitatorBlock;
import com.finnk42.void_dimension.init.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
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

import java.util.List;

public class VoidLevitatorBlockEntity extends BlockEntity {

    private int augmentLevel = 0;

    public VoidLevitatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VOID_LEVITATOR_BE.get(), pos, state);
    }

    // ── Augmentation ──

    public int getAugmentLevel() {
        return augmentLevel;
    }

    public boolean augment() {
        int maxLevel = Config.LEVITATOR_MAX_AUGMENT_LEVEL.get();
        if (augmentLevel >= maxLevel) {
            return false;
        }
        augmentLevel++;
        setChanged();

        // Sync to clients
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
        return true;
    }

    // ── Server-side Tick (Anti-Gravity Logic) ──

    public static void serverTick(Level level, BlockPos pos, BlockState state, VoidLevitatorBlockEntity be) {
        if (!(level instanceof ServerLevel)) return;
        // Only function when active (in void dimension)
        if (!state.getValue(VoidLevitatorBlock.ACTIVE)) return;

        int horizontalRange = Config.LEVITATOR_BASE_RANGE.get() + (be.augmentLevel * Config.LEVITATOR_RANGE_PER_LEVEL.get());
        int verticalRange = Config.LEVITATOR_VERTICAL_RANGE.get();
        double liftStrength = Config.LEVITATOR_LIFT_STRENGTH.get();

        // Create the anti-gravity AABB: centered on the block, extending in all directions
        AABB area = new AABB(
                pos.getX() + 0.5 - horizontalRange,
                pos.getY() - verticalRange,
                pos.getZ() + 0.5 - horizontalRange,
                pos.getX() + 0.5 + horizontalRange,
                pos.getY() + verticalRange,
                pos.getZ() + 0.5 + horizontalRange
        );

        List<Entity> entities = level.getEntities(null, area);
        for (Entity entity : entities) {
            // Only lift entities that are falling (negative Y velocity) or below the levitator
            if (entity.getDeltaMovement().y < 0.1) {
                Vec3 motion = entity.getDeltaMovement();

                // Apply gentle upward lift, stronger the further below the block they are
                double distBelow = pos.getY() - entity.getY();
                double boost = liftStrength;
                if (distBelow > 0) {
                    // Stronger pull when further below (capped at 2x lift strength)
                    boost = Math.min(liftStrength * 2.0, liftStrength + (distBelow * 0.005));
                }

                entity.setDeltaMovement(motion.x, Math.max(motion.y, boost), motion.z);
                entity.fallDistance = 0.0F; // Prevent fall damage
                entity.hurtMarked = true; // Sync velocity to client

                // For items, extend their lifespan while they're being held up
                // NeoForge adds a public 'lifespan' field to ItemEntity (default 6000 ticks = 5 min)
                if (entity instanceof ItemEntity itemEntity) {
                    itemEntity.lifespan = Math.max(itemEntity.lifespan, itemEntity.getAge() + 1200);
                }
            }
        }
    }

    // ── Client-side Tick (Particles) ──

    public static void clientTick(Level level, BlockPos pos, BlockState state, VoidLevitatorBlockEntity be) {
        if (!state.getValue(VoidLevitatorBlock.ACTIVE)) return;
        if (!Config.LEVITATOR_PARTICLES_ENABLED.get()) return;

        int range = Config.LEVITATOR_BASE_RANGE.get() + (be.augmentLevel * Config.LEVITATOR_RANGE_PER_LEVEL.get());

        // Gentle upward flowing particles within the field
        if (level.random.nextInt(3) == 0) {
            double x = pos.getX() + 0.5 + (level.random.nextDouble() - 0.5) * range * 2;
            double y = pos.getY() - 2 + level.random.nextDouble() * 4;
            double z = pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * range * 2;

            // Light cyan-white particles floating upward
            net.minecraft.core.particles.DustParticleOptions liftDust =
                    new net.minecraft.core.particles.DustParticleOptions(
                            new org.joml.Vector3f(0.7F, 0.85F, 0.95F), 0.8F);
            level.addParticle(liftDust, x, y, z, 0, 0.04, 0);
        }

        // Core glow around the block itself
        if (level.random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8,
                    pos.getY() + 0.5 + level.random.nextDouble() * 0.5,
                    pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8,
                    0, 0.03, 0);
        }

        // At higher augment levels, show the field boundary
        if (be.augmentLevel >= 2 && level.random.nextInt(8) == 0) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double edgeX = pos.getX() + 0.5 + range * Math.cos(angle);
            double edgeZ = pos.getZ() + 0.5 + range * Math.sin(angle);
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    edgeX, pos.getY() + level.random.nextDouble() * 2, edgeZ,
                    0, 0.02, 0);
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

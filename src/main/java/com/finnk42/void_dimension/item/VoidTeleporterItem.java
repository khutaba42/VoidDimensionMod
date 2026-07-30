package com.finnk42.void_dimension.item;

import com.finnk42.void_dimension.init.ModConstants;
import com.finnk42.void_dimension.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

public class VoidTeleporterItem extends Item {

    public VoidTeleporterItem(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("null")
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 15; // 0.75 seconds
    }

    @SuppressWarnings("null")
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @SuppressWarnings("null")
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @SuppressWarnings("null")
    @Override
    public boolean isFoil(ItemStack stack) {
        return Config.ENABLE_TELEPORTER_GLOW.get();
    }

    @SuppressWarnings("null")
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide()) {
            int ticksUsed = this.getUseDuration(stack, entity) - remainingUseDuration;
            double radius = 1.2;

            net.minecraft.core.particles.DustParticleOptions darkVoid =
                new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.15F, 0.15F, 0.15F), 1.0F);
            net.minecraft.core.particles.DustParticleOptions lightVoid =
                new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.95F, 0.95F, 0.95F), 1.0F);

            for (int i = 0; i < 3; i++) {
                double angle = (ticksUsed * 0.25) + (i * (Math.PI * 2.0 / 3.0));
                double x = entity.getX() + radius * Math.cos(angle);
                double y = entity.getY() + 0.1;
                double z = entity.getZ() + radius * Math.sin(angle);

                net.minecraft.core.particles.DustParticleOptions currentColor = (i % 2 == 0) ? darkVoid : lightVoid;
                level.addParticle(currentColor, x, y, z, 0, 0, 0);
            }

            if (remainingUseDuration < 20) {
                level.addParticle(ParticleTypes.END_ROD,
                    entity.getX() + (level.random.nextDouble() - 0.5) * 2,
                    entity.getY() + level.random.nextDouble(),
                    entity.getZ() + (level.random.nextDouble() - 0.5) * 2,
                    0, 0.05, 0);
            }
        }
    }

    // ── Per-Player Spawn Offset ──
    // In multiplayer (when enough players are online), each player gets their own spawn platform
    // based on their UUID. This prevents players from spawning on top of each other.
    private BlockPos getPlayerSpawnPos(ServerPlayer player) {
        int threshold = Config.MULTIPLAYER_PLAYER_THRESHOLD.get();

        // Below the threshold (e.g. solo), everyone shares the default location.
        if (player.getServer().getPlayerCount() < threshold) {
            return new BlockPos(0, 100, 0);
        }

        // Otherwise give each player a deterministic cell keyed to their FULL UUID
        // (independent of who is currently online, so the spot is stable across
        // trips). A 4096x4096 grid makes collisions negligible for any realistic
        // server, and |coord| = 2047 * offset stays inside the world border.
        int offset = Config.MULTIPLAYER_SPAWN_OFFSET.get();
        long h = (player.getUUID().getMostSignificantBits()
                ^ player.getUUID().getLeastSignificantBits()) * 0x9E3779B97F4A7C15L;
        int gridX = (int) (h & 0xFFF) - 2048;          // -2048..2047
        int gridZ = (int) ((h >>> 12) & 0xFFF) - 2048; // -2048..2047

        return new BlockPos(gridX * offset, 100, gridZ * offset);
    }

    @SuppressWarnings("null")
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entityLiving) {
        if (!level.isClientSide() && entityLiving instanceof ServerPlayer player) {
            ServerLevel currentLevel = player.serverLevel();

            // Play the Enderman teleport sound
            currentLevel.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);

            CompoundTag playerData = player.getPersistentData();

            // GOING TO THE VOID
            if (currentLevel.dimension() != ModConstants.VOID_DIMENSION_KEY) {

                // Save coordinates to the PLAYER
                playerData.putInt("VoidReturnX", player.getBlockX());
                playerData.putInt("VoidReturnY", player.getBlockY());
                playerData.putInt("VoidReturnZ", player.getBlockZ());
                playerData.putString("VoidReturnDim", currentLevel.dimension().location().toString());

                ServerLevel voidLevel = player.getServer().getLevel(ModConstants.VOID_DIMENSION_KEY);
                if (voidLevel != null) {
                    // Per-player spawn position
                    BlockPos targetPos = getPlayerSpawnPos(player);
                    BlockPos belowPos = targetPos.below();

                    // Only generate the obsidian if the block below is air or a liquid
                    if (voidLevel.isEmptyBlock(belowPos) || !voidLevel.getFluidState(belowPos).isEmpty()) {
                        voidLevel.setBlockAndUpdate(belowPos, Blocks.OBSIDIAN.defaultBlockState());
                    }

                    // --- THE ANTI-SPLAT FIX ---
                    player.fallDistance = 0.0F;
                    player.setDeltaMovement(Vec3.ZERO);
                    player.hurtMarked = true;
                    // --------------------------

                    DimensionTransition transition = new DimensionTransition(
                            voidLevel,
                            new Vec3(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5),
                            Vec3.ZERO,
                            player.getYRot(),
                            player.getXRot(),
                            DimensionTransition.DO_NOTHING
                    );
                    player.changeDimension(transition);
                }
            }
            // RETURNING FROM THE VOID
            else {
                ServerLevel returnLevel = player.getServer().getLevel(Level.OVERWORLD);

                if (playerData.contains("VoidReturnDim")) {
                    ResourceLocation dimLoc = ResourceLocation.parse(playerData.getString("VoidReturnDim"));
                    ResourceKey<Level> savedDimKey = ResourceKey.create(Registries.DIMENSION, dimLoc);
                    ServerLevel savedLevel = player.getServer().getLevel(savedDimKey);

                    if (savedLevel != null) {
                        returnLevel = savedLevel;
                    }
                }

                if (returnLevel != null) {
                    BlockPos targetPos;
                    if (playerData.contains("VoidReturnX")) {
                        targetPos = new BlockPos(playerData.getInt("VoidReturnX"), playerData.getInt("VoidReturnY"), playerData.getInt("VoidReturnZ"));
                    } else {
                        targetPos = returnLevel.getSharedSpawnPos();
                    }

                    // --- THE ANTI-SPLAT FIX ---
                    player.fallDistance = 0.0F;
                    player.setDeltaMovement(Vec3.ZERO);
                    player.hurtMarked = true;
                    // --------------------------

                    DimensionTransition transition = new DimensionTransition(
                            returnLevel,
                            new Vec3(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5),
                            Vec3.ZERO,
                            player.getYRot(),
                            player.getXRot(),
                            DimensionTransition.DO_NOTHING
                    );
                    player.changeDimension(transition);
                }
            }
        }
        return stack;
    }
}

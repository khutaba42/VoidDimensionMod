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

    // Constructor for the item, takes in the item properties and passes them to the superclass constructor
    public VoidTeleporterItem(Properties properties) {
        super(properties);
    }

    // Set the use duration of using the item (teleporting) to 15 ticks (0.75 seconds)
    @SuppressWarnings("null")
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 15; // 0.75 seconds
    }

    // Set the use animation to the bow animation, which i think is a good fit for a charging teleport item
    @SuppressWarnings("null")
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    // When the player right-clicks with the item, start using it (charging the teleport) and return that the action was successful and consume the item in hand (consuming doesn't mean it will actually be consumed, it just means that the item will be "used" and the use animation will play. We will handle the actual teleportation and any item consumption in the finishUsingItem method.)
    @SuppressWarnings("null")
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    // Makes the item glow in your hand like it's enchanted (Configurable)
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

            // Define Void Colors using RGB floats (0.0 to 1.0)
            // Charcoal Gray (Dark enough to look like the void, light enough to see)
            net.minecraft.core.particles.DustParticleOptions darkVoid = 
                new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.15F, 0.15F, 0.15F), 1.0F);
            
            // Stark White (For high contrast and energy)
            net.minecraft.core.particles.DustParticleOptions lightVoid = 
                new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.95F, 0.95F, 0.95F), 1.0F);

            for (int i = 0; i < 3; i++) {
                double angle = (ticksUsed * 0.25) + (i * (Math.PI * 2.0 / 3.0)); 
                double x = entity.getX() + radius * Math.cos(angle);
                double y = entity.getY() + 0.1;
                double z = entity.getZ() + radius * Math.sin(angle);
                
                // Alternate the colors: 2 points of the triangle will be dark, 1 will be white.
                // This asymmetry makes the ring look unstable and chaotic.
                net.minecraft.core.particles.DustParticleOptions currentColor = (i % 2 == 0) ? darkVoid : lightVoid;
                
                level.addParticle(currentColor, x, y, z, 0, 0, 0);
            }
            
            // The END_ROD particle naturally glows white, making it perfect 
            // for the intense "sparks" right before the teleport triggers.
            if (remainingUseDuration < 20) {
                level.addParticle(ParticleTypes.END_ROD, 
                    entity.getX() + (level.random.nextDouble() - 0.5) * 2, 
                    entity.getY() + level.random.nextDouble(), 
                    entity.getZ() + (level.random.nextDouble() - 0.5) * 2, 
                    0, 0.05, 0);
            }
        }
    }

    @SuppressWarnings("null")
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entityLiving) {
        if (!level.isClientSide() && entityLiving instanceof ServerPlayer player) {
            ServerLevel currentLevel = player.serverLevel();
            
            // Play the Enderman teleport sound exactly where they were standing before they vanish
            currentLevel.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);

            // Get the player's persistent data (Global to the player, not the item!)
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
                    BlockPos targetPos = new BlockPos(0, 100, 0); 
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
                // Default to Overworld if something goes wrong
                ServerLevel returnLevel = player.getServer().getLevel(Level.OVERWORLD);
                
                // Try to read the saved dimension from the player data and load it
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
                    // Read coordinates from the player data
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
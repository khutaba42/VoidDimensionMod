package com.finnk42.void_dimension.event;

import com.finnk42.void_dimension.VoidDimensionMod;
import com.finnk42.void_dimension.init.ModConstants;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Handles game events for the Void Dimension mod.
 *
 * Key behavior: If a player dies in the void dimension, they respawn in the overworld
 * (at their bed or world spawn) instead of respawning inside the void.
 * This prevents players from being permanently stranded if they lose their teleporter.
 */
@EventBusSubscriber(modid = VoidDimensionMod.MODID)
public class ModEvents {

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // Only intercept if the player died (not returning from End)
        if (event.isEndConquered()) return;

        // Check if the player's return dimension was the void (meaning they died there)
        // We check the persistent data because by the time this event fires,
        // the player has already been moved to their respawn point.
        // However, if they were IN the void dimension when they died, we want to
        // make sure they end up in the overworld, not back in the void.

        ServerLevel currentLevel = player.serverLevel();

        // If somehow they respawned in the void dimension (e.g. bed was set there), redirect to overworld
        if (currentLevel.dimension() == ModConstants.VOID_DIMENSION_KEY) {
            ServerLevel overworld = player.getServer().getLevel(Level.OVERWORLD);
            if (overworld != null) {
                BlockPos spawnPos = player.getRespawnPosition();
                if (spawnPos == null || player.getRespawnDimension() == ModConstants.VOID_DIMENSION_KEY) {
                    // No valid non-void respawn point, use world spawn
                    spawnPos = overworld.getSharedSpawnPos();
                }

                player.fallDistance = 0.0F;
                player.setDeltaMovement(Vec3.ZERO);

                DimensionTransition transition = new DimensionTransition(
                        overworld,
                        new Vec3(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5),
                        Vec3.ZERO,
                        player.getYRot(),
                        player.getXRot(),
                        DimensionTransition.DO_NOTHING
                );
                player.changeDimension(transition);
            }
        }
    }
}

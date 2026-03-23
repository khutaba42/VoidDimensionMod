package com.finnk42.void_dimension.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

public class VoidMonolithBlock extends Block {

    // Define the custom state property
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    @SuppressWarnings("null")
    private static final ResourceKey<Level> VOID_DIMENSION_KEY = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("void_dimension", "the_void")
    );

    @SuppressWarnings("null")
    public VoidMonolithBlock(Properties properties) {
        super(properties);
        // Default state when holding it or if something goes wrong is "inactive"
        this.registerDefaultState(this.stateDefinition.any().setValue(ACTIVE, false));
    }

    // Register the state so Minecraft knows it exists
    @SuppressWarnings("null")
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    // Check the dimension BEFORE the block is officially placed to determine its state
    @SuppressWarnings("null")
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        boolean isVoid = level.dimension() == VOID_DIMENSION_KEY;
        return this.defaultBlockState().setValue(ACTIVE, isVoid);
    }

    @SuppressWarnings("null")
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            // Only force-load if the state is ACTIVE
            if (state.getValue(ACTIVE)) {
                ChunkPos chunkPos = new ChunkPos(pos);
                serverLevel.setChunkForced(chunkPos.x, chunkPos.z, true);
            }
        }
    }

    @SuppressWarnings("null")
    @Override
    public void onRemove(BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, BlockState newState, boolean isMoving) {
        // CRITICAL CHECK: Make sure the block is actually being destroyed, 
        // not just changing its state (like turning ACTIVE on/off).
        if (!state.is(newState.getBlock())) {
            
            // Chunk forcing is a Server-side only action
            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                net.minecraft.world.level.ChunkPos chunkPos = new net.minecraft.world.level.ChunkPos(pos);
                
                // Free the resource: tell the server to stop forcing this chunk
                serverLevel.setChunkForced(chunkPos.x, chunkPos.z, false);
                
                // Optional: You can play a sound here so you know the chunk was released
            }
        }
        
        // Always call super so the block actually breaks, drops its item, and updates neighbors
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
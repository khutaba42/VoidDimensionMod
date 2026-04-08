package com.finnk42.void_dimension.block;

import com.finnk42.void_dimension.block.entity.VoidLevitatorBlockEntity;
import com.finnk42.void_dimension.init.ModBlockEntities;
import com.finnk42.void_dimension.init.ModConstants;
import com.mojang.serialization.MapCodec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class VoidLevitatorBlock extends BaseEntityBlock {

    public static final MapCodec<VoidLevitatorBlock> CODEC = simpleCodec(VoidLevitatorBlock::new);

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    @SuppressWarnings("null")
    public VoidLevitatorBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(ACTIVE, false));
    }

    // ── Block State ──

    @SuppressWarnings("null")
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @SuppressWarnings("null")
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL; // BaseEntityBlock defaults to INVISIBLE, so we override
    }

    @SuppressWarnings("null")
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean isVoid = context.getLevel().dimension() == ModConstants.VOID_DIMENSION_KEY;
        return this.defaultBlockState().setValue(ACTIVE, isVoid);
    }

    // ── Block Entity ──

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VoidLevitatorBlockEntity(pos, state);
    }

    @SuppressWarnings("null")
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return createTickerHelper(type, ModBlockEntities.VOID_LEVITATOR_BE.get(), VoidLevitatorBlockEntity::clientTick);
        } else {
            return createTickerHelper(type, ModBlockEntities.VOID_LEVITATOR_BE.get(), VoidLevitatorBlockEntity::serverTick);
        }
    }

    // ── Interaction: Augment with Echo Shards ──

    @SuppressWarnings("null")
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.is(Items.ECHO_SHARD)) {
            if (!level.isClientSide()) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof VoidLevitatorBlockEntity levitatorBE) {
                    if (levitatorBE.addShard()) {
                        // Consume one echo shard
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        // Feedback
                        int d = levitatorBE.getDiameter();
                        level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0F, 1.0F + (levitatorBE.getShardTier() * 0.15F));
                        player.displayClientMessage(
                                Component.literal("Levitator upgraded to tier " + levitatorBE.getShardTier() + " (" + d + "\u00D7" + d + " range)")
                                        .withStyle(ChatFormatting.AQUA), true);
                    } else {
                        player.displayClientMessage(
                                Component.literal("Levitator is at maximum tier")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    // ── Right-click without echo shard: show info ──

    @SuppressWarnings("null")
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof VoidLevitatorBlockEntity levitatorBE) {
                boolean active = state.getValue(ACTIVE);
                int tier = levitatorBE.getShardTier();
                int d = levitatorBE.getDiameter();

                player.displayClientMessage(Component.literal("\u2500\u2500 Void Levitator \u2500\u2500").withStyle(ChatFormatting.AQUA), false);
                player.displayClientMessage(Component.literal("Status: " + (active ? "Active" : "Inactive"))
                        .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);
                player.displayClientMessage(Component.literal("Range Tier: " + tier + "/" + VoidLevitatorBlockEntity.MAX_TIER + " (" + d + "\u00D7" + d + " blocks)")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    // ── Cleanup on break ──

    @SuppressWarnings("null")
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof VoidLevitatorBlockEntity levitatorBE) {
                levitatorBE.releaseAll();
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}

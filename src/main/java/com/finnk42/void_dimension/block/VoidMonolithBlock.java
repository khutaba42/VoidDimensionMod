package com.finnk42.void_dimension.block;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.block.entity.VoidMonolithBlockEntity;
import com.finnk42.void_dimension.init.ModBlockEntities;
import com.finnk42.void_dimension.init.ModConstants;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ChunkPos;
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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class VoidMonolithBlock extends BaseEntityBlock {

    public static final MapCodec<VoidMonolithBlock> CODEC = simpleCodec(VoidMonolithBlock::new);

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    // Define the custom state property
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    // Collision/selection shape roughly matching the obelisk's base + shaft. The
    // model tapers up past the block ceiling (y 16); that upper part is decorative.
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(3, 0, 3, 13, 3, 13),
            Block.box(4, 3, 4, 12, 16, 12));

    @SuppressWarnings("null")
    public VoidMonolithBlock(Properties properties) {
        super(properties);
        // Default state when holding it or if something goes wrong is "inactive"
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
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    // Check the dimension BEFORE the block is officially placed to determine its state
    @SuppressWarnings("null")
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        boolean isVoid = level.dimension() == ModConstants.VOID_DIMENSION_KEY;
        return this.defaultBlockState().setValue(ACTIVE, isVoid);
    }

    // ── Block Entity ──

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VoidMonolithBlockEntity(pos, state);
    }

    @SuppressWarnings("null")
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            // Client-side: particle effects only
            return createTickerHelper(type, ModBlockEntities.VOID_MONOLITH_BE.get(), VoidMonolithBlockEntity::clientTick);
        }
        // Server-side: no tick needed (chunk forcing is event-driven)
        return null;
    }

    // ── Placement: Force-load chunks ──

    @SuppressWarnings("null")
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            if (state.getValue(ACTIVE)) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof VoidMonolithBlockEntity monolithBE) {
                    monolithBE.applyChunkForcing(serverLevel, true);
                }
            }
        }
    }

    // ── Interaction: Augment with Amethyst Shards ──

    @SuppressWarnings("null")
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.is(Items.AMETHYST_SHARD)) {
            if (!level.isClientSide()) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof VoidMonolithBlockEntity monolithBE) {
                    if (monolithBE.augment()) {
                        // Consume one amethyst shard
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        // Feedback
                        level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0F, 0.8F + (monolithBE.getAugmentLevel() * 0.1F));
                        int radius = Config.MONOLITH_BASE_CHUNK_RADIUS.get() + monolithBE.getAugmentLevel();
                        int chunkCount = (radius * 2 + 1) * (radius * 2 + 1);
                        player.displayClientMessage(
                                Component.literal("Monolith augmented to level " + monolithBE.getAugmentLevel() + " (" + chunkCount + " chunks forced)")
                                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                        // Grant the "Crystal Resonance" advancement (impossible-triggered, awarded from code)
                        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                            net.minecraft.advancements.AdvancementHolder advancement = serverPlayer.getServer().getAdvancements()
                                    .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                            com.finnk42.void_dimension.VoidDimensionMod.MODID, "augment_block"));
                            if (advancement != null) {
                                serverPlayer.getAdvancements().award(advancement, "augmented");
                            }
                        }
                    } else {
                        player.displayClientMessage(
                                Component.literal("Monolith is at maximum augmentation")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    // ── Right-click: sneak to de-augment (refund a shard), otherwise show info ──

    @SuppressWarnings("null")
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof VoidMonolithBlockEntity monolithBE) {
                // Sneak + empty hand steps one augment level back down and refunds a shard.
                if (player.isShiftKeyDown()) {
                    if (monolithBE.deAugment()) {
                        if (!player.isCreative()) {
                            ItemStack refund = new ItemStack(Items.AMETHYST_SHARD);
                            if (!player.getInventory().add(refund)) {
                                player.drop(refund, false);
                            }
                        }
                        level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1.0F, 0.8F + (monolithBE.getAugmentLevel() * 0.1F));
                        int r = Config.MONOLITH_BASE_CHUNK_RADIUS.get() + monolithBE.getAugmentLevel();
                        player.displayClientMessage(
                                Component.literal("Monolith de-augmented to level " + monolithBE.getAugmentLevel()
                                        + " (" + ((r * 2 + 1) * (r * 2 + 1)) + " chunks forced)")
                                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                    } else {
                        player.displayClientMessage(Component.literal("Monolith is not augmented")
                                .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.sidedSuccess(level.isClientSide());
                }

                boolean active = state.getValue(ACTIVE);
                int augLevel = monolithBE.getAugmentLevel();
                int radius = Config.MONOLITH_BASE_CHUNK_RADIUS.get() + augLevel;
                int chunkCount = (radius * 2 + 1) * (radius * 2 + 1);

                player.displayClientMessage(Component.literal("── Void Monolith ──").withStyle(ChatFormatting.DARK_PURPLE), false);
                player.displayClientMessage(Component.literal("Status: " + (active ? "Active" : "Inactive"))
                        .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);
                player.displayClientMessage(Component.literal("Augment Level: " + augLevel + "/" + Config.MONOLITH_MAX_AUGMENT_LEVEL.get())
                        .withStyle(ChatFormatting.LIGHT_PURPLE), false);
                if (active) {
                    player.displayClientMessage(Component.literal("Chunks Forced: " + chunkCount + " (" + (radius * 2 + 1) + "x" + (radius * 2 + 1) + ")")
                            .withStyle(ChatFormatting.YELLOW), false);
                    player.displayClientMessage(Component.literal("Position: " + pos.toShortString())
                            .withStyle(ChatFormatting.GRAY), false);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    // ── Cleanup on break: Unforce all chunks ──

    @SuppressWarnings("null")
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        // CRITICAL CHECK: Make sure the block is actually being destroyed,
        // not just changing its state (like turning ACTIVE on/off).
        if (!state.is(newState.getBlock())) {
            if (level instanceof ServerLevel serverLevel) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof VoidMonolithBlockEntity monolithBE) {
                    monolithBE.applyChunkForcing(serverLevel, false);
                    // Refund the amethyst shards invested in augmentation.
                    int invested = monolithBE.getAugmentLevel();
                    if (invested > 0) {
                        popResource(serverLevel, pos, new ItemStack(Items.AMETHYST_SHARD, invested));
                    }
                }
            }
        }

        // Always call super so the block actually breaks, drops its item, and updates neighbors
        super.onRemove(state, level, pos, newState, isMoving);
    }
}

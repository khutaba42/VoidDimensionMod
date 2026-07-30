package com.finnk42.void_dimension.client;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.VoidDimensionMod;
import com.finnk42.void_dimension.block.VoidMonolithBlock;
import com.finnk42.void_dimension.block.entity.VoidMonolithBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Client-only visual aid: right-clicking an active Void Monolith briefly draws a
 * wireframe box around the chunk region it force-loads, held for a few seconds and
 * then faded out. The box is sized from the client-synced augment level plus the
 * (common) config base radius, so on a server with a mismatched config it is only
 * approximate. Purely cosmetic — it never touches the actual chunk forcing.
 */
@EventBusSubscriber(modid = VoidDimensionMod.MODID, value = Dist.CLIENT)
public final class MonolithBoundaryRenderer {

    private MonolithBoundaryRenderer() {}

    private static final int    HOLD_TICKS = 100; // fully visible ~5s after a click
    private static final int    FADE_TICKS = 50;  // then fade over ~2.5s
    private static final double BOX_HEIGHT = 4.0; // outline height, from the monolith's Y upward
    private static final float  RED = 0.62F, GREEN = 0.25F, BLUE = 0.95F; // monolith purple

    // Monolith position -> client game time it was last clicked.
    private static final Map<BlockPos, Long> SHOWN = new HashMap<>();

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide()) return;
        BlockPos pos = event.getPos();
        BlockState state = event.getLevel().getBlockState(pos);
        // Only for a monolith that is actually forcing chunks (active = placed in the void).
        if (state.getBlock() instanceof VoidMonolithBlock && state.getValue(VoidMonolithBlock.ACTIVE)) {
            SHOWN.put(pos.immutable(), event.getLevel().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (SHOWN.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        Iterator<Map.Entry<BlockPos, Long>> it = SHOWN.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Long> entry = it.next();
            long elapsed = now - entry.getValue();
            if (elapsed < 0 || elapsed > HOLD_TICKS + FADE_TICKS) {
                it.remove();
                continue;
            }

            BlockPos pos = entry.getKey();
            BlockState state = mc.level.getBlockState(pos);
            if (!(state.getBlock() instanceof VoidMonolithBlock) || !state.getValue(VoidMonolithBlock.ACTIVE)) {
                it.remove(); // block broken / deactivated → stop showing
                continue;
            }

            int augment = 0;
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (be instanceof VoidMonolithBlockEntity monolith) {
                augment = monolith.getAugmentLevel();
            }
            int radius = Config.MONOLITH_BASE_CHUNK_RADIUS.get() + augment;

            float alpha = elapsed <= HOLD_TICKS
                    ? 1.0F
                    : 1.0F - (float) (elapsed - HOLD_TICKS) / FADE_TICKS;

            ChunkPos center = new ChunkPos(pos);
            ChunkPos minChunk = new ChunkPos(center.x - radius, center.z - radius);
            ChunkPos maxChunk = new ChunkPos(center.x + radius, center.z + radius);
            double minX = minChunk.getMinBlockX();
            double minZ = minChunk.getMinBlockZ();
            double maxX = maxChunk.getMaxBlockX() + 1.0;
            double maxZ = maxChunk.getMaxBlockZ() + 1.0;
            double minY = pos.getY();
            double maxY = minY + BOX_HEIGHT;

            LevelRenderer.renderLineBox(poseStack, lines,
                    minX, minY, minZ, maxX, maxY, maxZ,
                    RED, GREEN, BLUE, alpha);
        }

        poseStack.popPose();
        buffer.endBatch(RenderType.lines());
    }
}

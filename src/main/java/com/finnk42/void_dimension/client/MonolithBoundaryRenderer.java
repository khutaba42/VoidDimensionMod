package com.finnk42.void_dimension.client;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.VoidDimensionMod;
import com.finnk42.void_dimension.block.VoidMonolithBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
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
 * Client-only visual aid: a wireframe box around the chunk region a Void Monolith
 * force-loads.
 *
 * <p>Behaviour depends on the "Force-Area Outline Time" config (seconds):
 * <ul>
 *   <li><b>&gt; 0</b> — right-clicking an active monolith shows the box for that many
 *       seconds, then it fades out.</li>
 *   <li><b>0</b> — every active monolith always shows its box (never fades).</li>
 * </ul>
 *
 * The box is only a footprint marker: it is drawn a few blocks tall for readability,
 * whereas the actual force-loading covers the entire chunk column. Purely cosmetic —
 * it never touches the real chunk forcing.
 */
@EventBusSubscriber(modid = VoidDimensionMod.MODID, value = Dist.CLIENT)
public final class MonolithBoundaryRenderer {

    private MonolithBoundaryRenderer() {}

    private static final int    FADE_TICKS  = 40;  // fade-out length once the hold expires
    private static final int    STALE_TICKS = 40;  // forget a monolith unseen for this long
    private static final double BOX_HEIGHT  = 4.0; // outline height (cosmetic; forcing is full-column)
    private static final float  RED = 0.62F, GREEN = 0.25F, BLUE = 0.95F, MAX_ALPHA = 0.9F;

    // Active monoliths that reported in via clientTick: pos -> {augmentLevel, lastSeenGameTime}.
    private static final Map<BlockPos, long[]> ACTIVE = new HashMap<>();
    // Click-triggered previews (timed mode): pos -> game time of the click.
    private static final Map<BlockPos, Long> CLICKED = new HashMap<>();

    /** Called each client tick from an active monolith's block entity. */
    public static void registerActive(BlockPos pos, int augmentLevel, long gameTime) {
        ACTIVE.put(pos.immutable(), new long[]{augmentLevel, gameTime});
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide()) return;
        BlockPos pos = event.getPos();
        BlockState state = event.getLevel().getBlockState(pos);
        if (state.getBlock() instanceof VoidMonolithBlock && state.getValue(VoidMonolithBlock.ACTIVE)) {
            CLICKED.put(pos.immutable(), event.getLevel().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();

        // Forget monoliths we haven't heard from recently (chunk unloaded / broken).
        ACTIVE.entrySet().removeIf(e -> now - e.getValue()[1] > STALE_TICKS);
        if (ACTIVE.isEmpty()) {
            CLICKED.clear();
            return;
        }

        int displaySeconds = Config.MONOLITH_BOUNDARY_SECONDS.get();

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        if (displaySeconds <= 0) {
            // Always-on: outline every active monolith, never fading.
            CLICKED.clear();
            for (Map.Entry<BlockPos, long[]> e : ACTIVE.entrySet()) {
                if (now - e.getValue()[1] <= 2) {
                    drawBox(poseStack, lines, e.getKey(), (int) e.getValue()[0], MAX_ALPHA);
                }
            }
        } else {
            // Timed preview: only monoliths clicked within the window, fading out.
            int hold = displaySeconds * 20;
            Iterator<Map.Entry<BlockPos, Long>> it = CLICKED.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<BlockPos, Long> c = it.next();
                long elapsed = now - c.getValue();
                long[] info = ACTIVE.get(c.getKey());
                if (elapsed < 0 || elapsed > hold + FADE_TICKS || info == null || now - info[1] > 2) {
                    it.remove();
                    continue;
                }
                float fade = elapsed <= hold ? 1.0F : 1.0F - (float) (elapsed - hold) / FADE_TICKS;
                drawBox(poseStack, lines, c.getKey(), (int) info[0], fade * MAX_ALPHA);
            }
        }

        poseStack.popPose();
        buffer.endBatch(RenderType.lines());
    }

    private static void drawBox(PoseStack poseStack, VertexConsumer lines, BlockPos pos, int augment, float alpha) {
        int radius = Config.MONOLITH_BASE_CHUNK_RADIUS.get() + augment;
        ChunkPos center = new ChunkPos(pos);
        ChunkPos minChunk = new ChunkPos(center.x - radius, center.z - radius);
        ChunkPos maxChunk = new ChunkPos(center.x + radius, center.z + radius);
        double minX = minChunk.getMinBlockX();
        double minZ = minChunk.getMinBlockZ();
        double maxX = maxChunk.getMaxBlockX() + 1.0;
        double maxZ = maxChunk.getMaxBlockZ() + 1.0;
        double minY = pos.getY();
        double maxY = minY + BOX_HEIGHT;
        LevelRenderer.renderLineBox(poseStack, lines, minX, minY, minZ, maxX, maxY, maxZ, RED, GREEN, BLUE, alpha);
    }
}

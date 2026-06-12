package com.finnk42.void_dimension.client;

import com.finnk42.void_dimension.Config;
import com.finnk42.void_dimension.VoidDimensionMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;

/**
 * Draws a wireframe box around each active levitator field so players can
 * see exactly where the net ends — one block tall, sitting on the net
 * plane, in the levitator's signature cyan.
 *
 * Toggleable in-game: Mods -> Void Dimension -> Config -> Levitator ->
 * "Show Field Boundary".
 */
@EventBusSubscriber(modid = VoidDimensionMod.MODID, value = Dist.CLIENT)
public final class LevitatorBoundaryRenderer {

    private LevitatorBoundaryRenderer() {}

    private static final double BOUNDARY_HEIGHT = 1.0;  // wall band height above the net plane
    private static final double RENDER_DISTANCE = 192;  // skip fields whose edge is further than this

    // Levitator cyan (matches the field particles)
    private static final float RED = 0.35F, GREEN = 0.9F, BLUE = 1.0F, ALPHA = 0.9F;

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (!Config.LEVITATOR_SHOW_BOUNDARY.get()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        List<LevitatorClientHandler.FieldInfo> fields =
                LevitatorClientHandler.activeFields(mc.level.getGameTime());
        if (fields.isEmpty()) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        for (LevitatorClientHandler.FieldInfo f : fields) {
            if (Math.abs(f.cx() - cam.x) > f.range() + RENDER_DISTANCE
                    || Math.abs(f.cz() - cam.z) > f.range() + RENDER_DISTANCE) continue;

            LevelRenderer.renderLineBox(poseStack, lines,
                    f.cx() - f.range(), f.netY(), f.cz() - f.range(),
                    f.cx() + f.range(), f.netY() + BOUNDARY_HEIGHT, f.cz() + f.range(),
                    RED, GREEN, BLUE, ALPHA);
        }

        poseStack.popPose();
        buffer.endBatch(RenderType.lines());
    }
}

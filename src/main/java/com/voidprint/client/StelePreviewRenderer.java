package com.voidprint.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.voidprint.Voidprint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 把「预览」登记的包围盒画成世界线框（与虚空石碑同一套做法）：
 * 取事件里的 PoseStack、平移 {@code -camera}，再调用原版 {@link LevelRenderer#renderLineBox}。
 *
 * <p>线框是整个世界坐标的盒子，绑定后固定不动，转身/移动都不会跟着转。
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = Voidprint.MODID, value = Dist.CLIENT)
public final class StelePreviewRenderer {
    private StelePreviewRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || StelePreview.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.renderBuffers() == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        if (pose == null) {
            return;
        }
        var buffers = minecraft.renderBuffers().bufferSource();
        var consumer = buffers.getBuffer(RenderType.lines());
        var camera = event.getCamera().getPosition();

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (AABB box : StelePreview.bounds()) {
            LevelRenderer.renderLineBox(pose, consumer, box, 1.0F, 0.42F, 0.26F, 1.0F);
            AABB floor = new AABB(box.minX, box.minY + 0.02, box.minZ, box.maxX, box.minY + 0.02, box.maxZ);
            LevelRenderer.renderLineBox(pose, consumer, floor, 0.85F, 0.70F, 0.36F, 1.0F);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        StelePreview.clear();
    }
}

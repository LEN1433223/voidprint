package com.voidprint.client;

import com.voidprint.Voidprint;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 客户端事件：只放界面自测钩子（预览渲染器自己注册在 {@link StelePreviewRenderer}）。 */
@EventBusSubscriber(modid = Voidprint.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        UiTestHook.tick();
        ClientAssetCheck.tick();
    }
}

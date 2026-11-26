package com.voidprint.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** 客户端界面入口（只在物理客户端加载）。 */
@OnlyIn(Dist.CLIENT)
public final class ClientScreens {
    private ClientScreens() {
    }

    public static void openStele(BlockPos pos) {
        Minecraft.getInstance().setScreen(new SteleScreen(pos));
    }
}

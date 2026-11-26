package com.voidprint.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** 石碑面板上的按钮：焦黑底 + 烬色文字，贴合底图里的凹槽。 */
@OnlyIn(Dist.CLIENT)
final class SteleButton extends Button {
    private static final int COLOR_BASE = 0xCC2A0B0E;
    private static final int COLOR_HOVER = 0xEE4A1216;
    private static final int COLOR_DISABLED = 0xCC160708;
    private static final int TEXT = 0xFFE6B9BB;
    private static final int TEXT_DISABLED = 0xFF6E5658;

    SteleButton(int x, int y, int width, int height, Component label, Runnable onPress) {
        super(x, y, width, height, label, button -> onPress.run(), DEFAULT_NARRATION);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int background = !this.active ? COLOR_DISABLED
                : (this.isHoveredOrFocused() ? COLOR_HOVER : COLOR_BASE);
        graphics.fill(getX(), getY(), getX() + this.width, getY() + this.height, background);
        graphics.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, getMessage(),
                getX() + this.width / 2, getY() + (this.height - 8) / 2 + 1,
                this.active ? TEXT : TEXT_DISABLED);
    }
}

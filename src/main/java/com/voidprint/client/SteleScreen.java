package com.voidprint.client;

import com.voidprint.Voidprint;
import com.voidprint.blueprint.BlueprintHeader;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.net.SteleBuildPayload;
import com.voidprint.stele.RitualSteleBlockEntity;
import com.voidprint.stele.SteleRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 仪式石碑面板（176×100）：与虚空石碑同款底图、同款两个选项。
 *
 * <ul>
 *   <li><b>预览</b>：客户端把建筑包围盒画成世界线框，{@code previewSeconds} 秒后消失；</li>
 *   <li><b>成型</b>：服务端按石碑位置/朝向一次建完。</li>
 * </ul>
 *
 * <p>蓝图缺失时底行红字说明原因，两个按钮禁用并带 tooltip —— 不再出现"点了没反应"。
 */
@OnlyIn(Dist.CLIENT)
public final class SteleScreen extends Screen {
    private static final int PANEL_W = 176;
    private static final int PANEL_H = 100;
    private static final int COLOR_TITLE = 0xFFE6B9BB;
    private static final int COLOR_DIM = 0xFFA08688;
    private static final int COLOR_ERROR = 0xFFFF6A5A;
    private static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath(
            Voidprint.MODID, "textures/gui/stele_panel.png");

    private final BlockPos pos;
    private String blueprintId = RitualSteleBlockEntity.DEFAULT_BLUEPRINT;
    private BlueprintHeader blueprint;
    private int left;
    private int top;

    public SteleScreen(BlockPos pos) {
        super(Component.translatable("block.voidprint.ritual_stele"));
        this.pos = pos.immutable();
    }

    private Component titleFor(BlockPos pos) {
        if (this.minecraft != null && this.minecraft.level != null) {
            var state = this.minecraft.level.getBlockState(pos);
            if (!state.isAir()) {
                return state.getBlock().getName();
            }
        }
        return this.getTitle();
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        if (this.minecraft != null && this.minecraft.level != null) {
            this.blueprintId = StelePreview.blueprintIdOf(this.pos, this.minecraft.level.getBlockState(this.pos));
        }
        this.blueprint = BlueprintLibrary.header(this.blueprintId);

        SteleButton preview = new SteleButton(this.left + 15, this.top + 27, 146, 20,
                Component.translatable("gui.voidprint.stele.preview"),
                () -> StelePreview.toggle(this.pos));
        preview.active = this.blueprint != null;
        if (this.blueprint == null) {
            preview.setTooltip(Tooltip.create(
                    Component.translatable("message.voidprint.panel_missing_blueprint", this.blueprintId)));
        }

        SteleButton build = new SteleButton(this.left + 15, this.top + 53, 146, 20,
                Component.translatable("gui.voidprint.stele.build"),
                () -> PacketDistributor.sendToServer(new SteleBuildPayload(this.pos)));
        build.active = this.blueprint != null && this.minecraft != null && this.minecraft.getConnection() != null;
        if (this.blueprint == null) {
            build.setTooltip(Tooltip.create(
                    Component.translatable("message.voidprint.panel_missing_blueprint", this.blueprintId)));
        } else if (this.minecraft == null || this.minecraft.getConnection() == null) {
            build.setTooltip(Tooltip.create(Component.translatable("message.voidprint.no_connection")));
        }

        addRenderableWidget(preview);
        addRenderableWidget(build);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(PANEL, this.left, this.top, 0.0F, 0.0F, PANEL_W, PANEL_H, PANEL_W, PANEL_H);
        graphics.drawString(this.font, titleFor(this.pos), this.left + 26, this.top + 5, COLOR_TITLE, false);
        for (Renderable renderable : this.renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTick);
        }
        graphics.drawString(this.font, Component.literal(infoLine()), this.left + 16, this.top + 79,
                this.blueprint == null ? COLOR_ERROR : COLOR_DIM, false);
    }

    private String infoLine() {
        if (this.blueprint == null) {
            return Component.translatable("message.voidprint.panel_missing_blueprint", this.blueprintId).getString();
        }
        return this.blueprintId + "  " + this.blueprint.sizeX() + "×"
                + this.blueprint.sizeY() + "×" + this.blueprint.sizeZ();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

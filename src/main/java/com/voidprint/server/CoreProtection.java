package com.voidprint.server;

import com.voidprint.core.MagicCoreBlock;
import com.voidprint.stone.RitualStoneBlock;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 不可破坏方块保护：拦截一切玩家破坏（含创造模式直接破坏）。
 *
 * <p>涉及两类方块：
 * <ul>
 *   <li>三枚魔能核心（{@link MagicCoreBlock}）——提示"魔能核心不可破坏"；</li>
 *   <li>七种仪式之石（{@link RitualStoneBlock}）——提示"仪式之石不可破坏"。</li>
 * </ul>
 *
 * <p>方块属性已是 {@code strength(-1, 3_600_000)}（生存不可破坏、抗爆、活塞推不动），
 * 这里再挡一层 {@link BlockEvent.BreakEvent}；管理员仍可用 {@code /setblock}、{@code /fill} 移除。
 */
public final class CoreProtection {
    private CoreProtection() {
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        String key;
        if (event.getState().getBlock() instanceof MagicCoreBlock) {
            key = "message.voidprint.core_unbreakable";
        } else if (event.getState().getBlock() instanceof RitualStoneBlock) {
            key = "message.voidprint.stone_unbreakable";
        } else {
            return;
        }
        event.setCanceled(true);
        if (event.getPlayer() != null) {
            event.getPlayer().displayClientMessage(Component.translatable(key), true);
        }
    }
}

package com.voidprint.stele;

/**
 * 一座仪式石碑的规格：方块 id、默认绑定的蓝图、方块光照。
 *
 * <p>这是"加一座新石碑"的唯一数据入口：在 {@link SteleCatalog#SPECS} 里加一行，
 * 方块 / 物品 / 方块实体 / 创造页 / 面板 / 预览 / 成型 全部自动跟上（资源由 {@code newStele} 生成）。
 *
 * <p>纯数据，不依赖 Minecraft 类，命令行工具（{@code verifySteles} / {@code probeBlueprint}）可直接使用。
 */
public record SteleSpec(String blockId, String blueprintId, int light) {
    public SteleSpec {
        if (blockId == null || !blockId.matches("[a-z0-9_]{1,48}")) {
            throw new IllegalArgumentException("invalid stele block id: " + blockId);
        }
        if (blueprintId == null || !blueprintId.matches("[a-z0-9_]{1,48}")) {
            throw new IllegalArgumentException("invalid blueprint id for " + blockId + ": " + blueprintId);
        }
        if (light < 0 || light > 15) {
            throw new IllegalArgumentException("light out of range for " + blockId + ": " + light);
        }
    }

    public String translationKey() {
        return "block.voidprint." + blockId;
    }
}

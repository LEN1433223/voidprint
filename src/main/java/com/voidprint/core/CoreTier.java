package com.voidprint.core;

/**
 * 三种核心的等级：冠位 &gt; 色位 &gt; 典位。
 *
 * <p>三枚核心都是**不可破坏**的（方块属性 {@code strength(-1, 3_600_000)} + 破坏事件拦截），
 * 等级只决定光照与粒子表现（见 {@link MagicCoreBlock#animateTick}）。
 */
public enum CoreTier {
    /** 冠位核心：最高阶，白热星核 + 金冠环。 */
    CROWN("crown_core", 15),
    /** 色位核心：中阶，青蓝宝石核 + 银色星盘环。 */
    CHROMA("chroma_core", 12),
    /** 典位核心：低阶，琥珀晶核 + 黄铜典籍环。 */
    CODEX("codex_core", 9);

    private final String blockId;
    private final int light;

    CoreTier(String blockId, int light) {
        this.blockId = blockId;
        this.light = light;
    }

    public String blockId() {
        return blockId;
    }

    public int light() {
        return light;
    }
}

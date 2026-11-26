package com.voidprint.core;

import java.util.List;

/**
 * 三种魔能核心的声明式清单（纯数据，命令行工具可直接用）。
 *
 * <p>贴图是 32×32、12 帧循环的动画条（{@code <id>.png} + {@code <id>.png.mcmeta}），
 * 由 {@code tools/gen_cores.py} 生成；方块本体是 {@link MagicCoreBlock}，另有常驻粒子与光晕。
 */
public final class CoreCatalog {
    public static final List<CoreTier> TIERS = List.of(CoreTier.CROWN, CoreTier.CHROMA, CoreTier.CODEX);

    private CoreCatalog() {
    }

    public static List<String> blockIds() {
        return TIERS.stream().map(CoreTier::blockId).toList();
    }
}

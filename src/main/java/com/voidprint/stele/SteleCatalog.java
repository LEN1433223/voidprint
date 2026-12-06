package com.voidprint.stele;

import java.util.List;
import java.util.Optional;

/**
 * 全部仪式石碑的声明式清单 —— **加石碑只改这里一行**。
 *
 * <p>{@code ModBlocks} 依此注册方块 / 物品 / 方块实体，{@code ModCreativeTab} 依此填充创造页，
 * 启动自检与构建期检查（{@code verifySteles}）依此校验资源与蓝图。
 */
public final class SteleCatalog {
    public static final List<SteleSpec> SPECS = List.of(
            // 沉釜熬炼仪式群
            new SteleSpec("ritual_stele", "aurora_sanctum", 7),
            // 回响召名仪式
            new SteleSpec("echo_stele", "lilac_sanctum", 8),
            // 亡者名册仪式
            new SteleSpec("codex_stele", "ivory_codex", 8),
            // 燔祭献火仪式
            new SteleSpec("pyre_stele", "pyre_offering", 7),
            // 苦艾浸渍仪式
            new SteleSpec("porcelain_stele", "moon_porcelain", 8),
            // 长明守火仪式
            new SteleSpec("aurea_stele", "aurea", 8),
            // 魔渊仪式（存档「魔渊塔」提取）
            new SteleSpec("abyss_stele", "abyss_tower", 10),
            // 刻咒仪式（「天顶仪冕」存档提取，ritual 模组方块已迁移）
            new SteleSpec("curse_stele", "zenith_crown", 12),
            // 魔法竞技场（「霜曜圣环」存档 → structure nbt → 蓝图；aureole 模组方块已迁移）
            new SteleSpec("arena_stele", "frostlight_arena", 12)
    );

    private SteleCatalog() {
    }

    public static Optional<SteleSpec> byBlockId(String blockId) {
        return SPECS.stream().filter(spec -> spec.blockId().equals(blockId)).findFirst();
    }

    public static Optional<SteleSpec> byBlueprintId(String blueprintId) {
        return SPECS.stream().filter(spec -> spec.blueprintId().equals(blueprintId)).findFirst();
    }

    public static List<String> blockIds() {
        return SPECS.stream().map(SteleSpec::blockId).toList();
    }
}

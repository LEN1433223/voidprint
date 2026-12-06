package com.voidprint.migrate;

import java.util.List;

/**
 * 所有"原模组建筑方块迁移"的声明式清单 —— 加一个已迁移的命名空间只改这里一行。
 *
 * <p>同名命名空间的多个原模组合并到同一份材质表；注册前会检测重名，冲突直接启动失败而不是静默覆盖。
 */
public final class MigrationCatalog {
    public static final List<Migration.Spec> ALL = List.of(
            // 沉釜熬炼仪式群
            new Migration.Spec("aurorasanctum", "/materials/aurorasanctum.tsv",
                    "itemGroup.aurorasanctum.construction", "ice_tip"),
            // 回响召名仪式
            new Migration.Spec("lilac_sanctum", "/materials/lilac_sanctum.tsv", null, null),
            // 亡者名册仪式
            new Migration.Spec("ivorycodex", "/materials/ivorycodex.tsv", null, null),
            // 燔祭献火仪式
            new Migration.Spec("lilacsanctum", "/materials/lilacsanctum.tsv", null, null),
            // 苦艾浸渍仪式
            new Migration.Spec("moonporcelain", "/materials/moonporcelain.tsv", null, null),
            // 长明守火仪式
            new Migration.Spec("aureate", "/materials/aureate.tsv", null, null),
            // 刻咒仪式（天顶仪冕；含 ritual:sanctum 空域维度）
            new Migration.Spec("ritual", "/materials/ritual.tsv", null, null),
            // 魔法竞技场（霜曜圣环 Frostlight Aureole；原模组带独立创造页 itemGroup.aureole.materials）
            new Migration.Spec("aureole", "/materials/aureole.tsv",
                    "itemGroup.aureole.materials", "luminous_heart")
    );

    private MigrationCatalog() {
    }
}

package com.voidprint.migrate;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/**
 * 建筑方块属性档案：把每个原始模组类里那段 {@code Properties} 链固化成常量。
 *
 * <p>档案来自各原模组的源码或字节码（{@code javap -c} 实测）：
 *
 * <pre>
 * AURORA            strength(1.5,6.0)  STONE                              light（仅 &gt;0 时设置）
 * LILAC_SANCTUM     strength(1.8,6.0)  STONE                              light + requiresCorrectToolForDrops
 * IVORY_CODEX       strength(1.5,6.0)  STONE                              light
 * LILACSANCTUM_PYRE strength(1.45,6.0) light&gt;0  ? AMETHYST : STONE       light
 * MOON_PORCELAIN    strength(1.75,6.0) STONE                              light
 * AUREATE           strength(1.5,6.0)  light&gt;0  ? AMETHYST : STONE       light
 * RITUAL            strength(1.3,6.0)  mapColor TERRACOTTA_WHITE          light（始终设置；发光来自模型 neoforge_data）
 * </pre>
 */
public enum BlockProfile {
    AURORA(1.5F, 6.0F, false, -1, -1, false, null),
    LILAC_SANCTUM(1.8F, 6.0F, true, -1, -1, true, null),
    IVORY_CODEX(1.5F, 6.0F, false, -1, -1, true, null),
    LILACSANCTUM_PYRE(1.45F, 6.0F, false, 1, -1, true, null),
    MOON_PORCELAIN(1.75F, 6.0F, false, -1, -1, true, null),
    AUREATE(1.5F, 6.0F, false, 1, -1, true, null),
    /** 天顶仪冕（{@code ritual}）：{@code mapColor(TERRACOTTA_WHITE).strength(1.3F, 6F)} + 始终设置光照。 */
    RITUAL(1.3F, 6.0F, false, -1, -1, true, MapColor.TERRACOTTA_WHITE),
    /** 霜曜圣环（{@code aureole} 竞技场）不发光材料：{@code mapColor(QUARTZ).strength(1.75F, 6F)} + STONE 音效。 */
    AUREOLE_ARENA(1.75F, 6.0F, false, -1, -1, true, MapColor.QUARTZ),
    /**
     * 霜曜圣环发光材料（11 种）：原模组 {@code mapColor(ICE)} + {@code SoundType.AMETHYST} + 始终设置光照；
     * 发光效果来自模型里的 {@code neoforge_data.block_light}，属性侧与源码一致（不自发光）。
     */
    AUREOLE_ARENA_LIT(1.75F, 6.0F, false, 1, -1, true, MapColor.ICE);

    private final float destroyTime;
    private final float explosionResistance;
    private final boolean requiresCorrectTool;
    /** 光照达到该值时使用 {@link SoundType#AMETHYST}；-1 表示永远 STONE。 */
    private final int amethystFromLight;
    /** 光照达到该值时启用自发光渲染；-1 表示永不自发光。 */
    private final int emissiveFromLight;
    private final boolean alwaysSetLight;
    private final MapColor mapColor;

    BlockProfile(float destroyTime, float explosionResistance, boolean requiresCorrectTool,
                 int amethystFromLight, int emissiveFromLight, boolean alwaysSetLight, MapColor mapColor) {
        this.destroyTime = destroyTime;
        this.explosionResistance = explosionResistance;
        this.requiresCorrectTool = requiresCorrectTool;
        this.amethystFromLight = amethystFromLight;
        this.emissiveFromLight = emissiveFromLight;
        this.alwaysSetLight = alwaysSetLight;
        this.mapColor = mapColor;
    }

    /** 按原模组完全相同的顺序拼出属性。 */
    public BlockBehaviour.Properties properties(int light) {
        final int fixedLight = Math.max(0, Math.min(15, light));
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of();
        if (mapColor != null) {
            properties = properties.mapColor(mapColor);
        }
        properties = properties
                .strength(destroyTime, explosionResistance)
                .sound(amethystFromLight >= 0 && fixedLight >= amethystFromLight
                        ? SoundType.AMETHYST : SoundType.STONE);
        if (alwaysSetLight || fixedLight > 0) {
            properties = properties.lightLevel(state -> fixedLight);
        }
        if (requiresCorrectTool) {
            properties = properties.requiresCorrectToolForDrops();
        }
        if (emissiveFromLight >= 0 && fixedLight >= emissiveFromLight) {
            properties = properties.emissiveRendering((state, level, pos) -> true);
        }
        return properties;
    }
}

package com.voidprint.migrate;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** 迁移方块的实现类型：普通方块 / 柱状方块（{@code axis} 属性）/ 透明方块（不挡光、不挡视线）。 */
public enum BlockKind {
    /** 普通 {@link Block}。 */
    BLOCK,
    /** {@link RotatedPillarBlock}：方块状态带 {@code axis=x|y|z}。 */
    PILLAR,
    /** {@link TransparentBlock} + {@code noOcclusion()}：用于水晶/光柱这类半透明方块。 */
    TRANSPARENT;

    public Block create(BlockBehaviour.Properties properties) {
        return switch (this) {
            case PILLAR -> new RotatedPillarBlock(properties);
            case TRANSPARENT -> new TransparentBlock(properties.noOcclusion());
            case BLOCK -> new Block(properties);
        };
    }
}

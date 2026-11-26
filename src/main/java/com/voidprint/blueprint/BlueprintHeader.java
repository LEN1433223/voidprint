package com.voidprint.blueprint;

/**
 * 蓝图的"头部信息"：只包含尺寸 / 锚点 / 方块数 / 调色板规模，不含任何 section 数据。
 *
 * <p>面板、投影框、尺寸同步、列表命令都只需要这些字段，用它可以避免把几十 MB 的 section
 * 数据读进内存（v2 格式把头部放在 deflate 流之前，读取是 O(1) 的几百字节 I/O）。
 */
public record BlueprintHeader(
        String id,
        String displayName,
        int sizeX,
        int sizeY,
        int sizeZ,
        int anchorX,
        int anchorZ,
        int blockCount,
        int paletteSize,
        int sectionCount) {

    public int volume() {
        return sizeX * sizeY * sizeZ;
    }
}

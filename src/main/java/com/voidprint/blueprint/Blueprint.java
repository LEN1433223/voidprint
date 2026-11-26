package com.voidprint.blueprint;

import java.util.BitSet;
import java.util.List;

/**
 * 一个已解码的建筑蓝图。
 *
 * <p>坐标约定：局部坐标 {@code (x, y, z)}，其中 {@code 0 <= x < sizeX} 等；{@code y = 0} 是建筑最低层。
 * 正面为局部 {@code -Z}（即 {@code z = 0} 那一侧）。
 *
 * <p>锚点 {@code (anchorX, 0, anchorZ)} 是"建筑最底层的正中间的最外围"这一格在蓝图局部坐标中的位置。
 * 放置时锚点所在的世界方块就是绑定方块本身，蓝图 {@code y = 0} 层位于绑定方块正上方一格。
 *
 * <p>存储按 16³ section 分块、每节独立调色板，因此 97% 的节只需要 4 bit/格，
 * 整座 380 万方块的建筑约 6–8 MB 原始数据。
 */
public final class Blueprint {
    /** 单边最大尺寸。 */
    public static final int MAX_DIMENSION = 4096;
    /** 最大非空气方块数，防止恶意/损坏文件撑爆内存。 */
    public static final int MAX_BLOCKS = 10_000_000;
    /** section 边长。 */
    public static final int SECTION_SIZE = 16;
    /** 每节格数。 */
    public static final int SECTION_VOLUME = SECTION_SIZE * SECTION_SIZE * SECTION_SIZE;

    private final String id;
    private final String displayName;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int anchorX;
    private final int anchorZ;
    private final int blockCount;

    private final List<String> palette;
    private final boolean[] paletteAir;
    private final int gridX;
    private final int gridY;
    private final int gridZ;
    private final BitSet present;
    private final BlueprintSection[] sections;

    Blueprint(String id, String displayName, int sizeX, int sizeY, int sizeZ,
              int anchorX, int anchorZ, int blockCount,
              List<String> palette, boolean[] paletteAir,
              int gridX, int gridY, int gridZ, BitSet present, BlueprintSection[] sections) {
        this.id = id;
        this.displayName = displayName;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.anchorX = anchorX;
        this.anchorZ = anchorZ;
        this.blockCount = blockCount;
        this.palette = List.copyOf(palette);
        this.paletteAir = paletteAir;
        this.gridX = gridX;
        this.gridY = gridY;
        this.gridZ = gridZ;
        this.present = present;
        this.sections = sections;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public int sizeX() {
        return sizeX;
    }

    public int sizeY() {
        return sizeY;
    }

    public int sizeZ() {
        return sizeZ;
    }

    public int anchorX() {
        return anchorX;
    }

    public int anchorZ() {
        return anchorZ;
    }

    public int blockCount() {
        return blockCount;
    }

    public List<String> palette() {
        return palette;
    }

    public int gridX() {
        return gridX;
    }

    public int gridY() {
        return gridY;
    }

    public int gridZ() {
        return gridZ;
    }

    public BlueprintSection[] sections() {
        return sections;
    }

    public int sectionIndex(int sx, int sy, int sz) {
        return (sy * gridX + sx) * gridZ + sz;
    }

    public BlueprintSection section(int sx, int sy, int sz) {
        if (sx < 0 || sy < 0 || sz < 0 || sx >= gridX || sy >= gridY || sz >= gridZ) {
            return null;
        }
        return sections[sectionIndex(sx, sy, sz)];
    }

    public BlueprintSection sectionByLinear(int linear) {
        return sections[linear];
    }

    /** 该节在此蓝图中是否存在（即是否有非空气内容）。 */
    public boolean hasSection(int linear) {
        return sections[linear] != null;
    }

    /** 局部坐标处的全局调色板索引；越界/空节返回 -1。 */
    public int paletteIndexAt(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ) {
            return -1;
        }
        BlueprintSection section = section(x >> 4, y >> 4, z >> 4);
        return section == null ? -1 : section.get(BlueprintSection.localIndex(x & 15, y & 15, z & 15));
    }

    /** 局部坐标是否为"实心"（非空气且存在），用于投影的面剔除。 */
    public boolean solid(int x, int y, int z) {
        int index = paletteIndexAt(x, y, z);
        return index >= 0 && !paletteAir[index];
    }

    public boolean air(int paletteIndex) {
        return paletteIndex < 0 || paletteAir[paletteIndex];
    }

    public String stateKey(int paletteIndex) {
        return palette.get(paletteIndex);
    }

    /** 头部信息（尺寸 / 锚点 / 方块数 / 调色板规模），不含 section 数据。 */
    public BlueprintHeader header() {
        int sectionCount = 0;
        for (BlueprintSection section : sections) {
            if (section != null) {
                sectionCount++;
            }
        }
        return new BlueprintHeader(id, displayName, sizeX, sizeY, sizeZ, anchorX, anchorZ,
                blockCount, palette.size(), sectionCount);
    }

    public long payloadBytesEstimate() {
        long bytes = 0;
        for (BlueprintSection section : sections) {
            if (section != null) {
                bytes += 8L + section.paletteLength() * 2L + (long) section.packedLengths() * 8L;
            }
        }
        return bytes;
    }
}

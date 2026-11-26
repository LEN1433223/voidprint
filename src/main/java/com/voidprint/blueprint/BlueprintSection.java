package com.voidprint.blueprint;

/**
 * 蓝图中的一个 16³ 节。
 *
 * <p>要么是"单值节"（{@code bits == 0}，整节都是同一个方块），要么是"调色板节"：
 * 局部调色板（全局调色板索引）+ 位流。位流按 LSB-first 连续打包，不跨 long 边界对齐，
 * 与存档的 Anvil 打包方式无关（这是我们自己的格式，读写两端都由本类实现）。
 */
public final class BlueprintSection {
    private final int sectionX;
    private final int sectionY;
    private final int sectionZ;
    private final int bits;
    private final int uniform;
    private final int[] palette;
    private final long[] data;

    BlueprintSection(int sectionX, int sectionY, int sectionZ, int bits, int uniform, int[] palette, long[] data) {
        this.sectionX = sectionX;
        this.sectionY = sectionY;
        this.sectionZ = sectionZ;
        this.bits = bits;
        this.uniform = uniform;
        this.palette = palette;
        this.data = data;
    }

    public int sectionX() {
        return sectionX;
    }

    public int sectionY() {
        return sectionY;
    }

    public int sectionZ() {
        return sectionZ;
    }

    public int bits() {
        return bits;
    }

    public int paletteLength() {
        return palette == null ? 0 : palette.length;
    }

    public int packedLengths() {
        return data == null ? 0 : data.length;
    }

    public boolean uniform() {
        return bits == 0;
    }

    public int uniformValue() {
        return uniform;
    }

    public int[] palette() {
        return palette;
    }

    public long[] data() {
        return data;
    }

    /** 局部格索引：{@code (y << 8) | (z << 4) | x}，与 MC 的 section 索引一致。 */
    public static int localIndex(int x, int y, int z) {
        return (y << 8) | (z << 4) | x;
    }

    /** 返回该格的全局调色板索引。 */
    public int get(int localIndex) {
        if (bits == 0) {
            return uniform;
        }
        final int bitPos = localIndex * bits;
        final int wordIndex = bitPos >>> 6;
        final int offset = bitPos & 63;
        long word = data[wordIndex] >>> offset;
        if (offset + bits > 64) {
            word |= data[wordIndex + 1] << (64 - offset);
        }
        return palette[(int) (word & ((1L << bits) - 1))];
    }

    /** 该节的非空气格数（用 air 判定表）。 */
    public int countSolids(boolean[] paletteAir) {
        int count = 0;
        for (int i = 0; i < Blueprint.SECTION_VOLUME; i++) {
            if (!paletteAir[get(i)]) {
                count++;
            }
        }
        return count;
    }
}

package com.voidprint.blueprint;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 蓝图构建器：把方块逐格塞进来，最后生成不可变的 {@link Blueprint}。
 *
 * <p>供离线提取工具与游戏内扫描使用。所有坐标都是"以包围盒最小角为原点"的局部坐标。
 */
public final class BlueprintBuilder {
    private final String id;
    private final String displayName;
    private final Map<String, Integer> paletteByKey = new LinkedHashMap<>();
    private final List<String> palette = new ArrayList<>();
    private final Map<Integer, short[]> sections = new HashMap<>();

    private int sizeX;
    private int sizeY;
    private int sizeZ;
    private int anchorX;
    private int anchorZ;
    private int airId = -1;
    private int blockCount;

    public BlueprintBuilder(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public int paletteId(String stateKey) {
        Integer existing = paletteByKey.get(stateKey);
        if (existing != null) {
            return existing;
        }
        int next = palette.size();
        paletteByKey.put(stateKey, next);
        palette.add(stateKey);
        return next;
    }

    public void airPaletteId(int id) {
        this.airId = id;
    }

    public void size(int sizeX, int sizeY, int sizeZ) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
    }

    public void anchor(int anchorX, int anchorZ) {
        this.anchorX = anchorX;
        this.anchorZ = anchorZ;
    }

    public void put(int x, int y, int z, int paletteId) {
        if (paletteId != airId) {
            blockCount++;
        }
        int sx = x >> 4;
        int sy = y >> 4;
        int sz = z >> 4;
        int gridX = (sizeX + 15) >> 4;
        int gridZ = (sizeZ + 15) >> 4;
        int linear = (sy * gridX + sx) * gridZ + sz;
        short[] cells = sections.computeIfAbsent(linear, k -> {
            short[] array = new short[Blueprint.SECTION_VOLUME];
            java.util.Arrays.fill(array, (short) -1);
            return array;
        });
        cells[BlueprintSection.localIndex(x & 15, y & 15, z & 15)] = (short) paletteId;
    }

    public int blockCount() {
        return blockCount;
    }

    public Blueprint build() {
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            throw new IllegalStateException("blueprint has no size");
        }
        if (sizeX > Blueprint.MAX_DIMENSION || sizeY > Blueprint.MAX_DIMENSION || sizeZ > Blueprint.MAX_DIMENSION) {
            throw new IllegalStateException("blueprint exceeds max dimension " + Blueprint.MAX_DIMENSION);
        }
        if (blockCount > Blueprint.MAX_BLOCKS) {
            throw new IllegalStateException("blueprint exceeds max block count " + Blueprint.MAX_BLOCKS);
        }
        if (airId < 0) {
            throw new IllegalStateException("air palette id was not set");
        }

        int gridX = (sizeX + 15) >> 4;
        int gridY = (sizeY + 15) >> 4;
        int gridZ = (sizeZ + 15) >> 4;
        int gridTotal = gridX * gridY * gridZ;

        boolean[] paletteAir = new boolean[palette.size()];
        for (int i = 0; i < paletteAir.length; i++) {
            paletteAir[i] = StateKey.isAir(palette.get(i));
        }

        BitSet present = new BitSet(gridTotal);
        BlueprintSection[] out = new BlueprintSection[gridTotal];

        for (Map.Entry<Integer, short[]> entry : sections.entrySet()) {
            int linear = entry.getKey();
            short[] cells = entry.getValue();
            boolean anySolid = false;
            for (short cell : cells) {
                if (cell != airId) {
                    anySolid = true;
                    break;
                }
            }
            if (!anySolid) {
                continue;
            }
            present.set(linear);
            int sy = linear / (gridX * gridZ);
            int rest = linear - sy * gridX * gridZ;
            int sx = rest / gridZ;
            int sz = rest - sx * gridZ;
            out[linear] = packSection(sx, sy, sz, cells);
        }

        return new Blueprint(id, displayName, sizeX, sizeY, sizeZ, anchorX, anchorZ, blockCount,
                List.copyOf(palette), paletteAir, gridX, gridY, gridZ, present, out);
    }

    private BlueprintSection packSection(int sx, int sy, int sz, short[] cells) {
        Map<Integer, Integer> local = new LinkedHashMap<>();
        for (short cell : cells) {
            int id = cell < 0 ? airId : cell;
            local.computeIfAbsent(id, k -> local.size());
        }
        if (local.size() == 1) {
            return new BlueprintSection(sx, sy, sz, 0, local.keySet().iterator().next(), null, null);
        }

        int[] palette = new int[local.size()];
        for (Map.Entry<Integer, Integer> entry : local.entrySet()) {
            palette[entry.getValue()] = entry.getKey();
        }
        int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(local.size() - 1));
        if (bits > 8) {
            throw new IllegalStateException("section palette too large: " + local.size());
        }
        long[] data = new long[(Blueprint.SECTION_VOLUME * bits + 63) / 64];
        long mask = (1L << bits) - 1;
        for (int i = 0; i < Blueprint.SECTION_VOLUME; i++) {
            int id = cells[i] < 0 ? airId : cells[i];
            long value = local.get(id) & mask;
            int bitPos = i * bits;
            int wordIndex = bitPos >>> 6;
            int offset = bitPos & 63;
            data[wordIndex] |= value << offset;
            if (offset + bits > 64) {
                data[wordIndex + 1] |= value >>> (64 - offset);
            }
        }
        return new BlueprintSection(sx, sy, sz, bits, -1, palette, data);
    }
}

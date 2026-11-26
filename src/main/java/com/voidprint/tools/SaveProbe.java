package com.voidprint.tools;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 存档探针：不开游戏，统计一个存档里的方块分布，用来在提取蓝图前判断"建筑在哪里、有多高"。
 *
 * <pre>
 * gradlew.bat probeSave -Psave="D:\...\run\saves\魔渊塔"
 * </pre>
 *
 * <p>输出：区块数、非空气方块数、整体包围盒、按命名空间的计数与包围盒、出现最多的方块 id。
 * 正常地形（{@code minecraft:} 命名空间）通常占据整张地图，建筑一般集中在少数几个模组命名空间里。
 */
public final class SaveProbe {
    private SaveProbe() {
    }

    public static void main(String[] args) throws Exception {
        Path save = null;
        for (int i = 0; i < args.length; i++) {
            if ("--save".equals(args[i])) {
                save = Path.of(args[++i]);
            } else {
                throw new IllegalArgumentException("unknown argument: " + args[i]);
            }
        }
        if (save == null) {
            throw new IllegalArgumentException("missing --save <world dir or zip>");
        }

        int[] bounds = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        long[] total = {0L};
        int[] chunks = {0};
        Map<String, long[]> namespaceCounts = new LinkedHashMap<>();
        Map<String, int[]> namespaceBounds = new LinkedHashMap<>();
        Map<String, long[]> blockCounts = new LinkedHashMap<>();
        Map<String, int[]> blockBounds = new LinkedHashMap<>();

        AnvilReader.forEachChunk(save, (chunkX, chunkZ, root) -> {
            chunks[0]++;
            AnvilReader.forEachBlock(root, (x, y, z, key) -> {
                total[0]++;
                include(bounds, x, y, z);
                int bracket = key.indexOf('[');
                String id = bracket < 0 ? key : key.substring(0, bracket);
                int colon = id.indexOf(':');
                String namespace = colon < 0 ? "minecraft" : id.substring(0, colon);
                namespaceCounts.computeIfAbsent(namespace, k -> new long[1])[0]++;
                include(namespaceBounds.computeIfAbsent(namespace, k -> new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE,
                        Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}), x, y, z);
                blockCounts.computeIfAbsent(id, k -> new long[1])[0]++;
                include(blockBounds.computeIfAbsent(id, k -> new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE,
                        Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}), x, y, z);
            });
        });

        System.out.printf(Locale.ROOT, "chunks=%d  nonAir=%d%n", chunks[0], total[0]);
        System.out.printf(Locale.ROOT, "overall bbox x=%d..%d y=%d..%d z=%d..%d  dims %dx%dx%d%n",
                bounds[0], bounds[3], bounds[1], bounds[4], bounds[2], bounds[5],
                bounds[3] - bounds[0] + 1, bounds[4] - bounds[1] + 1, bounds[5] - bounds[2] + 1);

        System.out.println();
        System.out.println("by namespace:");
        namespaceCounts.entrySet().stream()
                .sorted(Map.Entry.<String, long[]>comparingByValue(Comparator.comparingLong(value -> -value[0])))
                .forEach(entry -> {
                    int[] b = namespaceBounds.get(entry.getKey());
                    System.out.printf(Locale.ROOT, "  %-16s %10d blocks  x=%d..%d y=%d..%d z=%d..%d%n",
                            entry.getKey(), entry.getValue()[0], b[0], b[3], b[1], b[4], b[2], b[5]);
                });

        System.out.println();
        System.out.println("top blocks:");
        List<Map.Entry<String, long[]>> top = new ArrayList<>(blockCounts.entrySet());
        top.sort(Map.Entry.<String, long[]>comparingByValue(Comparator.comparingLong(value -> -value[0])));
        top.stream().limit(24).forEach(entry -> {
            int[] b = blockBounds.get(entry.getKey());
            System.out.printf(Locale.ROOT, "  %-40s %9d  x=%d..%d y=%d..%d z=%d..%d%n",
                    entry.getKey(), entry.getValue()[0], b[0], b[3], b[1], b[4], b[2], b[5]);
        });
    }

    private static void include(int[] bounds, int x, int y, int z) {
        if (x < bounds[0]) {
            bounds[0] = x;
        }
        if (y < bounds[1]) {
            bounds[1] = y;
        }
        if (z < bounds[2]) {
            bounds[2] = z;
        }
        if (x > bounds[3]) {
            bounds[3] = x;
        }
        if (y > bounds[4]) {
            bounds[4] = y;
        }
        if (z > bounds[5]) {
            bounds[5] = z;
        }
    }
}

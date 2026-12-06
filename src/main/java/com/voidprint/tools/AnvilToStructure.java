package com.voidprint.tools;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/**
 * 把 Anvil 存档里的建筑导出成原版 {@code structure} 的 {@code .nbt}（gzip NBT）。
 *
 * <pre>
 * gradlew.bat anvilToStructure -Psave="&lt;world&gt;" -Pid=frostlight_arena ^
 *     -Pclip=minX,minY,minZ,maxX,maxY,maxZ -Pout=build/tmp/frostlight_arena.nbt
 * </pre>
 *
 * <p>两次扫描：第一次求包围盒（可按 {@code --clip} 限定），第二次写调色板与方块列表。
 * 方块状态键沿用工程内部格式 {@code ns:path} / {@code ns:path[k=v,...]}（属性按名字排序）。
 */
public final class AnvilToStructure {
    private AnvilToStructure() {
    }

    public static void main(String[] args) throws Exception {
        Path save = null;
        String id = "structure";
        Path out = null;
        int[] clip = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--save" -> save = Path.of(args[++i]);
                case "--id" -> id = args[++i];
                case "--out" -> out = Path.of(args[++i]);
                case "--clip" -> clip = parseClip(args[++i]);
                default -> throw new IllegalArgumentException("unknown argument: " + args[i]);
            }
        }
        if (save == null || out == null) {
            throw new IllegalArgumentException("missing --save and/or --out");
        }

        final int[] clipRange = clip;

        // 第一次扫描：包围盒
        int[] bounds = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        long[] scanned = {0};
        AnvilReader.forEachChunk(save, (chunkX, chunkZ, root) ->
                AnvilReader.forEachBlock(root, (x, y, z, key) -> {
                    if (!inClip(clipRange, x, y, z)) {
                        return;
                    }
                    scanned[0]++;
                    include(bounds, x, y, z);
                }));
        if (scanned[0] == 0) {
            throw new IllegalStateException("no blocks found in " + save);
        }
        int minX = bounds[0];
        int minY = bounds[1];
        int minZ = bounds[2];
        int sizeX = bounds[3] - minX + 1;
        int sizeY = bounds[4] - minY + 1;
        int sizeZ = bounds[5] - minZ + 1;

        // 第二次扫描：调色板 + 方块计数
        Map<String, Integer> paletteByKey = new LinkedHashMap<>();
        long[] counted = {0};
        AnvilReader.forEachChunk(save, (chunkX, chunkZ, root) ->
                AnvilReader.forEachBlock(root, (x, y, z, key) -> {
                    if (!inClip(clipRange, x, y, z)) {
                        return;
                    }
                    if (!paletteByKey.containsKey(key)) {
                        paletteByKey.put(key, paletteByKey.size());
                    }
                    counted[0]++;
                }));

        out.getParent().toFile().mkdirs();
        long[] written = {0};
        try (var fileOut = new BufferedOutputStream(Files.newOutputStream(out), 1 << 20);
             var gzip = new GZIPOutputStream(fileOut, 1 << 16)) {
            NbtWriter w = NbtWriter.create(gzip);
            w.beginCompound("");
            w.writeNamedInt("DataVersion", 3955);
            w.writeIntArray("size", new int[]{sizeX, sizeY, sizeZ});
            w.beginNamedList("palette", NbtWriter.TAG_COMPOUND, paletteByKey.size());
            for (String key : paletteByKey.keySet()) {
                w.beginCompoundElement();
                String[] parsed = splitStateKey(key);
                w.writeNamedString("Name", parsed[0]);
                if (!parsed[1].isEmpty()) {
                    w.beginCompound("Properties");
                    for (String pair : parsed[1].split(",")) {
                        int eq = pair.indexOf('=');
                        if (eq > 0) {
                            w.writeNamedString(pair.substring(0, eq), pair.substring(eq + 1));
                        }
                    }
                    w.endCompound();
                }
                w.endCompound();
            }
            w.beginNamedList("blocks", NbtWriter.TAG_COMPOUND, (int) counted[0]);
            AnvilReader.forEachChunk(save, (chunkX, chunkZ, root) ->
                    AnvilReader.forEachBlock(root, (x, y, z, key) -> {
                        if (!inClip(clipRange, x, y, z)) {
                            return;
                        }
                        try {
                            w.beginCompoundElement();
                            w.writeIntArray("pos", new int[]{x - minX, y - minY, z - minZ});
                            w.writeNamedInt("state", paletteByKey.get(key));
                            w.endCompound();
                        } catch (IOException ex) {
                            throw new java.io.UncheckedIOException(ex);
                        }
                        written[0]++;
                    }));
            w.beginNamedList("entities", NbtWriter.TAG_END, 0);
            w.endCompound();
            w.flush();
        }

        System.out.printf(Locale.ROOT,
                "[structure] wrote %s%n  id=%s  size=%dx%dx%d  blocks=%d  palette=%d  file=%.2f MiB%n",
                out, id, sizeX, sizeY, sizeZ, written[0], paletteByKey.size(), Files.size(out) / 1048576.0);
    }

    private static String[] splitStateKey(String key) {
        int bracket = key.indexOf('[');
        if (bracket < 0) {
            return new String[]{key, ""};
        }
        String name = key.substring(0, bracket);
        String props = key.substring(bracket + 1, key.length() - 1);
        return new String[]{name, props};
    }

    private static int[] parseClip(String text) {
        String[] parts = text.split(",");
        if (parts.length != 6) {
            throw new IllegalArgumentException("--clip wants x1,y1,z1,x2,y2,z2");
        }
        int[] clip = new int[6];
        for (int i = 0; i < 6; i++) {
            clip[i] = Integer.parseInt(parts[i].trim());
        }
        return clip;
    }

    private static boolean inClip(int[] clip, int x, int y, int z) {
        return clip == null
                || (x >= clip[0] && x <= clip[3] && y >= clip[1] && y <= clip[4] && z >= clip[2] && z <= clip[5]);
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

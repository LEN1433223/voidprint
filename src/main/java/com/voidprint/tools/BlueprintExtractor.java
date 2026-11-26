package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintBuilder;
import com.voidprint.blueprint.BlueprintIO;
import com.voidprint.blueprint.BlueprintSection;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * 离线提取工具：把存档里的建筑抽成 {@code .bp} 蓝图。
 *
 * <p>用法：
 * <pre>
 * java com.voidprint.tools.BlueprintExtractor \
 *   --save "D:\...\Java 1.21.1 地图存档.zip" \
 *   --id aurora_sanctum \
 *   --name "极光圣殿 · 沉釜熬炼仪式群" \
 *   --out  "src/main/resources/data/voidprint/blueprints"
 * </pre>
 *
 * <p>不依赖任何 Minecraft 类，因此可以直接在 Gradle 的 {@code extractBlueprint} 任务里运行。
 */
public final class BlueprintExtractor {
    private BlueprintExtractor() {
    }

    public static void main(String[] args) throws Exception {
        ArgumentMap arguments = ArgumentMap.parse(args);
        if (arguments.has("verify")) {
            verify(Path.of(arguments.require("verify")));
            return;
        }
        Path save = Path.of(arguments.require("save"));
        int[] clip = arguments.has("clip") ? parseClip(arguments.require("clip")) : null;
        String id = arguments.require("id");
        String name = arguments.getOrDefault("name", id);
        Path outDir = Path.of(arguments.require("out"));
        Files.createDirectories(outDir);

        System.out.println("[voidprint] scanning " + save);
        long start = System.nanoTime();

        // Pass 1: bounding box of non-air blocks.
        int[] bounds = new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        long[] scanned = new long[1];
        AnvilReader.forEachChunk(save, (chunkX, chunkZ, root) ->
                AnvilReader.forEachBlock(root, (x, y, z, key) -> {
                    if (!inClip(clip, x, y, z)) {
                        return;
                    }
                    scanned[0]++;
                    include(bounds, x, y, z);
                }));
        if (scanned[0] == 0) {
            throw new IllegalStateException("no non-air blocks found in " + save);
        }

        int sizeX = bounds[3] - bounds[0] + 1;
        int sizeY = bounds[4] - bounds[1] + 1;
        int sizeZ = bounds[5] - bounds[2] + 1;
        System.out.printf(Locale.ROOT, "[voidprint] bbox %d..%d / %d..%d / %d..%d  dims %dx%dx%d  scanned %d%n",
                bounds[0], bounds[3], bounds[1], bounds[4], bounds[2], bounds[5], sizeX, sizeY, sizeZ, scanned[0]);

        // Pass 2: build the blueprint in local coordinates.
        BlueprintBuilder builder = new BlueprintBuilder(id, name);
        builder.size(sizeX, sizeY, sizeZ);
        int airId = builder.paletteId("minecraft:air");
        builder.airPaletteId(airId);

        final int minX = bounds[0];
        final int minY = bounds[1];
        final int minZ = bounds[2];
        List<Integer> bottomRowX = new ArrayList<>();
        List<Integer> bottomRowZ = new ArrayList<>();
        long[] blocks = new long[1];
        AnvilReader.forEachChunk(save, (chunkX, chunkZ, root) ->
                AnvilReader.forEachBlock(root, (x, y, z, key) -> {
                    if (!inClip(clip, x, y, z)) {
                        return;
                    }
                    int localX = x - minX;
                    int localY = y - minY;
                    int localZ = z - minZ;
                    builder.put(localX, localY, localZ, builder.paletteId(key));
                    if (localY == 0) {
                        bottomRowX.add(localX);
                        bottomRowZ.add(localZ);
                    }
                    blocks[0]++;
                }));

        if (bottomRowX.isEmpty()) {
            throw new IllegalStateException("no blocks on the bottom layer");
        }
        int minZIndex = 0;
        for (int i = 1; i < bottomRowZ.size(); i++) {
            if (bottomRowZ.get(i) < bottomRowZ.get(minZIndex)) {
                minZIndex = i;
            }
        }
        int frontZ = bottomRowZ.get(minZIndex);
        List<Integer> frontX = new ArrayList<>();
        for (int i = 0; i < bottomRowZ.size(); i++) {
            if (bottomRowZ.get(i) == frontZ) {
                frontX.add(bottomRowX.get(i));
            }
        }
        frontX.sort(Comparator.naturalOrder());
        int anchorX = frontX.get(frontX.size() / 2);
        builder.anchor(anchorX, frontZ);

        Blueprint blueprint = builder.build();
        Path out = outDir.resolve(id + ".bp");
        try (OutputStream stream = new BufferedOutputStream(Files.newOutputStream(out))) {
            BlueprintIO.write(blueprint, stream);
        }

        long bytes = Files.size(out);
        long nanos = System.nanoTime() - start;
        System.out.printf(Locale.ROOT,
                "[voidprint] wrote %s%n  id=%s  name=%s%n  dims=%dx%dx%d  blocks=%d  sections=%d  palette=%d%n"
                        + "  anchor=(%d,0,%d)  file=%.2f MiB  elapsed=%.1fs%n",
                out, blueprint.id(), blueprint.displayName(), blueprint.sizeX(), blueprint.sizeY(),
                blueprint.sizeZ(), blueprint.blockCount(), countSections(blueprint), blueprint.palette().size(),
                anchorX, frontZ, bytes / 1048576.0, nanos / 1e9);

        writeIndex(outDir);

        if (arguments.has("expect-blocks") && !"?".equals(arguments.require("expect-blocks"))) {
            int expected = Integer.parseInt(arguments.require("expect-blocks"));
            if (blueprint.blockCount() != expected) {
                throw new IllegalStateException("block count mismatch: " + blueprint.blockCount() + " != " + expected);
            }
        }
        if (arguments.has("expect-dims") && !"?".equals(arguments.require("expect-dims"))) {
            String expected = arguments.require("expect-dims");
            String actual = blueprint.sizeX() + "x" + blueprint.sizeY() + "x" + blueprint.sizeZ();
            if (!expected.equals(actual)) {
                throw new IllegalStateException("dims mismatch: " + actual + " != " + expected);
            }
        }
        if (arguments.has("expect-anchor") && !"?".equals(arguments.require("expect-anchor"))) {
            String expected = arguments.require("expect-anchor");
            String actual = anchorX + ",0," + frontZ;
            if (!expected.equals(actual)) {
                throw new IllegalStateException("anchor mismatch: " + actual + " != " + expected);
            }
        }
        verify(out);
    }

    /** 读取 {@code .bp}，重算统计并与头部声明比对。 */
    public static void verify(Path file) throws IOException {
        Blueprint blueprint;
        try (InputStream in = Files.newInputStream(file)) {
            blueprint = BlueprintIO.read(in);
        }
        long solids = 0;
        for (BlueprintSection section : blueprint.sections()) {
            if (section != null) {
                solids += section.countSolids(paletteAirFlags(blueprint));
            }
        }
        if (solids != blueprint.blockCount()) {
            throw new IllegalStateException("payload block count " + solids + " != header " + blueprint.blockCount());
        }
        if (!blueprint.solid(blueprint.anchorX(), 0, blueprint.anchorZ())) {
            throw new IllegalStateException("anchor cell is not solid");
        }
        System.out.printf(Locale.ROOT, "[voidprint] verified %s: %d blocks, %d sections, %d states, anchor=(%d,0,%d)%n",
                file.getFileName(), solids, countSections(blueprint), blueprint.palette().size(),
                blueprint.anchorX(), blueprint.anchorZ());
    }

    private static boolean[] paletteAirFlags(Blueprint blueprint) {
        // The Blueprint exposes solidity through solid(); rebuild the flag table by asking each state key.
        boolean[] flags = new boolean[blueprint.palette().size()];
        for (int i = 0; i < flags.length; i++) {
            flags[i] = com.voidprint.blueprint.StateKey.isAir(blueprint.palette().get(i));
        }
        return flags;
    }

    private static int countSections(Blueprint blueprint) {
        int count = 0;
        for (BlueprintSection section : blueprint.sections()) {
            if (section != null) {
                count++;
            }
        }
        return count;
    }

    private static void writeIndex(Path outDir) throws IOException {
        List<String> ids = new ArrayList<>();
        try (Stream<Path> list = Files.list(outDir)) {
            list.filter(p -> p.getFileName().toString().endsWith(".bp"))
                    .sorted()
                    .forEach(p -> {
                        String file = p.getFileName().toString();
                        ids.add(file.substring(0, file.length() - 3));
                    });
        }
        Path index = outDir.resolve("index.txt");
        Files.writeString(index, String.join("\n", ids) + "\n", StandardCharsets.UTF_8);
        System.out.println("[voidprint] index updated: " + index + " -> " + ids);
    }

    private static int[] parseClip(String text) {
        String[] parts = text.split(",");
        if (parts.length != 6) {
            throw new IllegalArgumentException("--clip wants x1,y1,z1,x2,y2,z2 but got: " + text);
        }
        int[] clip = new int[6];
        for (int i = 0; i < 6; i++) {
            clip[i] = Integer.parseInt(parts[i].trim());
        }
        if (clip[0] > clip[3] || clip[1] > clip[4] || clip[2] > clip[5]) {
            throw new IllegalArgumentException("--clip min must be <= max: " + text);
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

    /** 极简 {@code --key value} 解析。 */
    static final class ArgumentMap {
        private final java.util.Map<String, String> values = new java.util.HashMap<>();

        static ArgumentMap parse(String[] args) {
            ArgumentMap map = new ArgumentMap();
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if (!arg.startsWith("--")) {
                    continue;
                }
                String key = arg.substring(2);
                String value = i + 1 < args.length && !args[i + 1].startsWith("--") ? args[++i] : "";
                map.values.put(key, value);
            }
            return map;
        }

        boolean has(String key) {
            return values.containsKey(key);
        }

        String require(String key) {
            String value = values.get(key);
            if (value == null || value.isEmpty()) {
                throw new IllegalArgumentException("missing required argument --" + key);
            }
            return value;
        }

        String getOrDefault(String key, String fallback) {
            String value = values.get(key);
            return value == null || value.isEmpty() ? fallback : value;
        }
    }
}

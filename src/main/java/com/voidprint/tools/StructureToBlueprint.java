package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintBuilder;
import com.voidprint.blueprint.BlueprintIO;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

/**
 * 把原版 {@code structure} 的 {@code .nbt} 转成石碑使用的 {@code .bp} 蓝图。
 *
 * <pre>
 * gradlew.bat structureToBlueprint -Pin=build/tmp/frostlight_arena.nbt -Pid=frostlight_arena ^
 *     -Pname="霜曜圣环 · 魔法竞技场"
 * </pre>
 *
 * <p>锚点规则与 Anvil 直接提取一致：底部层最靠前（最小 z）那一排方块里，取中间那一格。
 */
public final class StructureToBlueprint {
    private StructureToBlueprint() {
    }

    public static void main(String[] args) throws Exception {
        Path in = null;
        String id = null;
        String name = null;
        Path outDir = Path.of("src/main/resources/data/voidprint/blueprints");
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--in" -> in = Path.of(args[++i]);
                case "--id" -> id = args[++i];
                case "--name" -> name = args[++i];
                case "--out" -> outDir = Path.of(args[++i]);
                default -> throw new IllegalArgumentException("unknown argument: " + args[i]);
            }
        }
        if (in == null || id == null) {
            throw new IllegalArgumentException("missing --in <structure.nbt> and/or --id <blueprint id>");
        }
        if (name == null) {
            name = id;
        }

        Map<String, Object> root;
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(in));
             InputStream gzip = new GZIPInputStream(raw, 1 << 16)) {
            root = Nbt.read(gzip.readAllBytes());
        }

        int[] size = intArray(root, "size", 3);
        if (size == null || size[0] <= 0 || size[1] <= 0 || size[2] <= 0) {
            throw new IllegalStateException("structure has no valid size");
        }

        List<Object> paletteList = Nbt.list(root, "palette");
        List<String> palette = new ArrayList<>(paletteList.size());
        for (Object element : paletteList) {
            @SuppressWarnings("unchecked")
            Map<String, Object> entry = (Map<String, Object>) element;
            palette.add(stateKey(entry));
        }

        BlueprintBuilder builder = new BlueprintBuilder(id, name);
        builder.size(size[0], size[1], size[2]);
        builder.airPaletteId(builder.paletteId("minecraft:air"));

        List<Object> blocks = Nbt.list(root, "blocks");
        List<Integer> bottomX = new ArrayList<>();
        List<Integer> bottomZ = new ArrayList<>();
        for (Object element : blocks) {
            @SuppressWarnings("unchecked")
            Map<String, Object> entry = (Map<String, Object>) element;
            int[] pos = intArray(entry, "pos", 3);
            int state = Nbt.intValue(entry, "state", 0);
            if (pos == null || state < 0 || state >= palette.size()) {
                continue;
            }
            builder.put(pos[0], pos[1], pos[2], builder.paletteId(palette.get(state)));
            if (pos[1] == 0) {
                bottomX.add(pos[0]);
                bottomZ.add(pos[2]);
            }
        }
        if (bottomX.isEmpty()) {
            throw new IllegalStateException("structure has no blocks on the bottom layer");
        }

        // 锚点：底部层最小 z 那一排里取中间一格
        int frontZ = Integer.MAX_VALUE;
        for (int z : bottomZ) {
            frontZ = Math.min(frontZ, z);
        }
        List<Integer> frontX = new ArrayList<>();
        for (int i = 0; i < bottomZ.size(); i++) {
            if (bottomZ.get(i) == frontZ) {
                frontX.add(bottomX.get(i));
            }
        }
        frontX.sort(Comparator.naturalOrder());
        int anchorX = frontX.get(frontX.size() / 2);
        builder.anchor(anchorX, frontZ);

        Blueprint blueprint = builder.build();
        Files.createDirectories(outDir);
        Path out = outDir.resolve(id + ".bp");
        try (OutputStream stream = new BufferedOutputStream(Files.newOutputStream(out))) {
            BlueprintIO.write(blueprint, stream);
        }
        System.out.printf(Locale.ROOT,
                "[structure->bp] wrote %s%n  id=%s  name=%s%n  dims=%dx%dx%d  blocks=%d  sections=%d  palette=%d%n"
                        + "  anchor=(%d,0,%d)  file=%.2f MiB%n",
                out, blueprint.id(), blueprint.displayName(),
                blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ(), blueprint.blockCount(),
                blueprint.header().sectionCount(), blueprint.palette().size(),
                blueprint.anchorX(), blueprint.anchorZ(), Files.size(out) / 1048576.0);
    }

    private static String stateKey(Map<String, Object> entry) {
        String name = Nbt.string(entry, "Name");
        if (name == null || name.isEmpty()) {
            return "minecraft:air";
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) entry.get("Properties");
        if (properties == null || properties.isEmpty()) {
            return name;
        }
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, Object> property : properties.entrySet()) {
            sorted.put(property.getKey(), String.valueOf(property.getValue()));
        }
        StringBuilder sb = new StringBuilder(name).append('[');
        boolean first = true;
        for (Map.Entry<String, String> property : sorted.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            sb.append(property.getKey()).append('=').append(property.getValue());
            first = false;
        }
        return sb.append(']').toString();
    }

    private static int[] intArray(Map<String, Object> parent, String key, int expected) {
        Object value = parent.get(key);
        if (value instanceof int[] array) {
            return array.length == expected ? array : null;
        }
        if (value instanceof long[] array) {
            if (array.length != expected) {
                return null;
            }
            int[] values = new int[expected];
            for (int i = 0; i < expected; i++) {
                values[i] = (int) array[i];
            }
            return values;
        }
        if (value instanceof List<?> list && list.size() == expected) {
            int[] values = new int[expected];
            for (int i = 0; i < expected; i++) {
                if (!(list.get(i) instanceof Number number)) {
                    return null;
                }
                values[i] = number.intValue();
            }
            return values;
        }
        return null;
    }
}

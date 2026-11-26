package com.voidprint.migrate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 一份建筑方块材质表：{@code name<TAB>light<TAB>profile} 三列。
 *
 * <p>每行对应原模组里的一次方块注册。表来自各原模组自己的数据文件或字节码常量，
 * 已固化到 {@code /materials/<namespace>.tsv}；解析失败直接抛异常（启动即失败，不静默）。
 */
public final class MaterialCatalog {
    public record Material(String name, int light, BlockProfile profile, BlockKind kind) {
    }

    private MaterialCatalog() {
    }

    /** 读取并校验一份材质表（表内顺序即注册顺序）。 */
    public static List<Material> load(String resourcePath) {
        InputStream stream = MaterialCatalog.class.getResourceAsStream(resourcePath);
        if (stream == null) {
            throw new IllegalStateException("material table is missing: " + resourcePath);
        }
        List<Material> materials = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t", -1);
                if (parts.length < 3 || parts.length > 4) {
                    throw new IllegalStateException(resourcePath + ":" + lineNumber
                            + ": expected name<TAB>light<TAB>profile[<TAB>kind] but got: " + line);
                }
                String name = parts[0].trim();
                if (!name.matches("[a-z0-9_]{1,48}")) {
                    throw new IllegalStateException(resourcePath + ":" + lineNumber + ": invalid block name: " + name);
                }
                if (!seen.add(name)) {
                    throw new IllegalStateException(resourcePath + ":" + lineNumber + ": duplicate block: " + name);
                }
                final int light;
                try {
                    light = Integer.parseInt(parts[1].trim());
                } catch (NumberFormatException ex) {
                    throw new IllegalStateException(resourcePath + ":" + lineNumber + ": invalid light: " + parts[1]);
                }
                if (light < 0 || light > 15) {
                    throw new IllegalStateException(resourcePath + ":" + lineNumber + ": light out of range: " + light);
                }
                final BlockProfile profile;
                try {
                    profile = BlockProfile.valueOf(parts[2].trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalStateException(resourcePath + ":" + lineNumber + ": unknown profile: " + parts[2]);
                }
                BlockKind kind = BlockKind.BLOCK;
                if (parts.length == 4 && !parts[3].isBlank()) {
                    try {
                        kind = BlockKind.valueOf(parts[3].trim().toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException ex) {
                        throw new IllegalStateException(resourcePath + ":" + lineNumber
                                + ": unknown block kind: " + parts[3]);
                    }
                }
                materials.add(new Material(name, light, profile, kind));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("could not read material table: " + resourcePath, ex);
        }
        return materials;
    }
}

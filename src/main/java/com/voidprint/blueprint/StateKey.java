package com.voidprint.blueprint;

import java.util.LinkedHashMap;
import java.util.Map;

/** 方块状态键的纯 Java 处理：{@code ns:path} 或 {@code ns:path[prop=value,prop2=value2]}。 */
public final class StateKey {
    private StateKey() {
    }

    public static boolean isAir(String stateKey) {
        String path = path(stateKey);
        return path.equals("air") || path.equals("cave_air") || path.equals("void_air") || path.equals("structure_void");
    }

    public static String namespace(String stateKey) {
        int colon = stateKey.indexOf(':');
        return colon < 0 ? "minecraft" : stateKey.substring(0, colon);
    }

    public static String path(String stateKey) {
        int colon = stateKey.indexOf(':');
        int bracket = stateKey.indexOf('[');
        int end = bracket < 0 ? stateKey.length() : bracket;
        return stateKey.substring(colon < 0 ? 0 : colon + 1, end);
    }

    /** 解析属性表（保持出现顺序）。没有属性时返回空表。 */
    public static Map<String, String> properties(String stateKey) {
        Map<String, String> properties = new LinkedHashMap<>();
        int bracket = stateKey.indexOf('[');
        if (bracket < 0 || !stateKey.endsWith("]")) {
            return properties;
        }
        String body = stateKey.substring(bracket + 1, stateKey.length() - 1);
        if (body.isEmpty()) {
            return properties;
        }
        for (String pair : body.split(",")) {
            int equals = pair.indexOf('=');
            if (equals > 0) {
                properties.put(pair.substring(0, equals).trim(), pair.substring(equals + 1).trim());
            }
        }
        return properties;
    }

    /** 生成规范的键：属性按名字排序，保证同一状态只有一种字符串表示。 */
    public static String of(String namespace, String path, Map<String, String> properties) {
        StringBuilder builder = new StringBuilder(namespace).append(':').append(path);
        if (properties != null && !properties.isEmpty()) {
            builder.append('[');
            boolean first = true;
            for (Map.Entry<String, String> entry : properties.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .toList()) {
                if (!first) {
                    builder.append(',');
                }
                builder.append(entry.getKey()).append('=').append(entry.getValue());
                first = false;
            }
            builder.append(']');
        }
        return builder.toString();
    }
}

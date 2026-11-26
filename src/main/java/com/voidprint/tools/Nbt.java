package com.voidprint.tools;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 极简 NBT 读取器（只读，够用即可）。
 *
 * <p>返回值约定：byte → Byte、short → Short、int → Integer、long → Long、float → Float、
 * double → Double、byte[] → byte[]、String → String、List → {@code List<Object>}、
 * Compound → {@code Map<String,Object>}、int[] → int[]、long[] → long[]。
 */
public final class Nbt {
    public static final int TAG_END = 0;
    public static final int TAG_BYTE = 1;
    public static final int TAG_SHORT = 2;
    public static final int TAG_INT = 3;
    public static final int TAG_LONG = 4;
    public static final int TAG_FLOAT = 5;
    public static final int TAG_DOUBLE = 6;
    public static final int TAG_BYTE_ARRAY = 7;
    public static final int TAG_STRING = 8;
    public static final int TAG_LIST = 9;
    public static final int TAG_COMPOUND = 10;
    public static final int TAG_INT_ARRAY = 11;
    public static final int TAG_LONG_ARRAY = 12;

    private Nbt() {
    }

    public static Map<String, Object> read(byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int type = in.readUnsignedByte();
            readUtf(in);
            Object value = readPayload(in, type);
            if (!(value instanceof Map<?, ?>)) {
                throw new IOException("NBT root is not a compound");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> compound = (Map<String, Object>) value;
            return compound;
        }
    }

    private static String readUtf(DataInputStream in) throws IOException {
        int length = in.readUnsignedShort();
        byte[] bytes = in.readNBytes(length);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    public static Object readPayload(DataInputStream in, int type) throws IOException {
        switch (type) {
            case TAG_BYTE:
                return in.readByte();
            case TAG_SHORT:
                return in.readShort();
            case TAG_INT:
                return in.readInt();
            case TAG_LONG:
                return in.readLong();
            case TAG_FLOAT:
                return in.readFloat();
            case TAG_DOUBLE:
                return in.readDouble();
            case TAG_BYTE_ARRAY: {
                byte[] bytes = in.readNBytes(in.readInt());
                return bytes;
            }
            case TAG_STRING:
                return readUtf(in);
            case TAG_LIST: {
                int elementType = in.readUnsignedByte();
                int size = in.readInt();
                List<Object> list = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    list.add(readPayload(in, elementType));
                }
                return list;
            }
            case TAG_COMPOUND: {
                Map<String, Object> compound = new LinkedHashMap<>();
                while (true) {
                    int childType = in.readUnsignedByte();
                    if (childType == TAG_END) {
                        return compound;
                    }
                    String name = readUtf(in);
                    compound.put(name, readPayload(in, childType));
                }
            }
            case TAG_INT_ARRAY: {
                int[] array = new int[in.readInt()];
                for (int i = 0; i < array.length; i++) {
                    array[i] = in.readInt();
                }
                return array;
            }
            case TAG_LONG_ARRAY: {
                long[] array = new long[in.readInt()];
                for (int i = 0; i < array.length; i++) {
                    array[i] = in.readLong();
                }
                return array;
            }
            default:
                throw new IOException("unsupported NBT tag " + type);
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> compound(Map<String, Object> parent, String key) {
        Object value = parent.get(key);
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : Map.of();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> list(Map<String, Object> parent, String key) {
        Object value = parent.get(key);
        return value instanceof List<?> ? (List<Object>) value : List.of();
    }

    public static int intValue(Map<String, Object> parent, String key, int fallback) {
        Object value = parent.get(key);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    public static String string(Map<String, Object> parent, String key) {
        Object value = parent.get(key);
        return value instanceof String string ? string : "";
    }
}

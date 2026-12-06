package com.voidprint.tools;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 极简 NBT 写入器：只够写原版 {@code structure} 文件（尺寸 / 调色板 / 方块列表）。
 *
 * <p>结构格式（{@code .nbt}，gzip 压缩）：
 * <pre>
 * { DataVersion: int, size: [int x3], palette: [{Name: string, Properties?: {k: v}}],
 *   blocks: [{pos: [int x3], state: int}], entities: [] }
 * </pre>
 */
public final class NbtWriter {
    public static final int TAG_END = 0;
    public static final int TAG_INT = 3;
    public static final int TAG_STRING = 8;
    public static final int TAG_LIST = 9;
    public static final int TAG_COMPOUND = 10;

    private final DataOutputStream out;

    private NbtWriter(DataOutputStream out) {
        this.out = out;
    }

    // ---- 底层写标签 ----

    public void writeNamedInt(String name, int value) throws IOException {
        out.writeByte(TAG_INT);
        writeUtf(name);
        out.writeInt(value);
    }

    public void writeNamedString(String name, String value) throws IOException {
        out.writeByte(TAG_STRING);
        writeUtf(name);
        writeUtf(value);
    }

    public void writeNamedEnd(String name) throws IOException {
        out.writeByte(TAG_END);
        writeUtf(name);
    }

    /** 开始一个具名 compound（调用方负责以 {@link #endCompound()} 收尾）。 */
    public void beginCompound(String name) throws IOException {
        out.writeByte(TAG_COMPOUND);
        writeUtf(name);
    }

    /** 写一个空 compound（{@code name: {}}）。 */
    public void emptyCompound(String name) throws IOException {
        beginCompound(name);
        endCompound();
    }

    public void beginNamedList(String name, int elementType, int length) throws IOException {
        out.writeByte(TAG_LIST);
        writeUtf(name);
        out.writeByte(elementType);
        out.writeInt(length);
    }

    public void endCompound() throws IOException {
        out.writeByte(TAG_END);
    }

    /**
     * 列表里的 compound 元素：NBT 规定列表元素**不带**类型字节（类型已在 TAG_LIST 头里），
     * 元素内容直接从子标签开始，所以这里是空实现（调用方随后写子标签并 {@link #endCompound()}）。
     */
    public void beginCompoundElement() {
    }

    public void writeIntArray(String name, int[] values) throws IOException {
        out.writeByte(11); // TAG_Int_Array
        writeUtf(name);
        out.writeInt(values.length);
        for (int value : values) {
            out.writeInt(value);
        }
    }

    public void writeUtf(String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeShort(bytes.length);
        out.write(bytes);
    }

    public void flush() throws IOException {
        out.flush();
    }

    /** 创建一个写入器（调用方负责关闭外层 stream）。 */
    public static NbtWriter create(OutputStream target) {
        return new NbtWriter(new DataOutputStream(target));
    }
}

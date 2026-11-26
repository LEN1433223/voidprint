package com.voidprint.blueprint;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * {@code .bp} v1 文件格式读写（纯 Java，无 Minecraft 依赖）。
 *
 * <pre>
 * magic "VBP1" | u16 version | deflate(
 *     UTF id, UTF displayName,
 *     i32 sizeX, i32 sizeY, i32 sizeZ,
 *     i32 anchorX, i32 anchorZ, i32 blockCount,
 *     u16 paletteCount, UTF[paletteCount],
 *     i32 gridX, i32 gridY, i32 gridZ,
 *     byte[] presenceBits,
 *     per present section: u8 bitsPerEntry(0=uniform) [u16 uniformIndex]
 *                          | u16 paletteSize, u16[paletteSize], u32 longCount, u64[longCount]
 * )
 * </pre>
 *
 * <p>节按 {@code (sy, sx, sz)} 线性顺序写出；presence bits 的线性索引为
 * {@code (sy * gridX + sx) * gridZ + sz}。
 */
public final class BlueprintIO {
    public static final byte[] MAGIC = {'V', 'B', 'P', '1'};
    public static final int VERSION = 1;

    private BlueprintIO() {
    }

    public static void write(Blueprint blueprint, OutputStream target) throws IOException {
        BufferedOutputStream buffered = new BufferedOutputStream(target, 64 * 1024);
        buffered.write(MAGIC);
        DataOutputStream header = new DataOutputStream(buffered);
        header.writeShort(VERSION);
        header.flush();

        DeflaterOutputStream deflate = new DeflaterOutputStream(buffered, new Deflater(Deflater.DEFAULT_COMPRESSION), 64 * 1024);
        DataOutputStream out = new DataOutputStream(deflate);

        out.writeUTF(blueprint.id());
        out.writeUTF(blueprint.displayName());
        out.writeInt(blueprint.sizeX());
        out.writeInt(blueprint.sizeY());
        out.writeInt(blueprint.sizeZ());
        out.writeInt(blueprint.anchorX());
        out.writeInt(blueprint.anchorZ());
        out.writeInt(blueprint.blockCount());

        List<String> palette = blueprint.palette();
        out.writeShort(palette.size());
        for (String key : palette) {
            out.writeUTF(key);
        }

        int gridX = blueprint.gridX();
        int gridY = blueprint.gridY();
        int gridZ = blueprint.gridZ();
        out.writeInt(gridX);
        out.writeInt(gridY);
        out.writeInt(gridZ);

        int gridTotal = gridX * gridY * gridZ;
        byte[] presence = new byte[(gridTotal + 7) / 8];
        BlueprintSection[] sections = blueprint.sections();
        for (int i = 0; i < gridTotal; i++) {
            if (sections[i] != null) {
                presence[i >> 3] |= (byte) (1 << (i & 7));
            }
        }
        out.write(presence);

        for (int i = 0; i < gridTotal; i++) {
            BlueprintSection section = sections[i];
            if (section == null) {
                continue;
            }
            out.writeByte(section.bits());
            if (section.bits() == 0) {
                out.writeShort(section.uniformValue());
                continue;
            }
            out.writeShort(section.paletteLength());
            for (int id : section.palette()) {
                out.writeShort(id);
            }
            out.writeInt(section.packedLengths());
            for (long word : section.data()) {
                out.writeLong(word);
            }
        }

        out.flush();
        deflate.finish();
        deflate.close();
        buffered.flush();
    }

    public static Blueprint read(InputStream source) throws IOException {
        BufferedInputStream buffered = new BufferedInputStream(source, 64 * 1024);
        byte[] magic = new byte[4];
        if (buffered.readNBytes(magic, 0, 4) != 4 || !Arrays.equals(magic, MAGIC)) {
            throw new IOException("not a Voidprint blueprint (bad magic)");
        }
        DataInputStream header = new DataInputStream(buffered);
        int version = header.readUnsignedShort();
        if (version != VERSION) {
            throw new IOException("unsupported blueprint version " + version + " (expected " + VERSION + ")");
        }

        InflaterInputStream inflate = new InflaterInputStream(buffered, new java.util.zip.Inflater(), 64 * 1024);
        DataInputStream in = new DataInputStream(inflate);

        String id = in.readUTF();
        String displayName = in.readUTF();
        int sizeX = in.readInt();
        int sizeY = in.readInt();
        int sizeZ = in.readInt();
        int anchorX = in.readInt();
        int anchorZ = in.readInt();
        int blockCount = in.readInt();

        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0
                || sizeX > Blueprint.MAX_DIMENSION || sizeY > Blueprint.MAX_DIMENSION || sizeZ > Blueprint.MAX_DIMENSION) {
            throw new IOException("invalid blueprint size " + sizeX + "x" + sizeY + "x" + sizeZ);
        }
        if (blockCount < 0 || blockCount > Blueprint.MAX_BLOCKS) {
            throw new IOException("invalid blueprint block count " + blockCount);
        }

        int paletteSize = in.readUnsignedShort();
        if (paletteSize <= 0 || paletteSize > 4096) {
            throw new IOException("invalid palette size " + paletteSize);
        }
        List<String> palette = new ArrayList<>(paletteSize);
        for (int i = 0; i < paletteSize; i++) {
            palette.add(in.readUTF());
        }

        int gridX = in.readInt();
        int gridY = in.readInt();
        int gridZ = in.readInt();
        if (gridX != (sizeX + 15) >> 4 || gridY != (sizeY + 15) >> 4 || gridZ != (sizeZ + 15) >> 4) {
            throw new IOException("section grid does not match size");
        }
        int gridTotal = gridX * gridY * gridZ;
        byte[] presence = in.readNBytes((gridTotal + 7) / 8);
        if (presence.length != (gridTotal + 7) / 8) {
            throw new IOException("truncated presence bits");
        }
        BitSet present = BitSet.valueOf(presence);

        boolean[] paletteAir = new boolean[paletteSize];
        for (int i = 0; i < paletteSize; i++) {
            paletteAir[i] = StateKey.isAir(palette.get(i));
        }

        BlueprintSection[] sections = new BlueprintSection[gridTotal];
        for (int i = 0; i < gridTotal; i++) {
            if (!present.get(i)) {
                continue;
            }
            int sy = i / (gridX * gridZ);
            int rest = i - sy * gridX * gridZ;
            int sx = rest / gridZ;
            int sz = rest - sx * gridZ;
            int bits = in.readUnsignedByte();
            if (bits == 0) {
                sections[i] = new BlueprintSection(sx, sy, sz, 0, in.readUnsignedShort(), null, null);
                continue;
            }
            if (bits < 4 || bits > 8) {
                throw new IOException("invalid bits per entry " + bits + " in section " + i);
            }
            int localSize = in.readUnsignedShort();
            if (localSize < 2 || localSize > (1 << bits)) {
                throw new IOException("invalid section palette size " + localSize);
            }
            int[] sectionPalette = new int[localSize];
            for (int p = 0; p < localSize; p++) {
                int paletteId = in.readUnsignedShort();
                if (paletteId >= paletteSize) {
                    throw new IOException("section palette index out of range");
                }
                sectionPalette[p] = paletteId;
            }
            int longCount = in.readInt();
            int expected = (Blueprint.SECTION_VOLUME * bits + 63) / 64;
            if (longCount != expected) {
                throw new IOException("invalid packed length " + longCount + " (expected " + expected + ")");
            }
            long[] data = new long[longCount];
            for (int w = 0; w < longCount; w++) {
                data[w] = in.readLong();
            }
            sections[i] = new BlueprintSection(sx, sy, sz, bits, -1, sectionPalette, data);
        }

        return new Blueprint(id, displayName, sizeX, sizeY, sizeZ, anchorX, anchorZ, blockCount,
                palette, paletteAir, gridX, gridY, gridZ, present, sections);
    }
}

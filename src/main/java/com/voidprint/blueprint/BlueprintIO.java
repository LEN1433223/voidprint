package com.voidprint.blueprint;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * {@code .bp} 蓝图文件读写（纯 Java，无 Minecraft 依赖）。
 *
 * <p><b>v2（当前写出格式）</b>：头部明文 + section 数据 deflate，头部可 O(1) 读取。
 *
 * <pre>
 * magic "VBP2" | u16 version=2 | u32 headerLength | header UTF-8 (key=value 行)
 * | deflate( 与 v1 完全相同的负载 )
 * </pre>
 *
 * <p><b>v1（仍可读）</b>：{@code magic "VBP1" | u16 version | deflate(负载)}，没有明文头部，
 * 读头部需要完整解压；{@link #readHeader(InputStream)} 会自动降级。
 *
 * <p>负载格式（v1/v2 相同）：
 * <pre>
 * UTF id, UTF displayName,
 * i32 sizeX, i32 sizeY, i32 sizeZ, i32 anchorX, i32 anchorZ, i32 blockCount,
 * u16 paletteCount, UTF[paletteCount],
 * i32 gridX, i32 gridY, i32 gridZ,
 * byte[] presenceBits,
 * per present section: u8 bitsPerEntry(0=uniform) [u16 uniformIndex]
 *                      | u16 paletteSize, u16[paletteSize], u32 longCount, u64[longCount]
 * </pre>
 */
public final class BlueprintIO {
    public static final byte[] MAGIC_V1 = {'V', 'B', 'P', '1'};
    public static final byte[] MAGIC_V2 = {'V', 'B', 'P', '2'};
    /** 当前写出版本。 */
    public static final int VERSION = 2;

    private BlueprintIO() {
    }

    public static void write(Blueprint blueprint, OutputStream target) throws IOException {
        BufferedOutputStream buffered = new BufferedOutputStream(target, 64 * 1024);
        buffered.write(MAGIC_V2);
        DataOutputStream headerOut = new DataOutputStream(buffered);
        headerOut.writeShort(VERSION);
        byte[] headerBytes = encodeHeader(blueprint).getBytes(StandardCharsets.UTF_8);
        headerOut.writeInt(headerBytes.length);
        headerOut.write(headerBytes);
        headerOut.flush();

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

    /**
     * 只读头部：v2 直接读明文头（不解压 section），v1 只能完整解压后再取头部。
     */
    public static BlueprintHeader readHeader(InputStream source) throws IOException {
        BufferedInputStream buffered = new BufferedInputStream(source, 8 * 1024);
        byte[] magic = new byte[4];
        if (buffered.readNBytes(magic, 0, 4) != 4) {
            throw new IOException("not a Voidprint blueprint (truncated)");
        }
        if (Arrays.equals(magic, MAGIC_V2)) {
            DataInputStream in = new DataInputStream(buffered);
            int version = in.readUnsignedShort();
            if (version != VERSION) {
                throw new IOException("unsupported blueprint version " + version + " (expected " + VERSION + ")");
            }
            int headerLength = in.readInt();
            if (headerLength <= 0 || headerLength > 64 * 1024) {
                throw new IOException("invalid blueprint header length " + headerLength);
            }
            byte[] headerBytes = in.readNBytes(headerLength);
            if (headerBytes.length != headerLength) {
                throw new IOException("truncated blueprint header");
            }
            return parseHeader(new String(headerBytes, StandardCharsets.UTF_8));
        }
        if (Arrays.equals(magic, MAGIC_V1)) {
            // 老格式没有明文头，退回完整读取
            byte[] rest = buffered.readAllBytes();
            byte[] all = new byte[4 + rest.length];
            System.arraycopy(magic, 0, all, 0, 4);
            System.arraycopy(rest, 0, all, 4, rest.length);
            return read(new java.io.ByteArrayInputStream(all)).header();
        }
        throw new IOException("not a Voidprint blueprint (bad magic)");
    }

    public static Blueprint read(InputStream source) throws IOException {
        BufferedInputStream buffered = new BufferedInputStream(source, 64 * 1024);
        byte[] magic = new byte[4];
        if (buffered.readNBytes(magic, 0, 4) != 4) {
            throw new IOException("not a Voidprint blueprint (truncated)");
        }
        boolean v2 = Arrays.equals(magic, MAGIC_V2);
        if (!v2 && !Arrays.equals(magic, MAGIC_V1)) {
            throw new IOException("not a Voidprint blueprint (bad magic)");
        }
        DataInputStream head = new DataInputStream(buffered);
        int version = head.readUnsignedShort();
        if (v2 && version != VERSION) {
            throw new IOException("unsupported blueprint version " + version + " (expected " + VERSION + ")");
        }
        if (!v2 && version != 1) {
            throw new IOException("unsupported blueprint version " + version);
        }
        BlueprintHeader header = null;
        if (v2) {
            int headerLength = head.readInt();
            if (headerLength <= 0 || headerLength > 64 * 1024) {
                throw new IOException("invalid blueprint header length " + headerLength);
            }
            byte[] headerBytes = head.readNBytes(headerLength);
            if (headerBytes.length != headerLength) {
                throw new IOException("truncated blueprint header");
            }
            header = parseHeader(new String(headerBytes, StandardCharsets.UTF_8));
        }

        InflaterInputStream inflate = new InflaterInputStream(buffered, new java.util.zip.Inflater(), 64 * 1024);
        DataInputStream in = new DataInputStream(inflate);

        // v2 的 id / 显示名以明文头部为准（重命名只需改头部，不必解压重写负载）
        String id = in.readUTF();
        String displayName = in.readUTF();
        if (header != null) {
            id = header.id();
            displayName = header.displayName();
        }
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

    private static String encodeHeader(Blueprint blueprint) {
        int sections = 0;
        for (BlueprintSection section : blueprint.sections()) {
            if (section != null) {
                sections++;
            }
        }
        StringBuilder sb = new StringBuilder(256);
        sb.append("v=").append(VERSION).append('\n');
        sb.append("id=").append(escape(blueprint.id())).append('\n');
        sb.append("name=").append(escape(blueprint.displayName())).append('\n');
        sb.append("size=").append(blueprint.sizeX()).append('x').append(blueprint.sizeY())
                .append('x').append(blueprint.sizeZ()).append('\n');
        sb.append("anchor=").append(blueprint.anchorX()).append('x').append(blueprint.anchorZ()).append('\n');
        sb.append("blocks=").append(blueprint.blockCount()).append('\n');
        sb.append("palette=").append(blueprint.palette().size()).append('\n');
        sb.append("sections=").append(sections).append('\n');
        return sb.toString();
    }

    private static BlueprintHeader parseHeader(String text) throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            values.put(line.substring(0, eq), line.substring(eq + 1));
        }
        try {
            String id = unescape(values.getOrDefault("id", ""));
            String name = unescape(values.getOrDefault("name", ""));
            String[] size = values.getOrDefault("size", "0x0x0").split("x");
            String[] anchor = values.getOrDefault("anchor", "0x0").split("x");
            int sizeX = Integer.parseInt(size[0]);
            int sizeY = Integer.parseInt(size[1]);
            int sizeZ = Integer.parseInt(size[2]);
            int anchorX = Integer.parseInt(anchor[0]);
            int anchorZ = Integer.parseInt(anchor[1]);
            int blocks = Integer.parseInt(values.getOrDefault("blocks", "0"));
            int palette = Integer.parseInt(values.getOrDefault("palette", "0"));
            int sections = Integer.parseInt(values.getOrDefault("sections", "0"));
            if (id.isEmpty() || sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
                throw new IOException("incomplete blueprint header");
            }
            return new BlueprintHeader(id, name, sizeX, sizeY, sizeZ, anchorX, anchorZ, blocks, palette, sections);
        } catch (RuntimeException ex) {
            throw new IOException("malformed blueprint header: " + ex.getMessage(), ex);
        }
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String unescape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                sb.append(switch (next) {
                    case 'n' -> '\n';
                    case 'r' -> '\r';
                    case '\\' -> '\\';
                    default -> next;
                });
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}

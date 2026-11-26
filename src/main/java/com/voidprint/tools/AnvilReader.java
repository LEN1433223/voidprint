package com.voidprint.tools;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Anvil（{@code .mca}）只读遍历器：支持世界目录或打包成 zip 的存档。
 *
 * <p>只做两件事：列出区块、解码区块内的 block_states。完全不依赖 Minecraft 类，
 * 因此可以在 Gradle 的 {@code JavaExec} 里脱离游戏运行。
 */
public final class AnvilReader {
    private static final int SECTOR = 4096;

    private AnvilReader() {
    }

    /** 区块回调：{@code (chunkX, chunkZ, chunkRootCompound)}。 */
    public interface ChunkConsumer {
        void accept(int chunkX, int chunkZ, Map<String, Object> root) throws IOException;
    }

    /** 方块回调（避免每方块分配对象）。 */
    public interface BlockConsumer {
        void accept(int x, int y, int z, String stateKey);
    }

    public static void forEachChunk(Path save, ChunkConsumer consumer) throws IOException {
        if (Files.isDirectory(save)) {
            try (Stream<Path> walk = Files.walk(save)) {
                // 只读 region/ 下的 .mca：entities/ 与 poi/ 也是 .mca，但不是方块数据
                List<Path> regions = walk.filter(p -> p.getFileName().toString().endsWith(".mca"))
                        .filter(p -> p.getParent() != null
                                && p.getParent().getFileName().toString().equalsIgnoreCase("region"))
                        .sorted().toList();
                for (Path region : regions) {
                    readRegion(Files.readAllBytes(region), consumer);
                }
            }
            return;
        }
        try (ZipFile zip = new ZipFile(save.toFile())) {
            List<? extends ZipEntry> entries = Collections.list(zip.entries()).stream()
                    .filter(entry -> entry.getName().endsWith(".mca"))
                    .filter(entry -> entry.getName().replace('\\', '/').contains("/region/"))
                    .sorted(Comparator.comparing(ZipEntry::getName))
                    .toList();
            for (ZipEntry entry : entries) {
                try (InputStream in = zip.getInputStream(entry)) {
                    readRegion(in.readAllBytes(), consumer);
                }
            }
        }
    }

    private static void readRegion(byte[] region, ChunkConsumer consumer) throws IOException {
        if (region.length < 2 * SECTOR) {
            return;
        }
        for (int index = 0; index < 1024; index++) {
            int location = ((region[index * 4] & 0xFF) << 24) | ((region[index * 4 + 1] & 0xFF) << 16)
                    | ((region[index * 4 + 2] & 0xFF) << 8) | (region[index * 4 + 3] & 0xFF);
            int sectorOffset = location >>> 8;
            if (sectorOffset == 0) {
                continue;
            }
            int start = sectorOffset * SECTOR;
            if (start + 5 > region.length) {
                continue;
            }
            int length = ((region[start] & 0xFF) << 24) | ((region[start + 1] & 0xFF) << 16)
                    | ((region[start + 2] & 0xFF) << 8) | (region[start + 3] & 0xFF);
            if (length < 2 || start + 4 + length > region.length) {
                continue;
            }
            int compression = region[start + 4] & 0xFF;
            byte[] raw = new byte[length - 1];
            System.arraycopy(region, start + 5, raw, 0, raw.length);
            byte[] payload;
            try {
                switch (compression) {
                    case 1 -> payload = decompressGzip(raw);
                    case 2 -> payload = decompressInflater(raw);
                    case 3 -> payload = raw;
                    default -> {
                        continue;
                    }
                }
            } catch (IOException ex) {
                continue;
            }
            Map<String, Object> root;
            try {
                root = Nbt.read(payload);
            } catch (IOException ex) {
                continue;
            }
            consumer.accept(Nbt.intValue(root, "xPos", 0), Nbt.intValue(root, "zPos", 0), root);
        }
    }

    private static byte[] decompressGzip(byte[] raw) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(raw))) {
            return in.readAllBytes();
        }
    }

    private static byte[] decompressInflater(byte[] raw) throws IOException {
        try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(raw))) {
            return in.readAllBytes();
        }
    }

    /** 解码一个区块内的所有非空气方块；回调参数为世界坐标与状态键。 */
    @SuppressWarnings("unchecked")
    public static void forEachBlock(Map<String, Object> root, BlockConsumer consumer) {
        int chunkX = Nbt.intValue(root, "xPos", 0);
        int chunkZ = Nbt.intValue(root, "zPos", 0);
        for (Object sectionObject : Nbt.list(root, "sections")) {
            if (!(sectionObject instanceof Map<?, ?>)) {
                continue;
            }
            Map<String, Object> section = (Map<String, Object>) sectionObject;
            int sectionY = Nbt.intValue(section, "Y", 0);
            Map<String, Object> blockStates = Nbt.compound(section, "block_states");
            if (blockStates.isEmpty()) {
                continue;
            }
            List<Object> paletteList = Nbt.list(blockStates, "palette");
            if (paletteList.isEmpty()) {
                continue;
            }
            List<String> palette = new ArrayList<>(paletteList.size());
            for (Object paletteEntry : paletteList) {
                if (!(paletteEntry instanceof Map<?, ?> entryMap)) {
                    palette.add("minecraft:air");
                    continue;
                }
                palette.add(stateKey((Map<String, Object>) entryMap));
            }
            Object data = blockStates.get("data");
            if (data instanceof long[] packed) {
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
                int perLong = 64 / bits;
                long mask = (1L << bits) - 1;
                for (int i = 0; i < 4096; i++) {
                    int wordIndex = i / perLong;
                    if (wordIndex >= packed.length) {
                        break;
                    }
                    int local = (int) ((packed[wordIndex] >>> ((i % perLong) * bits)) & mask);
                    String key = local < palette.size() ? palette.get(local) : "minecraft:air";
                    if (!isAir(key)) {
                        consumer.accept(chunkX * 16 + (i & 15), sectionY * 16 + ((i >> 8) & 15),
                                chunkZ * 16 + ((i >> 4) & 15), key);
                    }
                }
            } else if (palette.size() == 1 && !isAir(palette.get(0))) {
                String key = palette.get(0);
                for (int i = 0; i < 4096; i++) {
                    consumer.accept(chunkX * 16 + (i & 15), sectionY * 16 + ((i >> 8) & 15),
                            chunkZ * 16 + ((i >> 4) & 15), key);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static String stateKey(Map<String, Object> paletteEntry) {
        Object nameValue = paletteEntry.get("Name");
        String name = nameValue instanceof String string ? string : "minecraft:air";
        Map<String, Object> properties = Nbt.compound(paletteEntry, "Properties");
        if (properties.isEmpty()) {
            return name;
        }
        StringBuilder builder = new StringBuilder(name).append('[');
        boolean first = true;
        for (Map.Entry<String, Object> entry : properties.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .toList()) {
            if (!first) {
                builder.append(',');
            }
            builder.append(entry.getKey()).append('=').append(entry.getValue());
            first = false;
        }
        return builder.append(']').toString();
    }

    private static boolean isAir(String key) {
        int colon = key.indexOf(':');
        int bracket = key.indexOf('[');
        String path = key.substring(colon < 0 ? 0 : colon + 1, bracket < 0 ? key.length() : bracket);
        return path.equals("air") || path.equals("cave_air") || path.equals("void_air") || path.equals("structure_void");
    }
}

package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintBuilder;
import com.voidprint.blueprint.BlueprintIO;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 把一块 3×3 的仪式之石"镶嵌"进蓝图某一侧的外表面：正面取每列最小 z，背面取每列最大 z，
 * 因此镶嵌必然落在可见的立面上，而不是埋进内部。
 *
 * <pre>
 * gradlew.bat scanBlueprint -Pbp=lilac_sanctum -Pside=back            # 看背面高度剖面
 * gradlew.bat inlayStone    -Pbp=lilac_sanctum -Pstone=recall_stone -Pside=back -Pcenter=true
 * gradlew.bat inlayStone    -Pall=true                                # 七块之石按 PLAN 镶进正面
 * gradlew.bat inlayStone    -Pseal=true                               # 补掉面板背后的空气缝
 * </pre>
 */
public final class InlayStone {
    private static final Path BLUEPRINT_DIR = Path.of("src/main/resources/data/voidprint/blueprints");

    /** 六种仪式之石在各自建筑正面的镶嵌位置（回名石在背面，见 docs/BUILDINGS.md）。 */
    private static final String[][] PLAN = {
            {"aurora_sanctum", "refine_stone", "2"},
            {"ivory_codex", "epitaph_stone", "4"},
            {"pyre_offering", "pyre_stone", "2"},
            {"moon_porcelain", "absinthe_stone", "3"},
            {"aurea", "ward_stone", "2"},
            {"zenith_crown", "curse_stone", "8"},
    };

    private InlayStone() {
    }

    public static void main(String[] args) throws Exception {
        String id = null;
        String stone = null;
        int yStart = 4;
        boolean scan = false;
        boolean dryRun = false;
        boolean all = false;
        boolean seal = false;
        boolean center = false;
        String side = "front";
        String render = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--id" -> id = args[++i];
                case "--stone" -> stone = args[++i];
                case "--y" -> yStart = Integer.parseInt(args[++i]);
                case "--scan" -> scan = true;
                case "--dry-run" -> dryRun = true;
                case "--all" -> all = true;
                case "--seal" -> seal = true;
                case "--side" -> side = args[++i];
                case "--center" -> center = true;
                case "--render" -> render = args[++i];
                default -> throw new IllegalArgumentException("unknown argument: " + args[i]);
            }
        }
        if (all) {
            for (String[] entry : PLAN) {
                inlayOne(entry[0], entry[1], Integer.parseInt(entry[2]), dryRun, "front");
            }
            return;
        }
        if (seal) {
            if (id != null && stone != null) {
                sealOne(id, stone, dryRun);
            } else {
                for (String[] entry : PLAN) {
                    sealOne(entry[0], entry[1], dryRun);
                }
            }
            return;
        }
        if (id == null) {
            throw new IllegalArgumentException("missing --id <blueprint>");
        }
        Path file = BLUEPRINT_DIR.resolve(id + ".bp");
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("no such blueprint file: " + file);
        }
        Blueprint blueprint;
        try (var in = new BufferedInputStream(Files.newInputStream(file))) {
            blueprint = BlueprintIO.read(in);
        }
        if (center) {
            yStart = Math.max(0, (blueprint.sizeY() - 3) / 2);
        }
        if (render != null) {
            renderFront(blueprint, Path.of(render), yStart, side);
            return;
        }
        if (scan) {
            scan(blueprint, yStart, side);
            return;
        }
        if (stone == null) {
            throw new IllegalArgumentException("missing --stone <block id without namespace, e.g. refine_stone>");
        }
        apply(blueprint, file, stone, yStart, dryRun, side);
    }

    private static void inlayOne(String id, String stone, int yStart, boolean dryRun, String side) throws IOException {
        Path file = BLUEPRINT_DIR.resolve(id + ".bp");
        Blueprint blueprint;
        try (var in = new BufferedInputStream(Files.newInputStream(file))) {
            blueprint = BlueprintIO.read(in);
        }
        apply(blueprint, file, stone, yStart, dryRun, side);
    }

    private static void scan(Blueprint blueprint, int maxY, String side) {
        int cx = centerX(blueprint);
        System.out.printf(Locale.ROOT, "%s %dx%dx%d anchor=(%d,%d) %s-surface profile (center x=%d):%n",
                blueprint.id(), blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ(),
                blueprint.anchorX(), blueprint.anchorZ(), side, cx);
        for (int y = 0; y < Math.min(maxY, blueprint.sizeY()); y++) {
            StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "  y=%-3d", y));
            for (int dx = -1; dx <= 1; dx++) {
                int x = cx + dx;
                if (x < 0 || x >= blueprint.sizeX()) {
                    line.append("   [out of range]");
                    continue;
                }
                int z = surface(blueprint, x, y, side);
                if (z < 0) {
                    line.append(String.format(Locale.ROOT, "  x%+d:none", dx));
                } else {
                    line.append(String.format(Locale.ROOT, "  x%+d:z=%-4d %s", dx, z,
                            shorten(blueprint.stateKey(blueprint.paletteIndexAt(x, y, z)))));
                }
            }
            System.out.println(line);
        }
    }

    private static void apply(Blueprint blueprint, Path file, String stoneBlock, int yStart, boolean dryRun,
                              String side) throws IOException {
        int cx = centerX(blueprint);
        String stoneKey = "voidprint:" + stoneBlock;
        List<int[]> targets = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (int dy = 0; dy < 3; dy++) {
            int y = yStart + dy;
            if (y >= blueprint.sizeY()) {
                problems.add(String.format(Locale.ROOT, "y=%d out of range", y));
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                int x = cx + dx;
                if (x < 0 || x >= blueprint.sizeX()) {
                    problems.add(String.format(Locale.ROOT, "x=%d out of range", x));
                    continue;
                }
                int z = surface(blueprint, x, y, side);
                if (z < 0) {
                    problems.add(String.format(Locale.ROOT, "x=%d y=%d has no solid %s cell", x, y, side));
                    continue;
                }
                // 每格都压在自己那一列的最外层表面上，保证一定看得见；
                // 台阶式立面会自然形成阶梯状镶嵌，缝隙由 --seal 补成之石，不会悬空。
                targets.add(new int[]{x, y, z});
            }
        }
        System.out.printf(Locale.ROOT, "%s: %d/9 inlay cells resolved (%s side)%n",
                blueprint.id(), targets.size(), side);
        for (int[] t : targets) {
            System.out.printf(Locale.ROOT, "  (%d,%d,%d) was %s%n", t[0], t[1], t[2],
                    shorten(blueprint.stateKey(blueprint.paletteIndexAt(t[0], t[1], t[2]))));
        }
        if (!problems.isEmpty()) {
            problems.forEach(p -> System.out.println("  PROBLEM " + p));
        }
        if (targets.size() != 9) {
            throw new IllegalStateException("inlay needs exactly 9 cells, got " + targets.size());
        }
        if (dryRun) {
            System.out.println("dry run: nothing written");
            return;
        }
        BlueprintBuilder builder = rebuild(blueprint);
        int stonePalette = builder.paletteId(stoneKey);
        for (int[] t : targets) {
            builder.put(t[0], t[1], t[2], stonePalette);
        }
        write(file, builder.build());
        System.out.printf(Locale.ROOT, "wrote %s: %d blocks (+9 %s), %d bytes%n",
                file.getFileName(), builder.blockCount(), stoneKey, Files.size(file));
    }

    /** 修补镶嵌面板背后的空气缝：之石若比所在列的墙面更靠前，就把中间的空气补成之石，避免悬空。 */
    private static void sealOne(String id, String stone, boolean dryRun) throws IOException {
        Path file = BLUEPRINT_DIR.resolve(id + ".bp");
        Blueprint blueprint;
        try (var in = new BufferedInputStream(Files.newInputStream(file))) {
            blueprint = BlueprintIO.read(in);
        }
        String stoneKey = "voidprint:" + stone;
        List<int[]> fills = new ArrayList<>();
        for (int y = 0; y < blueprint.sizeY(); y++) {
            for (int x = 0; x < blueprint.sizeX(); x++) {
                for (int z = 0; z < blueprint.sizeZ(); z++) {
                    int pi = blueprint.paletteIndexAt(x, y, z);
                    if (pi < 0 || !stoneKey.equals(blueprint.stateKey(pi))) {
                        continue;
                    }
                    for (int z2 = z + 1; z2 < Math.min(blueprint.sizeZ(), z + 5); z2++) {
                        int behind = blueprint.paletteIndexAt(x, y, z2);
                        if (behind < 0 || blueprint.air(behind)) {
                            fills.add(new int[]{x, y, z2});
                            continue;
                        }
                        break;
                    }
                }
            }
        }
        if (fills.isEmpty()) {
            System.out.printf(Locale.ROOT, "%s: no gaps behind %s%n", id, stoneKey);
            return;
        }
        System.out.printf(Locale.ROOT, "%s: sealing %d air cell(s) behind %s%n", id, fills.size(), stoneKey);
        if (dryRun) {
            return;
        }
        BlueprintBuilder builder = rebuild(blueprint);
        int stonePalette = builder.paletteId(stoneKey);
        for (int[] f : fills) {
            builder.put(f[0], f[1], f[2], stonePalette);
        }
        write(file, builder.build());
        System.out.printf(Locale.ROOT, "sealed %s: %d blocks, %d bytes%n",
                file.getFileName(), builder.blockCount(), Files.size(file));
    }

    private static BlueprintBuilder rebuild(Blueprint blueprint) {
        BlueprintBuilder builder = new BlueprintBuilder(blueprint.id(), blueprint.displayName());
        builder.size(blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ());
        builder.anchor(blueprint.anchorX(), blueprint.anchorZ());
        builder.airPaletteId(builder.paletteId("minecraft:air"));
        for (int y = 0; y < blueprint.sizeY(); y++) {
            for (int x = 0; x < blueprint.sizeX(); x++) {
                for (int z = 0; z < blueprint.sizeZ(); z++) {
                    int paletteIndex = blueprint.paletteIndexAt(x, y, z);
                    if (paletteIndex < 0 || blueprint.air(paletteIndex)) {
                        continue;
                    }
                    builder.put(x, y, z, builder.paletteId(blueprint.stateKey(paletteIndex)));
                }
            }
        }
        return builder;
    }

    private static void write(Path file, Blueprint updated) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (var out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
            BlueprintIO.write(updated, out);
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** 把某一侧最外层表面画成 PNG（用于肉眼确认镶嵌位置是否明显）。 */
    private static void renderFront(Blueprint blueprint, Path out, int maxY, String side) throws IOException {
        int cx = centerX(blueprint);
        int xs = cx - 10;
        int xe = cx + 10;
        int h = Math.min(maxY, blueprint.sizeY());
        int scale = 10;
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(
                (xe - xs + 1) * scale, h * scale, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(new java.awt.Color(16, 14, 20));
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        for (int y = 0; y < h; y++) {
            for (int x = xs; x <= xe; x++) {
                if (x < 0 || x >= blueprint.sizeX()) {
                    continue;
                }
                int z = surface(blueprint, x, y, side);
                java.awt.Color colour;
                if (z < 0) {
                    colour = new java.awt.Color(16, 14, 20);
                } else {
                    String key = blueprint.stateKey(blueprint.paletteIndexAt(x, y, z));
                    if (key.startsWith("voidprint:")) {
                        colour = stoneColour(key);
                    } else {
                        int hash = key.hashCode();
                        int r = 60 + (hash & 0x3F);
                        int gg = 60 + ((hash >> 6) & 0x3F);
                        int b = 60 + ((hash >> 12) & 0x3F);
                        colour = new java.awt.Color(r, gg, b);
                    }
                }
                g.setColor(colour);
                g.fillRect((x - xs) * scale, (h - 1 - y) * scale, scale, scale);
            }
        }
        g.dispose();
        javax.imageio.ImageIO.write(image, "png", out.toFile());
        System.out.printf(Locale.ROOT, "%s: rendered %s elevation (-10..+10) x 0..%d -> %s%n",
                blueprint.id(), side, h - 1, out);
    }

    private static java.awt.Color stoneColour(String key) {
        if (key.contains("refine_stone")) {
            return new java.awt.Color(255, 150, 40);
        }
        if (key.contains("recall_stone")) {
            return new java.awt.Color(190, 130, 255);
        }
        if (key.contains("epitaph_stone")) {
            return new java.awt.Color(110, 230, 220);
        }
        if (key.contains("pyre_stone")) {
            return new java.awt.Color(255, 70, 50);
        }
        if (key.contains("absinthe_stone")) {
            return new java.awt.Color(120, 240, 110);
        }
        if (key.contains("ward_stone")) {
            return new java.awt.Color(255, 215, 90);
        }
        if (key.contains("curse_stone")) {
            return new java.awt.Color(240, 235, 160);
        }
        return java.awt.Color.WHITE;
    }

    /** 某一侧的最外层实心格：front 取最小 z，back 取最大 z；没有实心格返回 -1。 */
    private static int surface(Blueprint blueprint, int x, int y, String side) {
        if ("back".equalsIgnoreCase(side)) {
            for (int z = blueprint.sizeZ() - 1; z >= 0; z--) {
                if (blueprint.solid(x, y, z)) {
                    return z;
                }
            }
            return -1;
        }
        for (int z = 0; z < blueprint.sizeZ(); z++) {
            if (blueprint.solid(x, y, z)) {
                return z;
            }
        }
        return -1;
    }

    private static int centerX(Blueprint blueprint) {
        return blueprint.anchorX() >= 0 && blueprint.anchorX() < blueprint.sizeX()
                ? blueprint.anchorX() : blueprint.sizeX() / 2;
    }

    private static String shorten(String key) {
        return key.length() > 42 ? key.substring(0, 39) + "..." : key;
    }
}

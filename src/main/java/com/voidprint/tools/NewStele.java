package com.voidprint.tools;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 新石碑脚手架：生成方块状态 / 模型 / 物品模型 / 掉落表 / 三张 16×16 贴图，并打印要加进
 * {@code SteleCatalog.SPECS} 的那一行。
 *
 * <p>用法（可一次给多座）：
 * <pre>
 * java com.voidprint.tools.NewStele --root src/main/resources \
 *      --spec curse_stele:zenith_crown:12:EDE6D6:F2DFA0 \
 *      --spec codex_stele:ivory_codex:8:EDE6DA:8E6FD0
 * </pre>
 *
 * <p>规格格式：{@code blockId:blueprintId:light:bodyHex:accentHex}。
 * 只生成资源，不改 Java —— 规格表那一行由人加，避免生成器把拼写错误藏起来（{@code verifySteles} 会兜底）。
 */
public final class NewStele {
    private NewStele() {
    }

    public static void main(String[] args) throws IOException {
        Path root = Path.of("src/main/resources");
        for (int i = 0; i < args.length; i++) {
            if ("--root".equals(args[i])) {
                root = Path.of(args[++i]);
            } else if ("--spec".equals(args[i])) {
                generate(root, args[++i]);
            } else {
                throw new IllegalArgumentException("unknown argument: " + args[i]);
            }
        }
    }

    private static void generate(Path root, String spec) throws IOException {
        String[] parts = spec.split(":");
        if (parts.length != 5) {
            throw new IllegalArgumentException("bad --spec (want id:blueprint:light:body:accent): " + spec);
        }
        String id = parts[0];
        String blueprint = parts[1];
        int light = Integer.parseInt(parts[2]);
        Color body = new Color(Integer.parseInt(parts[3], 16));
        Color accent = new Color(Integer.parseInt(parts[4], 16));

        Path assets = root.resolve("assets/voidprint");
        write(assets.resolve("blockstates/" + id + ".json"), blockstate(id));
        write(assets.resolve("models/block/" + id + ".json"), blockModel(id));
        write(assets.resolve("models/item/" + id + ".json"), "{\n  \"parent\": \"voidprint:block/" + id + "\"\n}\n");
        write(root.resolve("data/voidprint/loot_table/blocks/" + id + ".json"), lootTable(id));

        BufferedImage front = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage side = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage top = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        drawFront(front, body, accent);
        drawSide(side, body, accent);
        drawTop(top, body, accent);
        Path textureDir = assets.resolve("textures/block");
        Files.createDirectories(textureDir);
        ImageIO.write(front, "png", textureDir.resolve(id + "_front.png").toFile());
        ImageIO.write(side, "png", textureDir.resolve(id + "_side.png").toFile());
        ImageIO.write(top, "png", textureDir.resolve(id + "_top.png").toFile());

        System.out.printf("generated %s (blueprint %s, light %d)%n", id, blueprint, light);
        System.out.printf("catalog row: new SteleSpec(\"%s\", \"%s\", %d),%n", id, blueprint, light);
    }

    private static String blockstate(String id) {
        StringBuilder sb = new StringBuilder("{\n  \"variants\": {\n");
        String[] facings = {"north", "east", "south", "west"};
        int[] rotations = {0, 90, 180, 270};
        for (int i = 0; i < facings.length; i++) {
            // 注意：模型路径的收尾引号必须无条件写出来（之前 rotation==0 时漏了，导致整份方块状态非法、
            // 放下后变成紫黑"缺失模型"，而物品模型是另一条路径所以看起来正常）
            sb.append("    \"facing=").append(facings[i]).append("\": { \"model\": \"voidprint:block/")
                    .append(id).append("\"");
            if (rotations[i] != 0) {
                sb.append(", \"y\": ").append(rotations[i]);
            }
            sb.append(" }").append(i < facings.length - 1 ? "," : "").append("\n");
        }
        return sb.append("  }\n}\n").toString();
    }

    private static String blockModel(String id) {
        return """
                {
                  "parent": "minecraft:block/cube",
                  "textures": {
                    "down": "voidprint:block/%1$s_top",
                    "up": "voidprint:block/%1$s_top",
                    "north": "voidprint:block/%1$s_front",
                    "south": "voidprint:block/%1$s_side",
                    "east": "voidprint:block/%1$s_side",
                    "west": "voidprint:block/%1$s_side",
                    "particle": "voidprint:block/%1$s_side"
                  }
                }
                """.formatted(id);
    }

    private static String lootTable(String id) {
        return """
                {
                  "type": "minecraft:block",
                  "pools": [
                    {
                      "rolls": 1,
                      "entries": [
                        { "type": "minecraft:item", "name": "voidprint:%s" }
                      ],
                      "conditions": [
                        { "condition": "minecraft:survives_explosion" }
                      ]
                    }
                  ]
                }
                """.formatted(id);
    }

    private static void drawFront(BufferedImage image, Color body, Color accent) {
        Graphics2D g = image.createGraphics();
        g.setColor(body);
        g.fillRect(0, 0, 16, 16);
        Color dark = darken(accent, 0.45);
        Color light = brighten(accent, 0.35);
        g.setColor(light);
        g.drawRect(1, 1, 14, 14);
        g.setColor(dark);
        g.drawRect(2, 2, 12, 12);
        g.setColor(accent);
        g.drawRect(3, 3, 10, 10);
        // 中央印记
        g.setColor(dark);
        g.fillRect(5, 5, 6, 6);
        g.setColor(accent);
        g.drawRect(6, 6, 4, 4);
        g.setColor(light);
        g.fillRect(7, 7, 2, 2);
        // 顶部方向指示（朝向正面）
        g.setColor(accent);
        g.fillRect(7, 0, 2, 4);
        g.setColor(light);
        g.fillRect(7, 0, 1, 3);
        g.dispose();
    }

    private static void drawSide(BufferedImage image, Color body, Color accent) {
        Graphics2D g = image.createGraphics();
        g.setColor(body);
        g.fillRect(0, 0, 16, 16);
        g.setColor(darken(body, 0.62));
        g.fillRect(3, 0, 1, 16);
        g.fillRect(11, 0, 1, 16);
        g.setColor(brighten(body, 0.22));
        g.fillRect(4, 0, 1, 16);
        g.fillRect(12, 0, 1, 16);
        g.setColor(accent);
        g.fillRect(7, 6, 2, 2);
        g.dispose();
    }

    private static void drawTop(BufferedImage image, Color body, Color accent) {
        Graphics2D g = image.createGraphics();
        g.setColor(darken(accent, 0.35));
        g.fillRect(0, 0, 16, 16);
        Color bright = brighten(body, 0.4);
        g.setColor(bright);
        int[] xs = {8, 12, 9, 9, 7, 7, 4};
        int[] ys = {1, 6, 6, 12, 12, 6, 6};
        g.fillPolygon(xs, ys, xs.length);
        g.setColor(darken(accent, 0.55));
        g.drawPolygon(xs, ys, xs.length);
        g.dispose();
    }

    private static Color darken(Color color, double factor) {
        return new Color(clamp(color.getRed() * factor), clamp(color.getGreen() * factor),
                clamp(color.getBlue() * factor), color.getAlpha());
    }

    private static Color brighten(Color color, double factor) {
        return new Color(
                clamp(color.getRed() + (255 - color.getRed()) * factor),
                clamp(color.getGreen() + (255 - color.getGreen()) * factor),
                clamp(color.getBlue() + (255 - color.getBlue()) * factor),
                color.getAlpha());
    }

    private static int clamp(double value) {
        return (int) Math.max(0, Math.min(255, Math.round(value)));
    }

    private static void write(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }
}

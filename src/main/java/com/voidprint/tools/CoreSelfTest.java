package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintBuilder;
import com.voidprint.blueprint.BlueprintIO;
import com.voidprint.blueprint.BlueprintTransform;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 纯 Java 核心自检：蓝图格式往返、四向旋转变换、锚点语义、损坏文件拒绝。
 *
 * <p>不依赖 Minecraft，因此可以在 Gradle 的 {@code verifyCore} 任务里直接跑。
 */
public final class CoreSelfTest {
    private static final List<String> FAILURES = new ArrayList<>();

    private CoreSelfTest() {
    }

    public static void main(String[] args) throws Exception {
        roundTrip();
        rotations();
        corruptFileRejected();
        if (!FAILURES.isEmpty()) {
            System.err.println("VOIDPRINT CORE SELF TEST FAILED:");
            FAILURES.forEach(failure -> System.err.println(" - " + failure));
            System.exit(1);
        }
        System.out.println("VOIDPRINT CORE SELF TEST PASSED");
    }

    private static void roundTrip() throws IOException {
        int sizeX = 21;
        int sizeY = 19;
        int sizeZ = 17;
        BlueprintBuilder builder = new BlueprintBuilder("selftest", "Self Test");
        builder.size(sizeX, sizeY, sizeZ);
        int air = builder.paletteId("minecraft:air");
        builder.airPaletteId(air);
        int stone = builder.paletteId("minecraft:stone");
        int stairs = builder.paletteId("minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]");
        int glow = builder.paletteId("minecraft:glowstone");

        Random random = new Random(1234);
        String[][][] expected = new String[sizeX][sizeY][sizeZ];
        int placed = 0;
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    int roll = random.nextInt(10);
                    if (roll < 5) {
                        expected[x][y][z] = "minecraft:air";
                        continue;
                    }
                    String key = roll < 7 ? "minecraft:stone"
                            : roll < 9 ? "minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]"
                            : "minecraft:glowstone";
                    expected[x][y][z] = key;
                    int id = key.startsWith("minecraft:stone") ? stone : key.startsWith("minecraft:oak") ? stairs : glow;
                    builder.put(x, y, z, id);
                    placed++;
                }
            }
        }

        Blueprint blueprint = builder.build();
        check(blueprint.blockCount() == placed, "block count " + blueprint.blockCount() + " != " + placed);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BlueprintIO.write(blueprint, out);
        byte[] bytes = out.toByteArray();
        check(bytes.length > 0, "empty blueprint payload");

        Blueprint reread;
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) {
            reread = BlueprintIO.read(in);
        }

        check(reread.id().equals("selftest"), "id mismatch");
        check(reread.sizeX() == sizeX && reread.sizeY() == sizeY && reread.sizeZ() == sizeZ, "size mismatch");
        check(reread.blockCount() == placed, "reread block count mismatch");
        int mismatches = 0;
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    int index = reread.paletteIndexAt(x, y, z);
                    String actual = index < 0 ? "minecraft:air" : reread.stateKey(index);
                    if (!actual.equals(expected[x][y][z])) {
                        mismatches++;
                    }
                }
            }
        }
        check(mismatches == 0, "state mismatches after round trip: " + mismatches);
        System.out.printf("round trip: %d blocks, %d bytes, %d states%n", placed, bytes.length, reread.palette().size());
    }

    private static void rotations() {
        BlueprintBuilder builder = new BlueprintBuilder("rotation", "Rotation");
        builder.size(5, 3, 9);
        int air = builder.paletteId("minecraft:air");
        builder.airPaletteId(air);
        int stone = builder.paletteId("minecraft:stone");
        builder.put(2, 0, 0, stone);
        builder.put(4, 0, 8, stone);
        builder.anchor(2, 0);
        Blueprint blueprint = builder.build();

        int anchorX = 100;
        int anchorY = 64;
        int anchorZ = -40;
        // The anchor cell maps onto the binding block itself.
        for (int rotation = 0; rotation < 4; rotation++) {
            BlueprintTransform transform = new BlueprintTransform(anchorX, anchorY, anchorZ, rotation, blueprint.header());
            check(transform.worldX(blueprint.anchorX(), blueprint.anchorZ()) == anchorX,
                    "anchor x mismatch at rotation " + rotation);
            check(transform.worldZ(blueprint.anchorX(), blueprint.anchorZ()) == anchorZ,
                    "anchor z mismatch at rotation " + rotation);
            check(transform.worldY(0) == anchorY + 1, "lowest layer must sit directly above the binding block");
        }

        // Blueprint front is local -Z; rotation 0 keeps it facing -Z, rotation 2 flips it to +Z.
        BlueprintTransform north = new BlueprintTransform(0, 0, 0, 0, blueprint.header());
        BlueprintTransform south = new BlueprintTransform(0, 0, 0, 2, blueprint.header());
        check(north.worldZ(0, 0) < north.worldZ(0, 8), "rotation 0 must face -Z");
        check(south.worldZ(0, 0) > south.worldZ(0, 8), "rotation 2 must face +Z");

        // Yaw mapping: player facing +Z (yaw 0) => rotation 2; facing -Z (yaw 180) => rotation 0.
        check(BlueprintTransform.rotationFromYaw(0.0F) == 2, "yaw 0 -> rotation 2");
        check(BlueprintTransform.rotationFromYaw(90.0F) == 3, "yaw 90 -> rotation 3");
        check(BlueprintTransform.rotationFromYaw(180.0F) == 0, "yaw 180 -> rotation 0");
        check(BlueprintTransform.rotationFromYaw(-90.0F) == 1, "yaw -90 -> rotation 1");

        // Rotated bounds must keep the 555x207 footprint (swapped) for 90/270.
        check(north.maxWorldX() - north.minWorldX() + 1 == 5, "rotation 0 spans local X");
        BlueprintTransform quarter = new BlueprintTransform(0, 0, 0, 1, blueprint.header());
        check(quarter.maxWorldX() - quarter.minWorldX() + 1 == 9, "rotation 1 spans local Z");
        System.out.println("rotations: anchor/front/bounds OK");
    }

    private static void corruptFileRejected() {
        BlueprintBuilder builder = new BlueprintBuilder("broken", "Broken");
        builder.size(4, 4, 4);
        int air = builder.paletteId("minecraft:air");
        builder.airPaletteId(air);
        builder.put(1, 1, 1, builder.paletteId("minecraft:stone"));
        builder.anchor(1, 1);
        byte[] bytes;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            BlueprintIO.write(builder.build(), out);
            bytes = out.toByteArray();
        } catch (IOException ex) {
            FAILURES.add("could not write fixture: " + ex);
            return;
        }
        boolean rejected = false;
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes, 0, bytes.length - 8)) {
            BlueprintIO.read(in);
        } catch (IOException expected) {
            rejected = true;
        }
        check(rejected, "truncated blueprint must be rejected");

        byte[] wrongMagic = bytes.clone();
        wrongMagic[0] = 'X';
        boolean magicRejected = false;
        try (ByteArrayInputStream in = new ByteArrayInputStream(wrongMagic)) {
            BlueprintIO.read(in);
        } catch (IOException expected) {
            magicRejected = true;
        }
        check(magicRejected, "wrong magic must be rejected");
        System.out.println("corruption handling: OK");
        checkSteleCatalog();
    }

    /** 石碑清单不变量：id 合法 / 不重复 / 光照范围 / 蓝图命名规范。 */
    private static void checkSteleCatalog() {
        var specs = com.voidprint.stele.SteleCatalog.SPECS;
        check(!specs.isEmpty(), "stele catalog must not be empty");
        java.util.Set<String> blockIds = new java.util.HashSet<>();
        java.util.Set<String> blueprintIds = new java.util.HashSet<>();
        for (var spec : specs) {
            check(spec.blockId().matches("[a-z0-9_]{1,48}"), "invalid stele block id: " + spec.blockId());
            check(spec.blueprintId().matches("[a-z0-9_]{1,48}"), "invalid blueprint id: " + spec.blueprintId());
            check(spec.light() >= 0 && spec.light() <= 15, "stele light out of range: " + spec.blockId());
            check(blockIds.add(spec.blockId()), "duplicate stele block id: " + spec.blockId());
            check(blueprintIds.add(spec.blueprintId()), "duplicate stele blueprint id: " + spec.blueprintId());
            check(spec.translationKey().equals("block.voidprint." + spec.blockId()),
                    "unexpected translation key: " + spec.translationKey());
        }
        check(com.voidprint.stele.SteleCatalog.byBlockId(specs.getFirst().blockId()).isPresent(),
                "catalog lookup by block id must work");
        System.out.println("stele catalog: OK (" + specs.size() + " steles)");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            FAILURES.add(message);
        }
    }
}

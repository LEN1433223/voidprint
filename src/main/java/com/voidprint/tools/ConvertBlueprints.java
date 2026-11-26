package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintIO;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * 把现有 {@code .bp} 重新写成当前格式（v2：明文头部 + deflate 负载）。
 * 旧文件是 v1，读得到但没有明文头部；重写一次后 {@code BlueprintLibrary.header()} 就是 O(1) 的。
 *
 * <pre>
 * gradlew.bat convertBlueprints
 * </pre>
 */
public final class ConvertBlueprints {
    private ConvertBlueprints() {
    }

    public static void main(String[] args) throws Exception {
        Path directory = args.length > 0
                ? Path.of(args[0])
                : Path.of("src/main/resources/data/voidprint/blueprints");
        if (!Files.isDirectory(directory)) {
            throw new IllegalArgumentException("not a directory: " + directory);
        }
        List<Path> files;
        try (Stream<Path> stream = Files.list(directory)) {
            files = stream.filter(path -> path.getFileName().toString().endsWith(".bp")).sorted().toList();
        }
        for (Path file : files) {
            Blueprint blueprint;
            try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
                blueprint = BlueprintIO.read(in);
            }
            long before = Files.size(file);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                BlueprintIO.write(blueprint, out);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            long after = Files.size(file);
            Blueprint check;
            try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
                check = BlueprintIO.read(in);
            }
            boolean same = check.blockCount() == blueprint.blockCount()
                    && check.sizeX() == blueprint.sizeX() && check.sizeY() == blueprint.sizeY()
                    && check.sizeZ() == blueprint.sizeZ()
                    && check.displayName().equals(blueprint.displayName());
            System.out.printf(Locale.ROOT, "%-20s %d -> %d bytes  %s  (%dx%dx%d, %d blocks)%n",
                    file.getFileName(), before, after, same ? "OK" : "MISMATCH",
                    check.sizeX(), check.sizeY(), check.sizeZ(), check.blockCount());
            if (!same) {
                throw new IllegalStateException("round trip mismatch for " + file);
            }
        }
        System.out.println("converted " + files.size() + " blueprint(s) to the current format");
    }
}

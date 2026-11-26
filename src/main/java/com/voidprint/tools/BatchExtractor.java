package com.voidprint.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 批量提取：按 manifest（TSV）把多个存档里的建筑一次性抽成蓝图，并逐条断言尺寸 / 方块数。
 *
 * <p>manifest 列：{@code folder<TAB>blueprintId<TAB>name<TAB>expectedDims<TAB>expectedBlocks}；
 * {@code expectedDims}/{@code expectedBlocks} 写 {@code ?} 表示首次提取时不做断言
 * （首次运行会把实测值打印出来，回填即可）。
 *
 * <p>任何一条失败都继续跑完其余条目，最后汇总并以非零退出码结束，便于 CI / Gradle 捕获。
 */
public final class BatchExtractor {
    private BatchExtractor() {
    }

    public static void main(String[] args) throws Exception {
        Path manifest = null;
        Path outDir = Path.of("src/main/resources/data/voidprint/blueprints");
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--manifest" -> manifest = Path.of(args[++i]);
                case "--out" -> outDir = Path.of(args[++i]);
                default -> throw new IllegalArgumentException("unknown argument: " + args[i]);
            }
        }
        if (manifest == null || !Files.isRegularFile(manifest)) {
            throw new IllegalArgumentException("missing --manifest <tsv>");
        }
        Files.createDirectories(outDir);

        List<String> failures = new ArrayList<>();
        List<String[]> results = new ArrayList<>();
        int total = 0;
        for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            if (parts.length < 5) {
                throw new IllegalArgumentException("bad manifest row (expected 5 columns): " + line);
            }
            String folder = parts[0].trim();
            String id = parts[1].trim();
            String name = parts[2].trim();
            String expectedDims = parts[3].trim();
            String expectedBlocks = parts[4].trim();
            Path save = manifest.getParent().resolve(folder).resolve("Java 1.21.1 地图存档.zip");
            total++;
            if (!Files.isRegularFile(save)) {
                failures.add(id + ": save not found at " + save);
                continue;
            }
            List<String> extractArgs = new ArrayList<>(List.of(
                    "--save", save.toAbsolutePath().toString(),
                    "--id", id,
                    "--name", name,
                    "--out", outDir.toAbsolutePath().toString()));
            if (!"?".equals(expectedDims) && !expectedDims.isEmpty()) {
                extractArgs.add("--expect-dims");
                extractArgs.add(expectedDims);
            }
            if (!"?".equals(expectedBlocks) && !expectedBlocks.isEmpty()) {
                extractArgs.add("--expect-blocks");
                extractArgs.add(expectedBlocks);
            }
            System.out.println("==== [" + total + "] " + id + "  <- " + save);
            try {
                BlueprintExtractor.main(extractArgs.toArray(String[]::new));
                results.add(new String[]{id, name, "OK"});
            } catch (Exception ex) {
                failures.add(id + ": " + ex.getMessage());
                results.add(new String[]{id, name, "FAILED: " + ex.getMessage()});
                System.err.println("[batch] " + id + " failed: " + ex.getMessage());
            }
        }

        System.out.println();
        System.out.printf(Locale.ROOT, "[batch] %d entr(ies), %d failed%n", total, failures.size());
        for (String[] row : results) {
            System.out.printf(Locale.ROOT, "  %-18s %-28s %s%n", row[0], row[1], row[2]);
        }
        if (!failures.isEmpty()) {
            failures.forEach(f -> System.err.println("[batch] FAIL " + f));
            throw new IllegalStateException(failures.size() + " blueprint(s) failed to extract");
        }
    }
}

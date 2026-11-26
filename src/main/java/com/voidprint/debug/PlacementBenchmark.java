package com.voidprint.debug;

import com.voidprint.Voidprint;
import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.config.ServerConfig;
import com.voidprint.placement.PlacementJob;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 放置性能基准（服务端自测用）。
 *
 * <p>在 {@code config/voidprint/bench.txt} 写入 {@code key=value} 即可在服务器启动时自动放置一次并输出报告：
 * <pre>
 * blueprint=aurora_sanctum
 * anchor=0,0,0
 * rotation=0
 * stop=true
 * </pre>
 * 结果写到 {@code config/voidprint/bench-report.txt}，包含总耗时、每方块微秒、每秒方块数、
 * 区块数与放置期间的平均 tick 时间。这样在没有玩家的专用服务器上也能复现 §性能 数据。
 */
public final class PlacementBenchmark {
    private static final Map<String, String> CONFIG = new HashMap<>();
    private static boolean enabled;
    private static PlacementJob job;
    private static ServerLevel level;
    private static long lastLogSecond;
    private static double peakAverageTickMs;
    private static double sumAverageTickMs;
    private static int samples;

    private PlacementBenchmark() {
    }

    public static void onServerStarted(MinecraftServer server) {
        Path configPath = FMLPaths.CONFIGDIR.get().resolve("voidprint").resolve("bench.txt");
        if (!Files.isRegularFile(configPath)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(configPath, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int equals = trimmed.indexOf('=');
                if (equals > 0) {
                    CONFIG.put(trimmed.substring(0, equals).trim(), trimmed.substring(equals + 1).trim());
                }
            }
        } catch (IOException ex) {
            Voidprint.LOGGER.error("Could not read bench config {}", configPath, ex);
            return;
        }
        String blueprintId = CONFIG.getOrDefault("blueprint", "");
        if (blueprintId.isEmpty()) {
            return;
        }
        Blueprint blueprint = BlueprintLibrary.get(blueprintId);
        if (blueprint == null) {
            Voidprint.LOGGER.error("Benchmark blueprint {} not found", blueprintId);
            return;
        }
        int[] anchor = parseAnchor(CONFIG.getOrDefault("anchor", "0,0,0"));
        int rotation = Integer.parseInt(CONFIG.getOrDefault("rotation", "0"));
        level = server.overworld();
        BlockPos anchorPos = new BlockPos(anchor[0], anchor[1], anchor[2]);
        BlueprintTransform transform = new BlueprintTransform(anchor[0], anchor[1], anchor[2], rotation, blueprint.header());
        job = new PlacementJob(level, blueprint, anchorPos, rotation & 3,
                transform, new UUID(0L, 1L), "benchmark");
        enabled = true;
        lastLogSecond = 0;
        Voidprint.LOGGER.info("Benchmark started: {} blocks, {} chunks, anchor {} rotation {}",
                blueprint.blockCount(), job.chunkCount(), CONFIG.get("anchor"), rotation);
    }

    public static void tick(MinecraftServer server) {
        if (!enabled || job == null) {
            return;
        }
        double averageTickMs = server.getAverageTickTimeNanos() / 1.0E6;
        peakAverageTickMs = Math.max(peakAverageTickMs, averageTickMs);
        sumAverageTickMs += averageTickMs;
        samples++;

        boolean done = job.tick(ServerConfig.msPerTick(), ServerConfig.maxBlocksPerTick());
        long second = (long) job.elapsedSeconds();
        if (second != lastLogSecond) {
            lastLogSecond = second;
            Voidprint.LOGGER.info("Benchmark {}s: {} blocks, avg tick {} ms",
                    second, job.placed(), String.format(Locale.ROOT, "%.1f", averageTickMs));
        }
        if (!done) {
            return;
        }
        enabled = false;
        String report = String.format(Locale.ROOT,
                "blueprint=%s%nblocks=%d%nplaced=%d%nskipped=%d%nchunks=%d%ndims=%dx%dx%d%nwork_done=%d%n"
                        + "elapsed_s=%.2f%nus_per_block=%.2f%nblocks_per_second=%.1f%n"
                        + "avg_tick_ms=%.2f%npeak_avg_tick_ms=%.2f%nmsPerTick_budget=%d%nmaxBlocksPerTick=%d%n",
                job.blueprint().id(), job.totalBlocks(), job.placed(), job.skipped(), job.chunkCount(),
                job.blueprint().sizeX(), job.blueprint().sizeY(), job.blueprint().sizeZ(),
                job.workDone(),
                job.elapsedSeconds(),
                job.placed() == 0 ? 0 : job.elapsedSeconds() * 1.0E6 / job.placed(),
                job.placed() / Math.max(0.001, job.elapsedSeconds()),
                sumAverageTickMs / Math.max(1, samples), peakAverageTickMs,
                ServerConfig.msPerTick(), ServerConfig.maxBlocksPerTick());
        Path out = FMLPaths.CONFIGDIR.get().resolve("voidprint").resolve("bench-report.txt");
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, report, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            Voidprint.LOGGER.error("Could not write benchmark report", ex);
        }
        Voidprint.LOGGER.info("Benchmark finished:\n{}", report);
        if (Boolean.parseBoolean(CONFIG.getOrDefault("stop", "false"))) {
            server.halt(false);
        }
    }

    private static int[] parseAnchor(String value) {
        String[] parts = value.split(",");
        int[] anchor = new int[3];
        for (int i = 0; i < 3 && i < parts.length; i++) {
            anchor[i] = Integer.parseInt(parts[i].trim());
        }
        return anchor;
    }
}

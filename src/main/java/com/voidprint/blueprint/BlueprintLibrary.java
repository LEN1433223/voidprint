package com.voidprint.blueprint;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 蓝图库：内置蓝图（模组 jar 的 {@code data/voidprint/blueprints/}）与
 * 服务端/客户端自定义蓝图（{@code config/voidprint/blueprints/}）。
 *
 * <p>蓝图文件只在真正需要时读取；内置蓝图两端都有，所以客户端构建投影不需要下载任何东西。
 *
 * <p>缓存策略是**软引用**（{@link SoftReference}）：
 * 命中时直接复用，内存吃紧时 JVM 可以回收这些条目，下次用到再从 jar 里解压（40–126 ms/份）。
 * 占位中的 {@code PlacementJob} 自己持有 {@link Blueprint} 强引用，所以被回收也不会打断成型。
 * {@link #clearCache()}（{@code /voidprint reload}）可立即清空。
 */
public final class BlueprintLibrary {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String RESOURCE_ROOT = "/data/voidprint/blueprints/";
    private static final Map<String, SoftReference<Blueprint>> CACHE = new ConcurrentHashMap<>();

    private BlueprintLibrary() {
    }

    public static Path configDirectory() {
        // FMLPaths 只在游戏启动后可用；命令行工具（探针 / 自检）里退回工作目录下的 config/
        Path base = null;
        try {
            base = FMLPaths.CONFIGDIR.get();
        } catch (Throwable ignored) {
            // 未经过 FML 引导
        }
        if (base == null) {
            base = Path.of("").toAbsolutePath().resolve("run").resolve("config");
        }
        return base.resolve("voidprint").resolve("blueprints");
    }

    /** 全部可用蓝图 id（内置 + 本地配置目录）。 */
    public static List<String> ids() {
        Set<String> ids = new LinkedHashSet<>(readIndex());
        Path directory = configDirectory();
        if (Files.isDirectory(directory)) {
            try (Stream<Path> stream = Files.list(directory)) {
                stream.map(path -> path.getFileName().toString())
                        .filter(name -> name.endsWith(".bp"))
                        .sorted()
                        .forEach(name -> ids.add(name.substring(0, name.length() - 3)));
            } catch (IOException ex) {
                LOG.warn("Could not list blueprint directory {}", directory, ex);
            }
        }
        return new ArrayList<>(ids);
    }

    private static List<String> readIndex() {
        List<String> ids = new ArrayList<>();
        try (InputStream in = BlueprintLibrary.class.getResourceAsStream(RESOURCE_ROOT + "index.txt")) {
            if (in == null) {
                return ids;
            }
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && trimmed.matches("[a-z0-9_.\\-]{1,64}")) {
                    ids.add(trimmed);
                }
            }
        } catch (IOException ex) {
            LOG.warn("Could not read the bundled blueprint index", ex);
        }
        return ids;
    }

    /** 读取（并软引用缓存）一份蓝图；不存在或损坏时返回 {@code null}。 */
    public static Blueprint get(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String safeId = sanitize(id);
        if (safeId == null) {
            return null;
        }
        SoftReference<Blueprint> reference = CACHE.get(safeId);
        Blueprint cached = reference == null ? null : reference.get();
        if (cached != null) {
            return cached;
        }
        Blueprint loaded = load(safeId);
        if (loaded != null) {
            CACHE.put(safeId, new SoftReference<>(loaded));
        }
        return loaded;
    }

    /**
     * 只读不入缓存：给"启动自检"这类一次性用途用，读完即可被 GC 回收。
     */
    public static Blueprint peek(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String safeId = sanitize(id);
        if (safeId == null) {
            return null;
        }
        return load(safeId);
    }

    private static String sanitize(String id) {
        String safeId = id.replaceAll("[^a-z0-9_.\\-]", "");
        return safeId.equals(id) ? safeId : null;
    }

    private static Blueprint load(String id) {
        Path configured = configDirectory().resolve(id + ".bp");
        if (Files.isRegularFile(configured)) {
            try (InputStream in = Files.newInputStream(configured)) {
                return BlueprintIO.read(in);
            } catch (IOException ex) {
                LOG.error("Blueprint {} in {} is unreadable", id, configured, ex);
                return null;
            } catch (UncheckedIOException ex) {
                LOG.error("Blueprint {} in {} is unreadable", id, configured, ex);
                return null;
            }
        }
        try (InputStream in = BlueprintLibrary.class.getResourceAsStream(RESOURCE_ROOT + id + ".bp")) {
            if (in == null) {
                return null;
            }
            return BlueprintIO.read(in);
        } catch (IOException ex) {
            LOG.error("Bundled blueprint {} is unreadable", id, ex);
            return null;
        }
    }

    /** 当前仍驻留堆中的蓝图份数（软引用未被回收的数量）。 */
    public static int residentCount() {
        int resident = 0;
        for (SoftReference<Blueprint> reference : CACHE.values()) {
            if (reference != null && reference.get() != null) {
                resident++;
            }
        }
        return resident;
    }

    /** 缓存条目数（含已被回收的空壳）。 */
    public static int cachedCount() {
        return CACHE.size();
    }

    public static void clearCache() {
        CACHE.clear();
    }
}

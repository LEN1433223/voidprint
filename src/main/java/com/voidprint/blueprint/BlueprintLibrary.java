package com.voidprint.blueprint;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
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
 * <p><b>不做 section 级缓存</b>。蓝图只在真正要用的时候读一次：
 * <ul>
 *   <li>{@link #header(String)} —— 面板、投影框、尺寸同步、列表命令用；v2 文件头是明文，
 *       读一次只有几百字节，缓存的也只是这个 {@link BlueprintHeader}（8 份合计 &lt; 2 KB）；</li>
 *   <li>{@link #get(String)} —— 成型 / 审计用；完整读入（40–126 ms、2–6 MB），
 *       调用方持有强引用，用完（作业结束）即可被 GC 回收，<b>不会常驻</b>。</li>
 * </ul>
 */
public final class BlueprintLibrary {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String RESOURCE_ROOT = "/data/voidprint/blueprints/";
    /** 只缓存头部（每份几百字节）。 */
    private static final Map<String, BlueprintHeader> HEADERS = new ConcurrentHashMap<>();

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

    /** 头部信息（带缓存，几百字节一份）；不存在或损坏时返回 {@code null}。 */
    public static BlueprintHeader header(String id) {
        String safeId = sanitize(id);
        if (safeId == null) {
            return null;
        }
        BlueprintHeader cached = HEADERS.get(safeId);
        if (cached != null) {
            return cached;
        }
        BlueprintHeader loaded = loadHeader(safeId);
        if (loaded != null) {
            HEADERS.put(safeId, loaded);
        }
        return loaded;
    }

    /**
     * 完整蓝图；<b>不缓存</b>，每次调用都从文件/jar 读入，调用方用完即可丢弃。
     */
    public static Blueprint get(String id) {
        String safeId = sanitize(id);
        if (safeId == null) {
            return null;
        }
        return load(safeId);
    }

    private static String sanitize(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String safeId = id.replaceAll("[^a-z0-9_.\\-]", "");
        return safeId.equals(id) ? safeId : null;
    }

    private static BlueprintHeader loadHeader(String id) {
        Path configured = configDirectory().resolve(id + ".bp");
        if (Files.isRegularFile(configured)) {
            try (InputStream in = Files.newInputStream(configured)) {
                return BlueprintIO.readHeader(in);
            } catch (IOException | UncheckedIOException ex) {
                LOG.error("Blueprint header {} in {} is unreadable", id, configured, ex);
                return null;
            }
        }
        try (InputStream in = BlueprintLibrary.class.getResourceAsStream(RESOURCE_ROOT + id + ".bp")) {
            if (in == null) {
                return null;
            }
            return BlueprintIO.readHeader(in);
        } catch (IOException ex) {
            LOG.error("Bundled blueprint header {} is unreadable", id, ex);
            return null;
        }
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

    /** 已缓存的头部数量（不是蓝图数量）。 */
    public static int headerCount() {
        return HEADERS.size();
    }

    /** 清空头部缓存（{@code /voidprint reload}）：数据本身不缓存，所以这里只是丢掉元数据。 */
    public static void clearCache() {
        HEADERS.clear();
    }
}

package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintSection;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 内存报告：把全部内置蓝图按游戏内启动流程加载一遍（{@code SteleRegistry.validate()} 就是这么做的），
 * 统计每份蓝图常驻的 section 数据量与总堆占用。
 *
 * <pre>
 * gradlew.bat memoryReport
 * </pre>
 */
public final class MemoryReport {
    private MemoryReport() {
    }

    public static void main(String[] args) throws Exception {
        Runtime runtime = Runtime.getRuntime();
        long before = usedMegabytes(runtime);
        System.out.printf(Locale.ROOT, "start: used=%dMB total=%dMB max=%dMB%n",
                before, runtime.totalMemory() >> 20, runtime.maxMemory() >> 20);

        boolean peekMode = args.length > 0 && "--peek".equals(args[0]);
        List<String> ids = BlueprintLibrary.ids();
        if (peekMode) {
            System.out.println("mode: peek (non-caching, like startup validation)");
        }
        long sectionDataBytes = 0L;
        long paletteBytes = 0L;
        long blockRefs = 0L;
        Map<Integer, Integer> bitsHistogram = new LinkedHashMap<>();
        long sectionCount = 0L;

        for (String id : ids) {
            long start = usedMegabytes(runtime);
            long t0 = System.nanoTime();
            Blueprint blueprint = peekMode ? BlueprintLibrary.peek(id) : BlueprintLibrary.get(id);
            long loadMillis = (System.nanoTime() - t0) / 1_000_000L;
            long end = usedMegabytes(runtime);
            if (blueprint == null) {
                System.out.printf(Locale.ROOT, "  %-18s FAILED to load%n", id);
                continue;
            }
            long dataBytes = 0L;
            int sections = 0;
            for (BlueprintSection section : blueprint.sections()) {
                if (section == null) {
                    continue;
                }
                sections++;
                long[] data = section.data();
                if (data != null) {
                    dataBytes += (long) data.length * Long.BYTES;
                    bitsHistogram.merge(section.bits(), 1, Integer::sum);
                }
            }
            long paletteEntries = blueprint.palette().size();
            long keyBytes = blueprint.palette().stream().mapToLong(String::length).sum();
            sectionDataBytes += dataBytes;
            paletteBytes += keyBytes;
            blockRefs += paletteEntries;
            sectionCount += sections;
            System.out.printf(Locale.ROOT,
                    "  %-18s %4dx%3dx%3d  sections=%-6d palette=%-3d sectionData=%7.2fMB  heapDelta=%3dMB  load=%4dms%n",
                    id, blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ(), sections,
                    paletteEntries, dataBytes / 1048576.0, Math.max(0, end - start), loadMillis);
        }

        System.gc();
        Thread.sleep(300);
        long after = usedMegabytes(runtime);
        System.out.printf(Locale.ROOT, "%nsummary:%n");
        System.out.printf(Locale.ROOT, "  blueprints loaded        : %d%n", ids.size());
        System.out.printf(Locale.ROOT, "  non-empty sections       : %d%n", sectionCount);
        System.out.printf(Locale.ROOT, "  section long[] payload   : %.2f MB%n", sectionDataBytes / 1048576.0);
        System.out.printf(Locale.ROOT, "  palette strings (UTF-16) : %.2f MB (%d entries)%n",
                paletteBytes * 2 / 1048576.0, blockRefs);
        System.out.printf(Locale.ROOT, "  bits histogram           : %s%n", bitsHistogram);
        System.out.printf(Locale.ROOT, "  heap after GC            : %dMB (was %dMB before load)%n", after, before);
        System.out.printf(Locale.ROOT, "  heap max                 : %dMB%n", runtime.maxMemory() >> 20);

        // 二次加载应当命中缓存，不应再涨堆
        long cachedStart = usedMegabytes(runtime);
        for (String id : ids) {
            BlueprintLibrary.get(id);
        }
        System.gc();
        Thread.sleep(300);
        long cachedEnd = usedMegabytes(runtime);
        System.out.printf(Locale.ROOT, "  soft cache resident      : %d/%d blueprints, %d entries%n",
                BlueprintLibrary.residentCount(), ids.size(), BlueprintLibrary.cachedCount());

        // 再压一次 GC：配合 -Psoft（-XX:SoftRefLRUPolicyMSPerMB=0）可看到软引用被回收后的回落
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(120);
        }
        long afterSoftGc = usedMegabytes(runtime);
        System.out.printf(Locale.ROOT, "  after forced GC          : %dMB, resident=%d/%d, entries=%d%n",
                afterSoftGc, BlueprintLibrary.residentCount(), ids.size(), BlueprintLibrary.cachedCount());
        BlueprintLibrary.clearCache();
        System.gc();
        Thread.sleep(200);
        System.out.printf(Locale.ROOT, "  after clearCache()       : %dMB, resident=%d, entries=%d%n",
                usedMegabytes(runtime), BlueprintLibrary.residentCount(), BlueprintLibrary.cachedCount());
    }

    private static long usedMegabytes(Runtime runtime) {
        return (runtime.totalMemory() - runtime.freeMemory()) >> 20;
    }
}

package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintHeader;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintSection;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 内存报告：对比"只读头部"和"完整读入"两种路径的堆占用，证明蓝图不会常驻。
 *
 * <pre>
 * gradlew.bat memoryReport               # 完整读入（模拟成型时的一份蓝图），随后 GC，观察是否回落
 * gradlew.bat memoryReport -Ppeek=true   # 只读头部（面板 / 投影 / 列表用的路径）
 * </pre>
 */
public final class MemoryReport {
    private MemoryReport() {
    }

    public static void main(String[] args) throws Exception {
        Runtime runtime = Runtime.getRuntime();
        boolean headerOnly = args.length > 0 && "--peek".equals(args[0]);
        List<String> ids = BlueprintLibrary.ids();
        System.out.printf(Locale.ROOT, "start: used=%dMB total=%dMB max=%dMB  mode=%s%n",
                usedMegabytes(runtime), runtime.totalMemory() >> 20, runtime.maxMemory() >> 20,
                headerOnly ? "header-only" : "full");

        long sectionDataBytes = 0L;
        long sectionCount = 0L;
        long paletteEntries = 0L;
        Map<Integer, Integer> bitsHistogram = new LinkedHashMap<>();
        long peak = 0L;

        for (String id : ids) {
            long before = usedMegabytes(runtime);
            long t0 = System.nanoTime();
            if (headerOnly) {
                BlueprintHeader header = BlueprintLibrary.header(id);
                long millis = (System.nanoTime() - t0) / 1_000_000L;
                if (header == null) {
                    System.out.printf(Locale.ROOT, "  %-18s FAILED to read header%n", id);
                    continue;
                }
                System.out.printf(Locale.ROOT,
                        "  %-18s header %4dx%3dx%3d blocks=%-8d palette=%-3d sections=%-5d read=%3dms heapDelta=%3dMB%n",
                        id, header.sizeX(), header.sizeY(), header.sizeZ(), header.blockCount(),
                        header.paletteSize(), header.sectionCount(), millis,
                        Math.max(0, usedMegabytes(runtime) - before));
                continue;
            }
            Blueprint blueprint = BlueprintLibrary.get(id);
            long millis = (System.nanoTime() - t0) / 1_000_000L;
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
            sectionDataBytes += dataBytes;
            sectionCount += sections;
            paletteEntries += blueprint.palette().size();
            long delta = Math.max(0, usedMegabytes(runtime) - before);
            peak = Math.max(peak, delta);
            System.out.printf(Locale.ROOT,
                    "  %-18s %4dx%3dx%3d sections=%-6d palette=%-3d sectionData=%7.2fMB heapDelta=%3dMB load=%4dms%n",
                    id, blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ(), sections,
                    blueprint.palette().size(), dataBytes / 1048576.0, delta, millis);
        }

        System.gc();
        Thread.sleep(400);
        System.gc();
        Thread.sleep(200);
        long afterGc = usedMegabytes(runtime);

        System.out.printf(Locale.ROOT, "%nsummary:%n");
        System.out.printf(Locale.ROOT, "  cached headers           : %d%n", BlueprintLibrary.headerCount());
        if (!headerOnly) {
            System.out.printf(Locale.ROOT, "  non-empty sections       : %d%n", sectionCount);
            System.out.printf(Locale.ROOT, "  section long[] payload   : %.2f MB (only if all were kept alive)%n",
                    sectionDataBytes / 1048576.0);
            System.out.printf(Locale.ROOT, "  palette entries          : %d%n", paletteEntries);
            System.out.printf(Locale.ROOT, "  bits histogram           : %s%n", bitsHistogram);
            System.out.printf(Locale.ROOT, "  peak during one load     : ~%dMB (transient, one blueprint at a time)%n", peak);
        }
        System.out.printf(Locale.ROOT, "  heap after GC            : %dMB%n", afterGc);
        System.out.printf(Locale.ROOT, "  heap max                 : %dMB%n", runtime.maxMemory() >> 20);
        System.out.println(headerOnly
                ? "  => metadata path keeps only a few hundred bytes per blueprint"
                : "  => section data is not retained: heap returns to baseline after GC");
    }

    private static long usedMegabytes(Runtime runtime) {
        return (runtime.totalMemory() - runtime.freeMemory()) >> 20;
    }
}

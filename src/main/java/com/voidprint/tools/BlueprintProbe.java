package com.voidprint.tools;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.stele.RitualSteleGeometry;
import com.voidprint.stele.SteleCatalog;
import com.voidprint.stele.SteleSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 蓝图 / 落点探针（纯数据，不开游戏）：逐座石碑打印蓝图尺寸与四向落点包围盒。
 *
 * <pre>
 * gradlew.bat probeBlueprint
 * gradlew.bat probeBlueprint -Pprobe.id=echo_stele -Pprobe.stele=100,64,200 -Pprobe.facing=NORTH
 * </pre>
 */
public final class BlueprintProbe {
    private BlueprintProbe() {
    }

    public static void main(String[] args) {
        String onlyId = null;
        BlockPos stele = new BlockPos(0, 64, 0);
        Direction facing = Direction.NORTH;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--id" -> onlyId = args[++i];
                case "--stele" -> stele = parsePos(args[++i]);
                case "--facing" -> facing = Direction.valueOf(args[++i].toUpperCase(java.util.Locale.ROOT));
                default -> throw new IllegalArgumentException("unknown argument: " + args[i]);
            }
        }

        int printed = 0;
        for (SteleSpec spec : SteleCatalog.SPECS) {
            if (onlyId != null && !onlyId.equals(spec.blockId()) && !onlyId.equals(spec.blueprintId())) {
                continue;
            }
            Blueprint blueprint = BlueprintLibrary.get(spec.blueprintId());
            printed++;
            if (blueprint == null) {
                System.out.printf("%-18s %-18s UNREADABLE%n", spec.blockId(), spec.blueprintId());
                continue;
            }
            System.out.printf("%-18s %-18s %s  %dx%dx%d  %d blocks  sections=%d  states=%d%n",
                    spec.blockId(), spec.blueprintId(), blueprint.displayName(),
                    blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ(), blueprint.blockCount(),
                    blueprint.sections().length, blueprint.palette().size());
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlueprintTransform transform = RitualSteleGeometry.transform(stele, direction, blueprint.header());
                System.out.printf("    facing %-5s anchor=%-18s box x=%d..%d y=%d..%d z=%d..%d%n",
                        direction,
                        RitualSteleGeometry.anchor(stele, direction).toShortString(),
                        transform.minWorldX(), transform.maxWorldX(),
                        transform.minWorldY(), transform.maxWorldY(),
                        transform.minWorldZ(), transform.maxWorldZ());
            }
        }
        if (printed == 0) {
            throw new IllegalArgumentException("no stele matched '" + onlyId + "'");
        }
    }

    private static BlockPos parsePos(String text) {
        String[] parts = text.split(",");
        if (parts.length != 3) {
            throw new IllegalArgumentException("expected x,y,z but got: " + text);
        }
        return new BlockPos(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                Integer.parseInt(parts[2].trim()));
    }
}

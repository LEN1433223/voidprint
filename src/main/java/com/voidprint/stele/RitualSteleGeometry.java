package com.voidprint.stele;

import com.voidprint.blueprint.BlueprintHeader;
import com.voidprint.blueprint.BlueprintTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 石碑与建筑的相对位置（服务端成型与客户端预览共用，保证线框和落点完全一致）。
 *
 * <h2>规则</h2>
 * <ul>
 *   <li>石碑的<b>正面朝向玩家</b>（放置时由 {@code getStateForPlacement} 决定）；</li>
 *   <li>建筑落在石碑的<b>背面</b>：紧贴石碑背面一格开始，向背面方向展开；</li>
 *   <li>建筑的正面朝向石碑（也就是朝向玩家），因此玩家站在石碑前看到的是建筑正面；</li>
 *   <li>建筑最低层与石碑同高（石碑脚下那一层 +1），即"贴地"。</li>
 * </ul>
 *
 * <pre>
 *     玩家
 *      ↓ 正面
 *   [石碑]  建筑正面 ← 建筑（向背面展开）
 *   facing        anchor = 石碑背面一格、下方一格
 * </pre>
 */
public final class RitualSteleGeometry {
    private RitualSteleGeometry() {
    }

    /** 蓝图四向旋转：让蓝图局部 -Z（正面）指向石碑正面方向。 */
    public static int rotationFor(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /** 蓝图锚点方块：石碑背面紧邻的一格、且低一格（建筑最低层因此与石碑同高）。 */
    public static BlockPos anchor(BlockPos stele, Direction facing) {
        return stele.relative(facing.getOpposite()).below();
    }

    public static BlueprintTransform transform(BlockPos stele, Direction facing, BlueprintHeader blueprint) {
        BlockPos anchor = anchor(stele, facing);
        return new BlueprintTransform(anchor.getX(), anchor.getY(), anchor.getZ(), rotationFor(facing), blueprint);
    }
}

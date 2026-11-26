package com.voidprint.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * 建造占位登记：同一片空间同时只允许一个建造任务。
 *
 * <p>思路来自 Modular Machinery 的 {@code BuildTaskRegistry}（一个控制器的任务用 {@code putIfAbsent} 占位）：
 * 这里按「石碑方块」占位并检查包围盒重叠，避免两个石碑/两个玩家把两套建筑叠在同一片空间里，
 * 也避免同一座石碑被两个人同时点「成型」。
 */
public final class BuildClaims {
    private record Claim(BlockPos stele, AABB box) {
    }

    private static final Map<ServerLevel, Map<BlockPos, Claim>> CLAIMS = new IdentityHashMap<>();

    private BuildClaims() {
    }

    /** 尝试占位；与已有占位重叠时返回 false，不改变任何状态。 */
    public static boolean tryClaim(ServerLevel level, BlockPos stele, AABB box) {
        Map<BlockPos, Claim> claims = CLAIMS.computeIfAbsent(level, ignored -> new java.util.HashMap<>());
        BlockPos key = stele.immutable();
        for (Claim claim : claims.values()) {
            if (claim.stele().equals(key)) {
                return false;
            }
            if (claim.box().intersects(box)) {
                return false;
            }
        }
        claims.put(key, new Claim(key, box));
        return true;
    }

    public static void release(ServerLevel level, BlockPos stele) {
        Map<BlockPos, Claim> claims = CLAIMS.get(level);
        if (claims != null) {
            claims.remove(stele.immutable());
            if (claims.isEmpty()) {
                CLAIMS.remove(level);
            }
        }
    }

    /** 与给定区域重叠的占位（调试/提示用）。 */
    public static BlockPos overlapping(ServerLevel level, AABB box) {
        Map<BlockPos, Claim> claims = CLAIMS.get(level);
        if (claims == null) {
            return null;
        }
        for (Claim claim : claims.values()) {
            if (claim.box().intersects(box)) {
                return claim.stele();
            }
        }
        return null;
    }

    public static void clear() {
        CLAIMS.clear();
    }
}

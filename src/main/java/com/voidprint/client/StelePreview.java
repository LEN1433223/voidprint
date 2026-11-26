package com.voidprint.client;

import com.voidprint.blueprint.BlueprintHeader;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.config.ClientConfig;
import com.voidprint.registry.ModBlocks;
import com.voidprint.stele.RitualSteleBlock;
import com.voidprint.stele.RitualSteleBlockEntity;
import com.voidprint.stele.RitualSteleGeometry;
import com.voidprint.stele.SteleRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端侧的「预览」登记表：石碑面板上的「预览」按钮把某个石碑的包围盒登记进来，
 * {@code previewSeconds} 秒后自动消失。
 *
 * <p>登记表只记位置与过期时间；蓝图 id 在渲染时从方块实体（缺失则从方块规格）解析，
 * 这样面板里显示的蓝图和实际画的线框永远是同一个。
 */
@OnlyIn(Dist.CLIENT)
public final class StelePreview {
    private record Entry(BlockPos pos, long expireAtMillis, AABB raw) {
    }

    private static final Map<BlockPos, Entry> ACTIVE = new ConcurrentHashMap<>();

    private StelePreview() {
    }

    /** 同一个石碑再次点击 = 关掉预览。 */
    public static void toggle(BlockPos pos) {
        BlockPos key = pos.immutable();
        if (ACTIVE.remove(key) != null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        if (headerFor(key, minecraft.level.getBlockState(key)) == null) {
            return;
        }
        ACTIVE.put(key, new Entry(key,
                System.currentTimeMillis() + ClientConfig.previewSeconds() * 1000L, null));
    }

    /** 调试用：直接登记一个世界坐标盒子（不经过蓝图）。 */
    public static void toggleRaw(BlockPos key, AABB box) {
        BlockPos immutable = key.immutable();
        if (ACTIVE.remove(immutable) != null) {
            return;
        }
        ACTIVE.put(immutable, new Entry(immutable, System.currentTimeMillis() + 30_000L, box));
    }

    public static boolean isEmpty() {
        return ACTIVE.isEmpty();
    }

    public static void clear() {
        ACTIVE.clear();
    }

    /** 世界坐标包围盒（与成型落点一致）；蓝图缺失或方块已不存在时跳过。 */
    public static List<AABB> bounds() {
        long now = System.currentTimeMillis();
        ACTIVE.entrySet().removeIf(entry -> entry.getValue().expireAtMillis() <= now);
        if (ACTIVE.isEmpty()) {
            return List.of();
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return List.of();
        }
        List<AABB> boxes = new ArrayList<>(ACTIVE.size());
        for (Entry entry : ACTIVE.values()) {
            if (entry.raw() != null) {
                boxes.add(entry.raw());
                continue;
            }
            BlockState state = minecraft.level.getBlockState(entry.pos());
            if (!ModBlocks.isStele(state)) {
                continue;
            }
            BlueprintHeader blueprint = headerFor(entry.pos(), state);
            if (blueprint == null) {
                continue;
            }
            Direction facing = state.getValue(RitualSteleBlock.FACING);
            BlueprintTransform transform = RitualSteleGeometry.transform(entry.pos(), facing, blueprint);
            boxes.add(new AABB(
                    transform.minWorldX(), transform.minWorldY(), transform.minWorldZ(),
                    transform.maxWorldX() + 1.0, transform.maxWorldY() + 1.0, transform.maxWorldZ() + 1.0));
        }
        return boxes;
    }

    /** 蓝图 id：优先方块实体里存的值，其次方块规格（跨端一致）。 */
    public static String blueprintIdOf(BlockPos pos, BlockState state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null
                && minecraft.level.getBlockEntity(pos) instanceof RitualSteleBlockEntity stele) {
            return stele.blueprintId();
        }
        return SteleRegistry.blueprintIdOf(state);
    }

    private static BlueprintHeader headerFor(BlockPos pos, BlockState state) {
        return BlueprintLibrary.header(blueprintIdOf(pos, state));
    }
}

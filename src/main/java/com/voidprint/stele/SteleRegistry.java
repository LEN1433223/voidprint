package com.voidprint.stele;

import com.voidprint.Voidprint;
import com.voidprint.blueprint.BlueprintHeader;
import com.voidprint.blueprint.BlueprintLibrary;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 已注册石碑的运行时索引。
 *
 * <p><b>所有"这是不是石碑"的判断都必须走这里</b>（{@link #isStele(BlockState)}），
 * 不要再对某个具体方块 id 写 {@code state.is(...)} —— 之前正是那种写法让第二座石碑的
 * 预览与成型被静默跳过。
 */
public final class SteleRegistry {
    public record Entry(SteleSpec spec, DeferredBlock<RitualSteleBlock> block, DeferredItem<BlockItem> item) {
    }

    private static final Map<String, Entry> BY_ID = new LinkedHashMap<>();

    private SteleRegistry() {
    }

    public static Entry register(DeferredRegister.Blocks blocks, DeferredRegister.Items items, SteleSpec spec) {
        if (BY_ID.containsKey(spec.blockId())) {
            throw new IllegalStateException("duplicate stele block id: " + spec.blockId());
        }
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .strength(3.5F, 6.0F)
                .sound(SoundType.STONE)
                .lightLevel(state -> spec.light());
        DeferredBlock<RitualSteleBlock> block =
                blocks.register(spec.blockId(), () -> new RitualSteleBlock(properties, spec));
        DeferredItem<BlockItem> item = items.registerSimpleBlockItem(spec.blockId(), block);
        Entry entry = new Entry(spec, block, item);
        BY_ID.put(spec.blockId(), entry);
        return entry;
    }

    public static boolean isStele(BlockState state) {
        return state.getBlock() instanceof RitualSteleBlock;
    }

    /** 方块对应的规格；不是石碑时返回 null。 */
    @Nullable
    public static SteleSpec specOf(BlockState state) {
        if (state.getBlock() instanceof RitualSteleBlock stele) {
            return stele.spec();
        }
        return null;
    }

    /** 方块默认绑定的蓝图 id；不是石碑时退回 {@link RitualSteleBlockEntity#DEFAULT_BLUEPRINT}。 */
    public static String blueprintIdOf(BlockState state) {
        SteleSpec spec = specOf(state);
        return spec == null ? RitualSteleBlockEntity.DEFAULT_BLUEPRINT : spec.blueprintId();
    }

    @Nullable
    public static DeferredBlock<RitualSteleBlock> block(String blockId) {
        Entry entry = BY_ID.get(blockId);
        return entry == null ? null : entry.block();
    }

    @Nullable
    public static DeferredItem<BlockItem> item(String blockId) {
        Entry entry = BY_ID.get(blockId);
        return entry == null ? null : entry.item();
    }

    public static Collection<DeferredBlock<RitualSteleBlock>> blocks() {
        return BY_ID.values().stream().map(Entry::block).toList();
    }

    public static List<DeferredItem<BlockItem>> items() {
        return BY_ID.values().stream().map(Entry::item).toList();
    }

    public static List<SteleSpec> specs() {
        return BY_ID.values().stream().map(Entry::spec).toList();
    }

    /** 所有已注册石碑的 {@link Block} 实例（方块实体类型注册时用）。 */
    public static Block[] blockArray() {
        return BY_ID.values().stream().map(entry -> (Block) entry.block().get()).toArray(Block[]::new);
    }

    /**
     * 启动自检：逐条打印 石碑 → 方块 → 蓝图 → 尺寸 → 状态，缺失蓝图只汇总一行 WARN。
     *
     * @return 缺失蓝图的石碑数量
     */
    public static int validate() {
        List<String> missing = new ArrayList<>();
        for (SteleSpec spec : specs()) {
            BlueprintHeader blueprint = BlueprintLibrary.header(spec.blueprintId());
            if (blueprint == null) {
                missing.add(spec.blockId() + " → " + spec.blueprintId());
                Voidprint.LOGGER.warn("[stele] {} ({}) has no blueprint '{}' — the panel will disable both buttons",
                        spec.blockId(), spec.translationKey(), spec.blueprintId());
                continue;
            }
            Voidprint.LOGGER.info("[stele] {} → {} {}x{}x{} ({} blocks) status=OK",
                    spec.blockId(), spec.blueprintId(), blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ(),
                    blueprint.blockCount());
        }
        if (specs().size() != SteleCatalog.SPECS.size()) {
            Voidprint.LOGGER.error("[stele] catalog/registry mismatch: catalog={} registered={}",
                    SteleCatalog.SPECS.size(), specs().size());
        }
        if (!missing.isEmpty()) {
            Voidprint.LOGGER.warn("[stele] {} stele(s) without blueprint: {}", missing.size(), missing);
        }
        return missing.size();
    }
}

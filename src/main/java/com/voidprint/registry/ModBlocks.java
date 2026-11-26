package com.voidprint.registry;

import com.voidprint.Voidprint;
import com.voidprint.stele.RitualSteleBlock;
import com.voidprint.stele.RitualSteleBlockEntity;
import com.voidprint.stele.SteleCatalog;
import com.voidprint.stele.SteleRegistry;
import com.voidprint.stele.SteleSpec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Voidprint 自有方块：仪式石碑。
 *
 * <p>方块 / 物品 / 方块实体全部由 {@link SteleCatalog#SPECS} 表驱动 —— 加石碑只改那份清单 +
 * 加资源，不需要再碰本类。
 */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Voidprint.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Voidprint.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Voidprint.MODID);

    static {
        for (SteleSpec spec : SteleCatalog.SPECS) {
            SteleRegistry.register(BLOCKS, ITEMS, spec);
        }
    }

    /** 沉釜熬炼仪式石碑（默认蓝图 {@code aurora_sanctum}）。 */
    public static final DeferredBlock<RitualSteleBlock> RITUAL_STELE = SteleRegistry.block("ritual_stele");
    public static final DeferredItem<BlockItem> RITUAL_STELE_ITEM = SteleRegistry.item("ritual_stele");

    /** 回响召名仪式石碑（默认蓝图 {@code lilac_sanctum}）。 */
    public static final DeferredBlock<RitualSteleBlock> ECHO_STELE = SteleRegistry.block("echo_stele");
    public static final DeferredItem<BlockItem> ECHO_STELE_ITEM = SteleRegistry.item("echo_stele");

    /** 所有石碑共用一个方块实体类型（存档里的 id 保持 {@code voidprint:ritual_stele}）。 */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RitualSteleBlockEntity>> RITUAL_STELE_BE =
            BLOCK_ENTITIES.register("ritual_stele",
                    () -> BlockEntityType.Builder
                            .of(RitualSteleBlockEntity::new, SteleRegistry.blockArray())
                            .build(null));

    private ModBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
    }

    /** 是否是我们的仪式石碑（任意一座）。 */
    public static boolean isStele(net.minecraft.world.level.block.state.BlockState state) {
        return SteleRegistry.isStele(state);
    }

    /** 石碑方块列表（调试 / 测试用）。 */
    public static java.util.List<Block> steleBlocks() {
        return java.util.Arrays.stream(SteleRegistry.blockArray()).toList();
    }
}

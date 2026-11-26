package com.voidprint.registry;

import com.voidprint.Voidprint;
import com.voidprint.core.CoreCatalog;
import com.voidprint.core.CoreTier;
import com.voidprint.core.MagicCoreBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 三种魔能核心：冠位 / 色位 / 典位，由 {@link CoreCatalog} 表驱动注册。
 *
 * <p>三枚都是**不可破坏**的，采用与基岩/屏障相同的写法：
 * <pre>
 * strength(-1.0F, 3_600_000.0F)   // 生存模式无法破坏，且抗爆
 * pushReaction(PushReaction.BLOCK) // 活塞推不动
 * isValidSpawn(...) -> false       // 不会在核心上刷怪
 * </pre>
 * 另外 {@code CoreProtection} 会拦截 {@code BlockEvent.BreakEvent}，
 * 连创造模式直接破坏也会被拒绝（管理员仍可用 {@code /setblock} 或 {@code /fill} 移除）。
 */
public final class CoreBlocks {
    /** 与基岩一致的不可破坏强度。 */
    public static final float UNBREAKABLE_STRENGTH = -1.0F;
    public static final float UNBREAKABLE_RESISTANCE = 3_600_000.0F;

    private static final Map<CoreTier, DeferredBlock<MagicCoreBlock>> BLOCKS = new LinkedHashMap<>();
    private static final Map<CoreTier, DeferredItem<BlockItem>> ITEMS = new LinkedHashMap<>();

    static {
        for (CoreTier tier : CoreCatalog.TIERS) {
            BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                    .strength(UNBREAKABLE_STRENGTH, UNBREAKABLE_RESISTANCE)
                    .sound(SoundType.AMETHYST)
                    .lightLevel(state -> tier.light())
                    // 自发光：贴图全亮，暗处也保持"核心"的通透感
                    .emissiveRendering((state, level, pos) -> true)
                    .pushReaction(PushReaction.BLOCK)
                    .isValidSpawn((state, level, pos, entityType) -> false);
            DeferredBlock<MagicCoreBlock> block = ModBlocks.BLOCKS.register(tier.blockId(),
                    () -> new MagicCoreBlock(properties, tier));
            DeferredItem<BlockItem> item = ModBlocks.ITEMS.registerSimpleBlockItem(tier.blockId(), block);
            BLOCKS.put(tier, block);
            ITEMS.put(tier, item);
        }
    }

    private CoreBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        // 方块与物品的 DeferredRegister 由 ModBlocks 统一注册；这里只打一行日志便于确认内容已装载。
        Voidprint.LOGGER.info("Prepared {} magic cores (unbreakable): {}", BLOCKS.size(),
                BLOCKS.values().stream().map(DeferredBlock::getId).map(Object::toString).toList());
    }

    public static DeferredBlock<MagicCoreBlock> block(CoreTier tier) {
        return BLOCKS.get(tier);
    }

    public static List<DeferredItem<BlockItem>> items() {
        return new ArrayList<>(ITEMS.values());
    }
}

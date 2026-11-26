package com.voidprint.registry;

import com.voidprint.Voidprint;
import com.voidprint.stone.RitualStone;
import com.voidprint.stone.RitualStoneBlock;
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
 * 七种仪式之石（沉炼 / 回名 / 亡名 / 燔献 / 苦浸 / 长守 / 刻咒）。
 *
 * <p>和魔能核心一样是**不可破坏**的（生存挖不动、抗爆、活塞推不动、不刷怪），
 * 亮度、粒子和贴图各自独立，用来铺垫对应仪式的建筑；七块之石各被镶嵌进对应蓝图的正面。
 */
public final class RitualStones {
    /** 与魔能核心一致的"不可破坏"强度：生存/创造都挖不掉，且抗爆。 */
    public static final float UNBREAKABLE_STRENGTH = -1.0F;
    public static final float UNBREAKABLE_RESISTANCE = 3_600_000.0F;

    private static final Map<RitualStone, DeferredBlock<RitualStoneBlock>> BLOCKS = new LinkedHashMap<>();
    private static final Map<RitualStone, DeferredItem<BlockItem>> ITEMS = new LinkedHashMap<>();

    static {
        for (RitualStone stone : RitualStone.values()) {
            BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                    .strength(UNBREAKABLE_STRENGTH, UNBREAKABLE_RESISTANCE)
                    .sound(SoundType.STONE)
                    .lightLevel(state -> stone.light())
                    .emissiveRendering((state, level, pos) -> true)
                    .pushReaction(PushReaction.BLOCK)
                    .isValidSpawn((state, level, pos, entityType) -> false);
            DeferredBlock<RitualStoneBlock> block = ModBlocks.BLOCKS.register(stone.blockId(),
                    () -> new RitualStoneBlock(properties, stone));
            DeferredItem<BlockItem> item = ModBlocks.ITEMS.registerSimpleBlockItem(stone.blockId(), block);
            BLOCKS.put(stone, block);
            ITEMS.put(stone, item);
        }
    }

    private RitualStones() {
    }

    public static void register(IEventBus modEventBus) {
        Voidprint.LOGGER.info("Prepared {} ritual stones: {}", BLOCKS.size(),
                BLOCKS.values().stream().map(DeferredBlock::getId).map(Object::toString).toList());
    }

    public static DeferredBlock<RitualStoneBlock> block(RitualStone stone) {
        return BLOCKS.get(stone);
    }

    public static List<DeferredItem<BlockItem>> items() {
        return new ArrayList<>(ITEMS.values());
    }
}

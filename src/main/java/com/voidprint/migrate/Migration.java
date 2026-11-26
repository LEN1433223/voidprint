package com.voidprint.migrate;

import com.voidprint.Voidprint;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用建筑方块迁移：一个命名空间 + 一份材质表 → 方块 / 物品 / 创造页。
 *
 * <p>命名空间刻意保持原模组的值，原存档与蓝图里的方块 id 不需要任何转换。
 * 若原模组本体仍安装（命名空间已加载），整个迁移跳过，交给原模组。
 */
public final class Migration {
    /**
     * @param namespace     原模组命名空间（也是注册命名空间）
     * @param tablePath     材质表资源路径（{@code /materials/<ns>.tsv}）
     * @param dedicatedTab  非 null 时建立专属创造页（值为标题翻译键）；null 时物品进 {@code minecraft:building_blocks}
     * @param tabIconBlock  专属创造页的图标方块名（仅当 {@code dedicatedTab != null}）
     */
    public record Spec(String namespace, String tablePath, @Nullable String dedicatedTab, @Nullable String tabIconBlock) {
    }

    private static final ResourceKey<CreativeModeTab> BUILDING_BLOCKS =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.withDefaultNamespace("building_blocks"));

    private Migration() {
    }

    public static void register(IEventBus modEventBus, Spec spec) {
        if (ModList.get().isLoaded(spec.namespace())) {
            Voidprint.LOGGER.info("Mod '{}' is installed; skipping the built-in architecture block migration", spec.namespace());
            return;
        }
        List<MaterialCatalog.Material> materials = MaterialCatalog.load(spec.tablePath());

        DeferredRegister.Blocks blocks = DeferredRegister.createBlocks(spec.namespace());
        DeferredRegister.Items items = DeferredRegister.createItems(spec.namespace());
        Map<String, DeferredBlock<Block>> byName = new LinkedHashMap<>();
        List<DeferredItem<BlockItem>> registered = new ArrayList<>();
        for (MaterialCatalog.Material material : materials) {
            DeferredBlock<Block> block = blocks.register(material.name(),
                    () -> material.kind().create(material.profile().properties(material.light())));
            registered.add(items.registerSimpleBlockItem(block));
            byName.put(material.name(), block);
        }
        blocks.register(modEventBus);
        items.register(modEventBus);

        if (spec.dedicatedTab() != null) {
            DeferredBlock<Block> icon = byName.get(spec.tabIconBlock());
            if (icon == null) {
                throw new IllegalStateException("missing tab icon block '" + spec.tabIconBlock()
                        + "' in " + spec.tablePath());
            }
            DeferredRegister<CreativeModeTab> tabs =
                    DeferredRegister.create(Registries.CREATIVE_MODE_TAB, spec.namespace());
            tabs.register("construction", () -> CreativeModeTab.builder()
                    .title(Component.translatable(spec.dedicatedTab()))
                    .icon(() -> new ItemStack(icon.get()))
                    .displayItems((parameters, output) ->
                            registered.forEach(item -> output.accept(item.get())))
                    .build());
            tabs.register(modEventBus);
        } else {
            modEventBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
                if (event.getTabKey().equals(BUILDING_BLOCKS)) {
                    registered.forEach(item -> event.accept(item.get()));
                }
            });
        }
        Voidprint.LOGGER.info("Registered {} architecture blocks in namespace '{}' ({})",
                registered.size(), spec.namespace(), spec.tablePath());
    }

    /** 按材质表顺序返回方块名（工具 / 校验用）。 */
    public static List<String> names(String tablePath) {
        return MaterialCatalog.load(tablePath).stream().map(MaterialCatalog.Material::name).toList();
    }
}

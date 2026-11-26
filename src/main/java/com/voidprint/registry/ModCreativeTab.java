package com.voidprint.registry;

import com.voidprint.Voidprint;
import com.voidprint.stele.SteleRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Voidprint 创造模式物品栏：石碑自动按 {@link SteleRegistry} 的顺序填充。 */
public final class ModCreativeTab {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Voidprint.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.voidprint.main"))
                    .icon(() -> new ItemStack(SteleRegistry.items().getFirst().get()))
                    .displayItems((parameters, output) -> {
                        // 先放三枚魔能核心（冠位 → 色位 → 典位），再放八座仪式石碑
                        CoreBlocks.items().forEach(item -> output.accept(item.get()));
                        RitualStones.items().forEach(item -> output.accept(item.get()));
                        SteleRegistry.items().forEach(item -> output.accept(item.get()));
                    })
                    .build());

    private ModCreativeTab() {
    }
}

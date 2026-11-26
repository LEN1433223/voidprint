package com.voidprint;

import com.mojang.logging.LogUtils;
import com.voidprint.migrate.Migration;
import com.voidprint.migrate.MigrationCatalog;
import com.voidprint.registry.ModBlocks;
import com.voidprint.registry.ModCreativeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Voidprint — 虚空蓝图。
 *
 * <p>模组包含三部分：
 * <ol>
 *   <li><b>建筑方块迁移</b>：把各原模组的建筑方块按原命名空间 1:1 注册（清单见 {@link MigrationCatalog}）；</li>
 *   <li><b>仪式石碑</b>：表驱动注册（{@code SteleCatalog}），右击打开面板，<b>预览</b>包围盒 / <b>成型</b>一次建完；</li>
 *   <li><b>蓝图引擎</b>：{@code .bp} 格式、批量提取、分批放置、区块同步与重启续建。</li>
 * </ol>
 */
@Mod(Voidprint.MODID)
public final class Voidprint {
    public static final String MODID = "voidprint";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Voidprint(IEventBus modEventBus, ModContainer modContainer) {
        // 建筑方块迁移：每个命名空间一份材质表，注册在各自原模组的命名空间下。
        for (Migration.Spec spec : MigrationCatalog.ALL) {
            Migration.register(modEventBus, spec);
        }

        // 虚空蓝图自有内容：魔能核心 + 仪式石碑 + 创造页 + 网络包。
        com.voidprint.registry.CoreBlocks.register(modEventBus); // 先登记核心，再统一注册 DeferredRegister
        com.voidprint.registry.RitualStones.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModCreativeTab.TABS.register(modEventBus);
        modEventBus.addListener(com.voidprint.net.ModNetwork::register);

        modContainer.registerConfig(ModConfig.Type.SERVER, com.voidprint.config.ServerConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, com.voidprint.config.ClientConfig.SPEC);

        com.voidprint.server.ServerEvents.init();
        NeoForge.EVENT_BUS.register(com.voidprint.server.ServerEvents.class);
        NeoForge.EVENT_BUS.register(com.voidprint.server.CoreProtection.class);
    }
}

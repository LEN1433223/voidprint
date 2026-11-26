package com.voidprint.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 客户端配置：石碑「预览」包围盒的显示时长。 */
public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue PREVIEW_SECONDS = BUILDER
            .comment("石碑面板点「预览」后，包围盒线框持续显示的秒数。")
            .defineInRange("previewSeconds", 10, 1, 120);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }

    public static int previewSeconds() {
        return SPEC.isLoaded() ? PREVIEW_SECONDS.get() : 10;
    }
}

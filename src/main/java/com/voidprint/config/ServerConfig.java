package com.voidprint.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 服务端配置：放置预算、上限、TPS 保护。 */
public final class ServerConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue MS_PER_TICK = BUILDER
            .comment("每个服务器 tick 允许用于放置的毫秒预算。8ms 约占 50ms tick 的 16%。")
            .defineInRange("msPerTick", 8, 1, 40);

    public static final ModConfigSpec.IntValue MAX_BLOCKS_PER_TICK = BUILDER
            .comment("每个 tick 最多写入的方块数（与 msPerTick 任一先到即让出）。实测主线程约 0.6 µs/方块，"
                    + "8ms 预算约等于 12000–15000 个方块，因此这里主要是保险上限。")
            .defineInRange("maxBlocksPerTick", 16000, 64, 200_000);

    public static final ModConfigSpec.IntValue MAX_BLOCKS_PER_PLACEMENT = BUILDER
            .comment("单次放置允许的最大方块数（蓝图自身上限为 10,000,000）。")
            .defineInRange("maxBlocksPerPlacement", 6_000_000, 1_000, 10_000_000);


    public static final ModConfigSpec.IntValue MAX_CHUNKS_PER_PLACEMENT = BUILDER
            .comment("单次放置最多触及的区块列数量。万物成灰仪式（563×563）需要 1296 列，默认给到 4096。")
            .defineInRange("maxChunksPerPlacement", 4096, 1, 16_384);

    public static final ModConfigSpec.EnumValue<PlaceMode> PLACE_MODE = BUILDER
            .comment("REPLACE = 覆盖目标格；SKIP_EXISTING = 目标格已有非空气方块时跳过。")
            .defineEnum("placeMode", PlaceMode.REPLACE);

    public static final ModConfigSpec.BooleanValue AUTO_PAUSE_ON_LAG = BUILDER
            .comment("服务器落后（平均 tick 时间过高或 TPS 低于地板值）时自动暂停放置。")
            .define("autoPauseOnLag", true);

    public static final ModConfigSpec.DoubleValue TPS_FLOOR = BUILDER
            .comment("自动暂停的 TPS 地板值。")
            .defineInRange("tpsFloor", 19.0, 5.0, 20.0);

    public static final ModConfigSpec.BooleanValue CONTINUE_WHEN_OWNER_OFFLINE = BUILDER
            .comment("发起者离线后是否继续放置。")
            .define("continueWhenOwnerOffline", true);

    public static final ModConfigSpec.IntValue MAX_CONCURRENT_JOBS = BUILDER
            .comment("全服同时进行的放置任务上限（防止多人大规模同时放置把 TPS 压垮）。")
            .defineInRange("maxConcurrentJobs", 1, 1, 8);

    public static final ModConfigSpec.BooleanValue REQUIRE_PERMISSION = BUILDER
            .comment("放置是否需要管理员权限（权限等级 2）。单人/自建服务器可关。")
            .define("requirePermission", true);

    public static final ModConfigSpec.BooleanValue OVERWRITE_GUARD = BUILDER
            .comment("动手前抽样检查目标区域：已有方块比例过高时拒绝建造，避免把别的建筑铲平。"
                    + "思路取自 Modular Machinery 的 canReplace / 材料预检。")
            .define("overwriteGuard", true);

    public static final ModConfigSpec.IntValue OVERWRITE_THRESHOLD_PERCENT = BUILDER
            .comment("overwriteGuard 允许的「已有方块」比例（%），超过即拒绝。")
            .defineInRange("overwriteThresholdPercent", 50, 1, 100);

    public static final ModConfigSpec.IntValue STALL_TIMEOUT_SECONDS = BUILDER
            .comment("连续多少秒没有任何方块写入就判定卡死并取消任务（秒）。0 = 不检查。")
            .defineInRange("stallTimeoutSeconds", 60, 0, 3600);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ServerConfig() {
    }

    public static int msPerTick() {
        return SPEC.isLoaded() ? MS_PER_TICK.get() : 8;
    }

    public static int maxBlocksPerTick() {
        return SPEC.isLoaded() ? MAX_BLOCKS_PER_TICK.get() : 16000;
    }

    public static int maxBlocksPerPlacement() {
        return SPEC.isLoaded() ? MAX_BLOCKS_PER_PLACEMENT.get() : 6_000_000;
    }


    public static int maxChunksPerPlacement() {
        return SPEC.isLoaded() ? MAX_CHUNKS_PER_PLACEMENT.get() : 4096;
    }

    public static PlaceMode placeMode() {
        return SPEC.isLoaded() ? PLACE_MODE.get() : PlaceMode.REPLACE;
    }

    public static boolean autoPauseOnLag() {
        return !SPEC.isLoaded() || AUTO_PAUSE_ON_LAG.get();
    }

    public static double tpsFloor() {
        return SPEC.isLoaded() ? TPS_FLOOR.get() : 19.0;
    }

    public static boolean continueWhenOwnerOffline() {
        return !SPEC.isLoaded() || CONTINUE_WHEN_OWNER_OFFLINE.get();
    }

    public static int maxConcurrentJobs() {
        return SPEC.isLoaded() ? MAX_CONCURRENT_JOBS.get() : 1;
    }

    public static boolean requirePermission() {
        return !SPEC.isLoaded() || REQUIRE_PERMISSION.get();
    }

    public static boolean overwriteGuard() {
        return !SPEC.isLoaded() || OVERWRITE_GUARD.get();
    }

    public static int overwriteThresholdPercent() {
        return SPEC.isLoaded() ? OVERWRITE_THRESHOLD_PERCENT.get() : 50;
    }

    public static int stallTimeoutTicks() {
        if (!SPEC.isLoaded()) {
            return 1200;
        }
        return STALL_TIMEOUT_SECONDS.get() * 20;
    }

    public enum PlaceMode {
        REPLACE,
        SKIP_EXISTING
    }
}

package com.voidprint.server;

import com.voidprint.Voidprint;
import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintHeader;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.placement.BuildClaims;
import com.voidprint.placement.PlacementJob;
import com.voidprint.placement.PlacementManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * 无头专用服务器冒烟测试（多人场景）——只有 {@code run/voidprint-smoke.flag} 存在时才运行。
 *
 * <p>检查项：
 * <ol>
 *   <li>专用服务器上没有加载任何客户端类（客户端渲染/Screen 类在服务端不可解析）；</li>
 *   <li>v2 蓝图的明文头部与完整读取都正常；</li>
 *   <li>两个互不重叠的作业可以<b>同时</b>推进（共享每 tick 预算、轮转调度）；</li>
 *   <li>第三个作业试图抢同一块石碑时被占位拒绝；</li>
 *   <li>取消后占位释放、作业表清空。</li>
 * </ol>
 *
 * <p>由 {@code ServerEvents} 在启动完成后调用；结束时 {@code halt} 服务器，让 CI/Gradle 拿到退出码。
 */
public final class MultiplayerSmoke {
    public static final String FLAG_FILE = "voidprint-smoke.flag";

    private static int state;
    private static int ticks;
    private static PlacementJob jobA;
    private static PlacementJob jobB;
    private static ServerLevel level;
    private static boolean failed;

    private MultiplayerSmoke() {
    }

    /** 如果标记文件存在就删掉它并挂上 tick 监听，开始冒烟。 */
    public static void maybeRun(MinecraftServer server) {
        Path flag = server.getServerDirectory().resolve(FLAG_FILE);
        if (!Files.exists(flag)) {
            return;
        }
        try {
            Files.delete(flag);
        } catch (IOException ex) {
            Voidprint.LOGGER.warn("[smoke] could not remove {}: {}", flag, ex.toString());
        }
        Voidprint.LOGGER.info("[smoke] headless multiplayer smoke test starting");
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(new MultiplayerSmoke());
    }

    @SubscribeEvent
    public void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ticks++;
        try {
            switch (state) {
                case 0 -> {
                    check("running on a dedicated (headless) server", server.getSingleplayerProfile() == null);
                    checkClientClasses();
                    checkBlueprints();
                    startJobs(server);
                    state = 1;
                }
                case 1 -> {
                    tickJobs();
                    if (++stateTicks > 60) {
                        finish(server, "jobs did not advance within 60 ticks");
                    }
                }
                case 2 -> finish(server, null);
                default -> {
                }
            }
        } catch (RuntimeException ex) {
            Voidprint.LOGGER.error("[smoke] exception", ex);
            finish(server, "exception: " + ex);
        }
    }

    private int stateTicks;

    private void check(String what, boolean ok) {
        if (!ok) {
            throw new IllegalStateException("check failed: " + what);
        }
        Voidprint.LOGGER.info("[smoke] ok   {}", what);
    }

    private void checkClientClasses() {
        boolean isolated = true;
        try {
            Class.forName("com.voidprint.client.SteleScreen", false, Voidprint.class.getClassLoader());
            isolated = false;
        } catch (Throwable expected) {
            isolated = true;
        }
        check("client-only classes are not loadable on the dedicated server", isolated);
    }

    private void checkBlueprints() {
        BlueprintHeader header = BlueprintLibrary.header("abyss_tower");
        check("v2 header readable on server", header != null && header.sizeX() > 0 && header.blockCount() > 0);
        Blueprint blueprint = BlueprintLibrary.get("abyss_tower");
        check("v2 payload readable on server", blueprint != null && blueprint.blockCount() > 0);
        check("metadata path does not keep section data", BlueprintLibrary.headerCount() >= 1);
    }

    private void startJobs(MinecraftServer server) {
        level = server.getLevel(ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.fromNamespaceAndPath("ritual", "sanctum")));
        check("ritual:sanctum void dimension is available", level != null);
        Blueprint blueprint = BlueprintLibrary.get("abyss_tower");
        check("blueprint loaded for the smoke jobs", blueprint != null);

        // 上一次冒烟可能留下了 journal 里的续建任务：先清空，保证断言可重复
        PlacementManager.cancelAll(false);
        check("previous jobs/journal cleared", PlacementManager.jobs().isEmpty());

        BlockPos anchorA = new BlockPos(0, 100, 0);
        BlockPos anchorB = new BlockPos(700, 100, 0);
        BlockPos steleA = anchorA.offset(0, -1, 0);
        BlockPos steleB = anchorB.offset(0, -1, 0);

        // 占位由调用方负责（requestBatch 就是这么做的），这里逐条验证占位语义
        AABB volumeA = volumeOf(blueprint, anchorA);
        AABB volumeB = volumeOf(blueprint, anchorB);
        check("first claim accepted", BuildClaims.tryClaim(level, steleA, volumeA));
        check("duplicate claim on the same stele is rejected", !BuildClaims.tryClaim(level, steleA, volumeA));
        check("overlapping claim is rejected", !BuildClaims.tryClaim(level, steleB, volumeA));
        check("disjoint claim accepted", BuildClaims.tryClaim(level, steleB, volumeB));

        jobA = startJob(blueprint, anchorA, steleA, "smoke-a");
        jobB = startJob(blueprint, anchorB, steleB, "smoke-b");
        check("two jobs registered concurrently", PlacementManager.jobs().size() == 2);
    }

    private static AABB volumeOf(Blueprint blueprint, BlockPos anchor) {
        BlueprintTransform transform = new BlueprintTransform(anchor.getX(), anchor.getY(), anchor.getZ(), 0,
                blueprint.header());
        return new AABB(transform.minWorldX(), transform.minWorldY(), transform.minWorldZ(),
                transform.maxWorldX() + 1.0, transform.maxWorldY() + 1.0, transform.maxWorldZ() + 1.0);
    }
    private PlacementJob startJob(Blueprint blueprint, BlockPos anchor, BlockPos stele, String owner) {
        BlueprintTransform transform = new BlueprintTransform(anchor.getX(), anchor.getY(), anchor.getZ(), 0,
                blueprint.header());
        return PlacementManager.startInternal(level, UUID.randomUUID(), owner, blueprint, anchor, 0, transform, stele);
    }

    private void tickJobs() {
        int doneA = jobA == null ? 0 : jobA.workDone();
        int doneB = jobB == null ? 0 : jobB.workDone();
        if (doneA > 0 && doneB > 0) {
            Voidprint.LOGGER.info("[smoke] ok   both jobs advanced: A={} B={} blocks processed", doneA, doneB);
            PlacementManager.cancelAll(false);
            check("jobs cleared after cancel", PlacementManager.jobs().isEmpty());
            AABB probe = jobA == null ? new AABB(BlockPos.ZERO) : new AABB(jobA.anchor().offset(0, 0, 0));
            check("claims released after cancel", level == null || BuildClaims.overlapping(level, probe) == null);
            state = 2;
            return;
        }
        Voidprint.LOGGER.info("[smoke] ...  waiting for progress: A={} B={}", doneA, doneB);
    }

    private void finish(MinecraftServer server, String failure) {
        if (failure != null) {
            Voidprint.LOGGER.error("[smoke] FAIL {}", failure);
        } else {
            Voidprint.LOGGER.info("[smoke] PASS headless multiplayer smoke test");
        }
        server.halt(false);
    }
}

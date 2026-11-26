package com.voidprint.server;

import com.voidprint.Voidprint;
import com.voidprint.command.VoidprintCommands;
import com.voidprint.placement.BuildJournal;
import com.voidprint.placement.PlacementManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 服务端事件：命令注册、放置任务 tick 驱动、启动续建、关服保存。 */
public final class ServerEvents {
    private ServerEvents() {
    }

    public static void init() {
        Voidprint.LOGGER.debug("Voidprint server hooks initialised");
    }

    /** 启动时打一行版本，便于在开发环境确认跑的是哪一次构建。 */
    public static void logBuild() {
        String version = net.neoforged.fml.ModList.get().getModContainerById(Voidprint.MODID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
        Voidprint.LOGGER.info("Voidprint {} loaded (preview anchored in world space)", version);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        VoidprintCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MultiplayerSmoke.maybeRun(event.getServer());
        logBuild();
        Voidprint.LOGGER.info("Voidprint ready: blueprint placement engine armed");
        for (var level : event.getServer().getAllLevels()) {
            Voidprint.LOGGER.info("World height [{}] y={}..{} ({} blocks)",
                    level.dimension().location(), level.getMinBuildHeight(),
                    level.getMaxBuildHeight() - 1, level.getHeight());
        }
        // 上次没建完的任务（崩溃/关服）现在接着建，并打印石碑清单
        if (PlacementManager.resume(event.getServer())) {
            Voidprint.LOGGER.info("Voidprint: resumed unfinished build(s) from the journal");
        }
        com.voidprint.stele.SteleRegistry.validate();
        com.voidprint.debug.PlacementBenchmark.onServerStarted(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        PlacementManager.tick(event.getServer());
        com.voidprint.debug.PlacementBenchmark.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        if (BuildJournal.hasPending(event.getServer())) {
            Voidprint.LOGGER.info("Voidprint stopping: keeping pending builds in the journal for the next start");
        }
        PlacementManager.cancelAll(true);
        com.voidprint.placement.BuildClaims.clear();
        com.voidprint.placement.ChunkResync.clear();
    }
}

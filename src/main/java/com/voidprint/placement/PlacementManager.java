package com.voidprint.placement;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.Voidprint;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintSection;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.config.ServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 全服放置任务调度 + 分批建造。
 *
 * <p>点一次「成型」就持续建造到整座建筑完成（不再分批），期间可随时取消；
 * 已加载区块、解析好的方块状态、游标在任务内一直保留。
 *
 * <p>多人服务器上的安全阀都在这里：并发上限、每人一个、方块与区块上限、TPS 自动让出、每 tick 毫秒预算。
 */
public final class PlacementManager {
    private static final List<PlacementJob> JOBS = new ArrayList<>();
    private static int tickCounter;

    private PlacementManager() {
    }

    public static List<PlacementJob> jobs() {
        return List.copyOf(JOBS);
    }

    public static PlacementJob jobOf(UUID owner) {
        for (PlacementJob job : JOBS) {
            if (job.ownerId().equals(owner)) {
                return job;
            }
        }
        return null;
    }

    /**
     * 开始建造（一次到底）：从点击「成型」起持续放置，直到整座建筑完成。
     * 同一玩家已有同一锚点的任务时只提示"正在建造"，不会重复启动。
     */
    public static boolean requestBatch(ServerPlayer player, Blueprint blueprint, BlockPos anchor, int rotation) {
        return requestBatch(player, blueprint, anchor, rotation, null);
    }

    /**
     * 从石碑发起建造：额外做「占位」检查（同一片空间只允许一个建造），并写重启日志。
     *
     * @param stele 发起建造的石碑位置；命令直接建造时传 {@code null}
     */
    public static boolean requestBatch(ServerPlayer player, Blueprint blueprint, BlockPos anchor, int rotation,
                                       BlockPos stele) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (ServerConfig.requirePermission() && !player.hasPermissions(2)) {
            player.displayClientMessage(Component.translatable("message.voidprint.job_rejected",
                    Component.translatable("message.voidprint.rejected_permission")), true);
            return false;
        }

        int normalizedRotation = rotation & 3;
        PlacementJob existing = jobOf(player.getUUID());
        if (existing != null) {
            if (!existing.matches(blueprint.id(), anchor, normalizedRotation)) {
                player.displayClientMessage(Component.translatable("message.voidprint.job_rejected",
                        Component.translatable("message.voidprint.rejected_busy")), true);
                return false;
            }
            player.displayClientMessage(Component.translatable("message.voidprint.rejected_busy"), true);
            return false;
        }

        if (JOBS.size() >= ServerConfig.maxConcurrentJobs()) {
            player.displayClientMessage(Component.translatable("message.voidprint.job_rejected",
                    Component.translatable("message.voidprint.rejected_concurrency")), true);
            return false;
        }
        if (blueprint.blockCount() > ServerConfig.maxBlocksPerPlacement()) {
            player.displayClientMessage(Component.translatable("message.voidprint.too_large",
                    blueprint.blockCount(), ServerConfig.maxBlocksPerPlacement()), true);
            return false;
        }


        BlueprintTransform transform = new BlueprintTransform(
                anchor.getX(), anchor.getY(), anchor.getZ(), normalizedRotation, blueprint.header());

        if (transform.minWorldY() < level.getMinBuildHeight() || transform.maxWorldY() > level.getMaxBuildHeight() - 1) {
            player.displayClientMessage(Component.translatable("message.voidprint.out_of_bounds", blueprint.sizeY()), true);
            return false;
        }

        // 预检：蓝图里引用的方块是否都已注册（防止某个迁移命名空间没装上，导致空洞）
        List<String> unresolved = new ArrayList<>();
        for (String stateKey : blueprint.palette()) {
            if (!com.voidprint.blueprint.StateMapper.blockExists(stateKey)) {
                unresolved.add(stateKey);
            }
        }
        if (!unresolved.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.voidprint.rejected_unresolved",
                    unresolved.size(), String.join(", ",
                            unresolved.subList(0, Math.min(3, unresolved.size())))), false);
            return false;
        }

        Set<Long> chunks = new LinkedHashSet<>();
        BlueprintSection[] sections = blueprint.sections();
        int gridX = blueprint.gridX();
        int gridZ = blueprint.gridZ();
        // 随模组发布的蓝图（万物成灰 563x563 = 1296 列）必须开箱可用：配置值低于 4096 时按 4096 兜底，
        // 管理员显式调大则照办（老存档里遗留的 1024 也不会再拦人）。
        int chunkLimit = Math.max(ServerConfig.maxChunksPerPlacement(), 4096);
        for (int linear = 0; linear < sections.length; linear++) {
            if (sections[linear] == null) {
                continue;
            }
            int sy = linear / (gridX * gridZ);
            int rest = linear - sy * gridX * gridZ;
            int sx = rest / gridZ;
            int sz = rest - sx * gridZ;
            for (long key : transform.chunkKeysOfSection(sx, sy, sz)) {
                chunks.add(key);
            }
            if (chunks.size() > chunkLimit) {
                player.displayClientMessage(Component.translatable("message.voidprint.job_rejected",
                        Component.translatable("message.voidprint.rejected_chunks",
                                blueprint.sizeX() + "x" + blueprint.sizeZ(), chunks.size(), chunkLimit)), true);
                return false;
            }
        }

        AABB volume = new AABB(
                transform.minWorldX(), transform.minWorldY(), transform.minWorldZ(),
                transform.maxWorldX() + 1.0, transform.maxWorldY() + 1.0, transform.maxWorldZ() + 1.0);
        if (stele != null) {
            if (!BuildClaims.tryClaim(level, stele, volume)) {
                BlockPos other = BuildClaims.overlapping(level, volume);
                player.displayClientMessage(Component.translatable("message.voidprint.rejected_overlap",
                        other == null ? "?" : other.toShortString()), true);
                return false;
            }
            if (ServerConfig.overwriteGuard()
                    && countObstruction(level, transform, blueprint) > ServerConfig.overwriteThresholdPercent()) {
                BuildClaims.release(level, stele);
                player.displayClientMessage(Component.translatable("message.voidprint.rejected_obstructed"), true);
                return false;
            }
        }

        startInternal(level, player.getUUID(), player.getGameProfile().getName(),
                blueprint, anchor, normalizedRotation, transform, stele);
        player.displayClientMessage(Component.translatable("message.voidprint.job_started",
                blueprint.displayName(), blueprint.blockCount()), false);
        return true;
    }

    /**
     * 抽样估算目标区域中「已有别的方块、且与蓝图不一致」的格子占比（%）：最多 4096 次 getBlockState。
     *
     * <p>已经建好的同款建筑不算障碍（重跑是幂等的）；别人建的建筑、山体才会被计入。
     * 超过阈值就拒绝动手，避免把别人的建筑铲平。
     */
    /**
     * 真正创建并登记一个作业（不做提示、不重复校验）：作业已在 {@code JOBS} 与 {@code BuildJournal} 里。
     * 供命令、续建与无头冒烟测试复用。
     */
    public static PlacementJob startInternal(ServerLevel level, UUID ownerId, String ownerName, Blueprint blueprint,
                                      BlockPos anchor, int rotation, BlueprintTransform transform, BlockPos stele) {
        PlacementJob job = new PlacementJob(level, blueprint, anchor, rotation, transform,
                ownerId, ownerName, stele);
        JOBS.add(job);
        if (stele != null) {
            BuildJournal.put(level.getServer(),
                    new BuildJournal.Entry(blueprint.id(), anchor.immutable(), rotation,
                            ownerId, ownerName, stele.immutable(), level.dimension().location().toString()));
        }
        return job;
    }
    private static int countObstruction(ServerLevel level, BlueprintTransform transform, Blueprint blueprint) {
        int step = Math.max(1, blueprint.blockCount() / 4096);
        BlockState[] states = new BlockState[blueprint.palette().size()];
        boolean[] air = new boolean[states.length];
        for (int i = 0; i < states.length; i++) {
            states[i] = com.voidprint.blueprint.StateMapper.get(blueprint.palette().get(i));
            air[i] = blueprint.air(i);
        }
        int samples = 0;
        int blocked = 0;
        BlueprintSection[] sections = blueprint.sections();
        int gridX = blueprint.gridX();
        int gridZ = blueprint.gridZ();
        for (int linear = 0, seen = 0; linear < sections.length; linear++) {
            BlueprintSection section = sections[linear];
            if (section == null) {
                continue;
            }
            int sy = linear / (gridX * gridZ);
            int rest = linear - sy * gridX * gridZ;
            int sx = rest / gridZ;
            int sz = rest - sx * gridZ;
            for (int index = 0; index < 4096; index++, seen++) {
                if (seen % step != 0) {
                    continue;
                }
                int paletteIndex = section.get(index);
                if (air[paletteIndex]) {
                    continue;
                }
                int lx = sx * 16 + (index & 15);
                int ly = sy * 16 + ((index >> 8) & 15);
                int lz = sz * 16 + ((index >> 4) & 15);
                BlockPos pos = new BlockPos(transform.worldX(lx, lz), transform.worldY(ly), transform.worldZ(lx, lz));
                BlockState current = level.getBlockState(pos);
                if (!current.isAir() && current != states[paletteIndex]) {
                    blocked++;
                }
                samples++;
            }
        }
        return samples == 0 ? 0 : (int) (100L * blocked / samples);
    }


    public static void tick(MinecraftServer server) {
        // 先处理上一轮建造结束后安排的整块重发（每 tick 最多 8 个区块）
        ChunkResync.tick(8);
        if (JOBS.isEmpty()) {
            return;
        }
        if (ServerConfig.autoPauseOnLag()) {
            double averageMillis = server.getAverageTickTimeNanos() / 1.0E6;
            double tps = averageMillis <= 0 ? 20.0 : Math.min(20.0, 1000.0 / averageMillis);
            if (tps < ServerConfig.tpsFloor()) {
                return;
            }
        }
        tickCounter++;
        // 多人服务器：所有作业共享同一份每 tick 预算，避免 N 个作业各吃 msPerTick 把主线程拖垮；
        // 起始作业按 tickCounter 轮转，预算用完时不会有作业被永久饿死。
        long deadlineNanos = System.nanoTime() + ServerConfig.msPerTick() * 1_000_000L;
        int blocksBudget = ServerConfig.maxBlocksPerTick();
        int jobCount = JOBS.size();
        List<PlacementJob> order = new ArrayList<>(jobCount);
        int startIndex = jobCount == 0 ? 0 : (int) (tickCounter % jobCount);
        for (int i = 0; i < jobCount; i++) {
            order.add(JOBS.get((startIndex + i) % jobCount));
        }
        List<PlacementJob> finished = new ArrayList<>();
        for (PlacementJob job : order) {
            long remainingNanos = deadlineNanos - System.nanoTime();
            int millis = (int) Math.max(0L, remainingNanos / 1_000_000L);
            int share = Math.max(64, blocksBudget / Math.max(1, jobCount));
            if (millis <= 0 || share <= 0 || blocksBudget <= 0) {
                break;
            }
            int before = job.workDone();
            boolean done;
            try {
                done = job.tick(millis, share);
            } catch (RuntimeException ex) {
                com.voidprint.Voidprint.LOGGER.error("Placement job for {} failed", job.ownerName(), ex);
                job.cancel();
                done = true;
            }
            job.noteProgress(before);
            blocksBudget -= Math.max(0, job.workDone() - before);
            if (!done && job.stalledTicks() > ServerConfig.stallTimeoutTicks()) {
                com.voidprint.Voidprint.LOGGER.warn("[placement] job for {} stalled for {} ticks, cancelling",
                        job.ownerName(), job.stalledTicks());
                ServerPlayer stalledOwner = server.getPlayerList().getPlayer(job.ownerId());
                if (stalledOwner != null) {
                    stalledOwner.displayClientMessage(Component.translatable("message.voidprint.job_stalled"), false);
                }
                job.cancel();
                done = true;
            }
            ServerPlayer owner = server.getPlayerList().getPlayer(job.ownerId());
            if (!done && owner != null && tickCounter % 10 == 0) {
                owner.displayClientMessage(Component.translatable("message.voidprint.job_progress",
                        job.blueprint().displayName(), job.workDone(), job.totalBlocks()), true);
            }
            if (done) {
                finished.add(job);
            }
        }
        for (PlacementJob job : finished) {
            JOBS.remove(job);
            ServerPlayer owner = server.getPlayerList().getPlayer(job.ownerId());
            ChunkResync.enqueue(job.level(), job.touchedChunks());
            release(job);
            if (job.phase() == PlacementJob.Phase.DONE) {
                com.voidprint.Voidprint.LOGGER.info("Placement of {} finished: {} blocks processed, {} placed, {} chunks, {}s",
                        job.blueprint().id(), job.workDone(), job.placed(), job.chunkCount(),
                        String.format(Locale.ROOT, "%.1f", job.elapsedSeconds()));
                if (owner != null) {
                    owner.displayClientMessage(Component.translatable("message.voidprint.job_done",
                            job.placed(), String.format(Locale.ROOT, "%.1f", job.elapsedSeconds())), false);
                }
            } else if (owner != null) {
                owner.displayClientMessage(Component.translatable("message.voidprint.job_cancelled", job.workDone()), false);
            }
            BuildJournal.remove(job.level().getServer(), job.stele(), job.anchor());
        }
    }

    private static void release(PlacementJob job) {
        if (job.stele() != null) {
            BuildClaims.release(job.level(), job.stele());
        }
    }

    /**
     * 服务器启动时续建：读 {@code data/voidprint_pending.dat}，把上次没建完的任务全部重新排上。
     *
     * <p>放置是幂等的，所以不保存游标——从头再走一遍，已经建好的格子只做一次状态比较就跳过
     * （381 万方块重扫约 2 秒）。
     *
     * @return 是否有任务被恢复
     */
    public static boolean resume(MinecraftServer server) {
        List<BuildJournal.Entry> entries = BuildJournal.loadAll(server);
        if (entries.isEmpty()) {
            return false;
        }
        boolean resumedAny = false;
        for (BuildJournal.Entry entry : entries) {
            if (resumeOne(server, entry)) {
                resumedAny = true;
            }
        }
        return resumedAny;
    }

    private static boolean resumeOne(MinecraftServer server, BuildJournal.Entry entry) {
        Blueprint blueprint = BlueprintLibrary.get(entry.blueprintId());
        if (blueprint == null) {
            Voidprint.LOGGER.warn("[journal] blueprint {} is gone, dropping that pending build", entry.blueprintId());
            BuildJournal.remove(server, entry.stele(), entry.anchor());
            return false;
        }
        ServerLevel level = server.overworld();
        if (entry.dimension() != null && !entry.dimension().isBlank()) {
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key =
                    net.minecraft.resources.ResourceKey.create(
                            net.minecraft.core.registries.Registries.DIMENSION,
                            net.minecraft.resources.ResourceLocation.parse(entry.dimension()));
            ServerLevel found = server.getLevel(key);
            if (found != null) {
                level = found;
            }
        }
        int rotation = entry.rotation() & 3;
        BlueprintTransform transform = new BlueprintTransform(
                entry.anchor().getX(), entry.anchor().getY(), entry.anchor().getZ(), rotation, blueprint.header());
        AABB volume = new AABB(
                transform.minWorldX(), transform.minWorldY(), transform.minWorldZ(),
                transform.maxWorldX() + 1.0, transform.maxWorldY() + 1.0, transform.maxWorldZ() + 1.0);
        if (entry.stele() != null && !BuildClaims.tryClaim(level, entry.stele(), volume)) {
            Voidprint.LOGGER.warn("[journal] cannot resume {} at {}: volume busy, dropping that entry",
                    entry.blueprintId(), entry.anchor());
            BuildJournal.remove(server, entry.stele(), entry.anchor());
            return false;
        }
        PlacementJob job = new PlacementJob(level, blueprint, entry.anchor(), rotation, transform,
                entry.owner(), entry.ownerName(), entry.stele());
        JOBS.add(job);
        Voidprint.LOGGER.info("[journal] resuming {} at {} ({})", entry.blueprintId(), entry.anchor(),
                entry.dimension());
        return true;
    }

    public static boolean cancel(UUID owner) {
        PlacementJob job = jobOf(owner);
        if (job == null) {
            return false;
        }
        job.cancel();
        JOBS.remove(job);
        ChunkResync.enqueue(job.level(), job.touchedChunks());
        release(job);
        BuildJournal.remove(job.level().getServer(), job.stele(), job.anchor());
        return true;
    }

    /** 石碑被破坏时取消由它发起的建造。 */
    public static boolean cancelByStele(ServerLevel level, BlockPos stele) {
        for (PlacementJob job : List.copyOf(JOBS)) {
            if (job.stele() != null && job.stele().equals(stele) && job.level() == level) {
                job.cancel();
                JOBS.remove(job);
                ChunkResync.enqueue(job.level(), job.touchedChunks());
                release(job);
                BuildJournal.remove(level.getServer(), stele, job.anchor());
                return true;
            }
        }
        BuildClaims.release(level, stele);
        return false;
    }

    /**
     * @param keepJournal 关闭服务器时为 true：保留重启日志，下次启动自动续建
     */
    public static void cancelAll(boolean keepJournal) {
        for (PlacementJob job : List.copyOf(JOBS)) {
            job.cancel();
            ChunkResync.enqueue(job.level(), job.touchedChunks());
            release(job);
            if (!keepJournal) {
                BuildJournal.remove(job.level().getServer(), job.stele(), job.anchor());
            }
        }
        JOBS.clear();
    }

    public static void cancelAll() {
        cancelAll(false);
    }
}

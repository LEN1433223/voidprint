package com.voidprint.placement;

import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintSection;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.blueprint.StateMapper;
import com.voidprint.config.ServerConfig;
import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 一次放置任务。
 *
 * <p>设计要点：
 * <ul>
 *   <li><b>按区块列流式</b>：先给全部目标区块挂 ticket 并等待加载完成，再按 section 顺序写入；</li>
 *   <li><b>限时</b>：每 tick 用完 {@code msPerTick} 或 {@code maxBlocksPerTick} 就让出主线程；</li>
 *   <li><b>一次到底</b>：任务从点击「成型」起持续建造，直到整座建筑完成；中间可随时取消；</li>
 *   <li><b>不触发逐方块同步</b>：{@code setBlock(..., UPDATE_KNOWN_SHAPE)} 跳过邻居形状更新，
 *       也不发包；客户端由 {@link ClientSync} 按 section 批量刷新；</li>
 *   <li><b>幂等</b>：目标格已经是同一状态时 {@code setBlock} 直接返回 false，重跑只补差量。</li>
 * </ul>
 */
public final class PlacementJob {
    public enum Phase {
        WAITING_CHUNKS,
        RUNNING,
        DONE,
        CANCELLED
    }

    private final ServerLevel level;
    private final Blueprint blueprint;
    private final BlockPos anchor;
    private final int rotation;
    private final BlueprintTransform transform;
    private final UUID ownerId;
    private final String ownerName;
    private final BlockState[] states;
    private final boolean[] paletteAir;
    private final int totalBlocks;

    private final ArrayDeque<BlueprintSection> readyQueue = new ArrayDeque<>();
    private final List<BlueprintSection> waiting = new ArrayList<>();
    private final Set<Long> readyChunks = new LinkedHashSet<>();
    private final Set<Long> unreadyChunks = new LinkedHashSet<>();
    private final Set<Long> ticketedChunks = new LinkedHashSet<>();
    private final Map<Long, ShortOpenHashSet> pendingChanges = new java.util.LinkedHashMap<>();
    /** 本次任务碰过的区块（任务结束后整块重发，保证客户端拿到最终数据）。 */
    private final Set<Long> touchedChunks = new LinkedHashSet<>();

    private Phase phase = Phase.RUNNING;
    private int blockIndex;
    private int placed;
    private int skipped;
    private int workDone;
    private long startedNanos;
    private int elapsedTicks;
    private final int initialChunks;
    private final BlockPos stele;
    private int lastWorkDone;
    private int stalledTicks;

    public PlacementJob(ServerLevel level, Blueprint blueprint, BlockPos anchor, int rotation, BlueprintTransform transform,
                        UUID ownerId, String ownerName) {
        this(level, blueprint, anchor, rotation, transform, ownerId, ownerName, null);
    }

    public PlacementJob(ServerLevel level, Blueprint blueprint, BlockPos anchor, int rotation, BlueprintTransform transform,
                        UUID ownerId, String ownerName, BlockPos stele) {
        this.level = level;
        this.blueprint = blueprint;
        this.anchor = anchor.immutable();
        this.rotation = rotation & 3;
        this.transform = transform;
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.stele = stele == null ? null : stele.immutable();
        this.totalBlocks = blueprint.blockCount();

        List<String> palette = blueprint.palette();
        this.states = new BlockState[palette.size()];
        this.paletteAir = new boolean[palette.size()];
        for (int i = 0; i < palette.size(); i++) {
            this.states[i] = StateMapper.get(palette.get(i));
            this.paletteAir[i] = blueprint.air(i);
        }

        BlueprintSection[] sections = blueprint.sections();
        int gridX = blueprint.gridX();
        int gridZ = blueprint.gridZ();
        for (int linear = 0; linear < sections.length; linear++) {
            BlueprintSection section = sections[linear];
            if (section == null) {
                continue;
            }
            int sy = linear / (gridX * gridZ);
            int rest = linear - sy * gridX * gridZ;
            int sx = rest / gridZ;
            int sz = rest - sx * gridZ;
            for (long key : transform.chunkKeysOfSection(sx, sy, sz)) {
                unreadyChunks.add(key);
            }
            waiting.add(section);
        }
        for (long key : unreadyChunks) {
            ChunkPos pos = new ChunkPos(BlueprintTransform.chunkKeyX(key), BlueprintTransform.chunkKeyZ(key));
            ChunkLoader.acquire(level, pos);
            ticketedChunks.add(key);
        }
        this.initialChunks = ticketedChunks.size();
        this.startedNanos = System.nanoTime();
    }

    public UUID ownerId() {
        return ownerId;
    }

    /** 发起建造的石碑；命令直接建造时为 null。 */
    public BlockPos stele() {
        return stele;
    }

    /** 连续多少 tick 没有写入任何方块（用于卡死检测）。 */
    public int stalledTicks() {
        return stalledTicks;
    }

    void noteProgress(int before) {
        if (workDone > before) {
            lastWorkDone = workDone;
            stalledTicks = 0;
        } else if (phase() == Phase.RUNNING) {
            // 只有真正在跑（区块已就绪）却没写出方块才算卡死；等待区块加载不算
            stalledTicks++;
        } else {
            stalledTicks = 0;
        }
    }

    public String ownerName() {
        return ownerName;
    }

    public Blueprint blueprint() {
        return blueprint;
    }

    public BlockPos anchor() {
        return anchor;
    }

    public int rotation() {
        return rotation;
    }

    public int totalBlocks() {
        return totalBlocks;
    }

    public int placed() {
        return placed;
    }

    public int skipped() {
        return skipped;
    }

    /** 已处理（放置 / 已存在 / 跳过）的蓝图方块数，分批进度以它为准。 */
    public int workDone() {
        return workDone;
    }

    public boolean matches(String blueprintId, BlockPos anchor, int rotation) {
        return blueprint.id().equals(blueprintId)
                && this.anchor.equals(anchor)
                && this.rotation == (rotation & 3);
    }

    public Phase phase() {
        return phase;
    }

    public int chunkCount() {
        return initialChunks;
    }

    public void cancel() {
        if (phase == Phase.RUNNING || phase == Phase.WAITING_CHUNKS) {
            flushChanges();
            phase = Phase.CANCELLED;
            releaseTickets();
        }
    }

    public void releaseTickets() {
        for (long key : ticketedChunks) {
            ChunkLoader.release(level, new ChunkPos(BlueprintTransform.chunkKeyX(key), BlueprintTransform.chunkKeyZ(key)));
        }
        ticketedChunks.clear();
    }

    public double elapsedSeconds() {
        return (System.nanoTime() - startedNanos) / 1.0E9;
    }

    /** 每 tick 调用；返回 true 表示任务已结束（完成或取消），false 表示还没结束（可能在等区块或等配额）。 */
    public boolean tick(int millisecondsBudget, int blocksBudget) {
        if (phase != Phase.RUNNING && phase != Phase.WAITING_CHUNKS) {
            return true;
        }
        elapsedTicks++;
        if (!unreadyChunks.isEmpty() && (elapsedTicks % 10 == 1 || readyQueue.isEmpty())) {
            refreshChunkReadiness();
        }
        if (readyQueue.isEmpty()) {
            if (waiting.isEmpty()) {
                finish();
                return true;
            }
            return false;
        }

        long deadline = System.nanoTime() + millisecondsBudget * 1_000_000L;
        int budgetLeft = blocksBudget;
        while (!readyQueue.isEmpty()) {
            BlueprintSection section = readyQueue.peek();
            int written = writeSection(section, deadline, budgetLeft);
            budgetLeft -= written;
            if (blockIndex < Blueprint.SECTION_VOLUME) {
                flushChanges();
                return false;
            }
            readyQueue.poll();
            blockIndex = 0;
            flushChanges();
            if (budgetLeft <= 0 || System.nanoTime() >= deadline) {
                return false;
            }
        }
        if (waiting.isEmpty()) {
            finish();
            return true;
        }
        return false;
    }

    private int writeSection(BlueprintSection section, long deadline, int budgetLeft) {
        int baseX = section.sectionX() << 4;
        int baseY = section.sectionY() << 4;
        int baseZ = section.sectionZ() << 4;
        ServerConfig.PlaceMode mode = ServerConfig.placeMode();
        int written = 0;
        for (; blockIndex < Blueprint.SECTION_VOLUME; blockIndex++) {
            if (written >= budgetLeft) {
                return written;
            }
            if ((blockIndex & 63) == 0 && System.nanoTime() >= deadline) {
                return written;
            }
            int paletteIndex = section.get(blockIndex);
            if (paletteAir[paletteIndex]) {
                continue;
            }
            workDone++;
            int localX = baseX + (blockIndex & 15);
            int localY = baseY + ((blockIndex >> 8) & 15);
            int localZ = baseZ + ((blockIndex >> 4) & 15);
            int worldX = transform.worldX(localX, localZ);
            int worldY = transform.worldY(localY);
            int worldZ = transform.worldZ(localX, localZ);
            BlockPos pos = new BlockPos(worldX, worldY, worldZ);

            BlockState state = states[paletteIndex];
            if (mode == ServerConfig.PlaceMode.SKIP_EXISTING && !level.getBlockState(pos).isAir()) {
                skipped++;
                continue;
            }
            if (level.setBlock(pos, state, Block.UPDATE_KNOWN_SHAPE)) {
                placed++;
                written++;
                long sectionKey = SectionPos.asLong(worldX >> 4, worldY >> 4, worldZ >> 4);
                short local = (short) (((worldY & 15) << 8) | ((worldZ & 15) << 4) | (worldX & 15));
                pendingChanges.computeIfAbsent(sectionKey, k -> new ShortOpenHashSet()).add(local);
                touchedChunks.add(ChunkPos.asLong(worldX >> 4, worldZ >> 4));
                if (pendingChanges.size() > 64) {
                    flushChanges();
                }
            }
        }
        return written;
    }

    public ServerLevel level() {
        return level;
    }

    /** 本次任务碰过的区块（长整型区块键）。 */
    public Set<Long> touchedChunks() {
        return touchedChunks;
    }

    private void flushChanges() {
        if (pendingChanges.isEmpty()) {
            return;
        }
        for (Map.Entry<Long, ShortOpenHashSet> entry : pendingChanges.entrySet()) {
            ShortSet positions = entry.getValue();
            ClientSync.sendSection(level, entry.getKey(), positions);
        }
        pendingChanges.clear();
    }

    private void refreshChunkReadiness() {
        if (!unreadyChunks.isEmpty()) {
            List<Long> loaded = new ArrayList<>();
            for (long key : unreadyChunks) {
                if (ChunkLoader.isFull(level, new ChunkPos(BlueprintTransform.chunkKeyX(key), BlueprintTransform.chunkKeyZ(key)))) {
                    loaded.add(key);
                }
            }
            for (long key : loaded) {
                unreadyChunks.remove(key);
                readyChunks.add(key);
            }
        }
        if (readyChunks.isEmpty()) {
            return;
        }
        for (int i = waiting.size() - 1; i >= 0; i--) {
            BlueprintSection section = waiting.get(i);
            long[] keys = transform.chunkKeysOfSection(section.sectionX(), section.sectionY(), section.sectionZ());
            boolean allReady = true;
            for (long key : keys) {
                if (!readyChunks.contains(key)) {
                    allReady = false;
                    break;
                }
            }
            if (allReady) {
                waiting.remove(i);
                readyQueue.add(section);
            }
        }
    }

    private void finish() {
        flushChanges();
        phase = Phase.DONE;
        releaseTickets();
    }

    /** 进度文本（给 actionbar / 命令用）。 */
    public String progressText() {
        int percent = totalBlocks == 0 ? 100 : (int) Math.min(100, workDone * 100L / totalBlocks);
        return String.format("%d%%  %d / %d  blocks  %.0fs",
                percent, workDone, totalBlocks, elapsedSeconds());
    }
}

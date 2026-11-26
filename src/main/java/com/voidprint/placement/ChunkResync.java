package com.voidprint.placement;

import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.List;

/**
 * 建造结束后的「整块重发」补偿。
 *
 * <p>建造过程中客户端靠 {@link ClientSync} 的 section 包增量刷新；但有两种情况会漏：
 * <ul>
 *   <li>写方块时玩家还没收到那个区块（section 包被客户端丢弃），之后收到的区块副本却仍旧落后；</li>
 *   <li>玩家刚好在视距边缘，区块发送与 section 包的先后顺序不稳定。</li>
 * </ul>
 *
 * <p>所以任务结束时把这次碰过的区块**整块重发一遍**（含光照），并在 2 秒后再补发一遍
 * （给客户端留出收区块的时间），保证它拿到的就是最终结果。每 tick 最多发 {@code budget} 个区块。
 */
public final class ChunkResync {
    private record Pending(ServerLevel level, long chunkKey) {
    }

    private static final Deque<Pending> FIRST = new ArrayDeque<>();
    private static final Deque<Pending> SECOND = new ArrayDeque<>();
    private static int secondDelayTicks;
    private static boolean secondStarted;
    private static int sentChunks;
    private static boolean logged;

    private ChunkResync() {
    }

    public static void enqueue(ServerLevel level, Collection<Long> chunkKeys) {
        for (long key : chunkKeys) {
            FIRST.add(new Pending(level, key));
            SECOND.add(new Pending(level, key));
        }
        sentChunks = 0;
        logged = false;
        secondDelayTicks = 40;
        secondStarted = false;
    }

    public static int pending() {
        return FIRST.size() + SECOND.size();
    }

    public static void clear() {
        FIRST.clear();
        SECOND.clear();
        secondDelayTicks = 0;
        secondStarted = false;
        sentChunks = 0;
        logged = false;
    }

    /** 每 tick 调用：最多重发 {@code budget} 个区块。 */
    public static void tick(int budget) {
        if (!FIRST.isEmpty()) {
            sendBatch(budget, FIRST);
            return;
        }
        if (SECOND.isEmpty()) {
            logSummary();
            return;
        }
        if (!secondStarted) {
            if (secondDelayTicks > 0) {
                secondDelayTicks--;
                return;
            }
            // 第一遍发完后再等 40 tick（2 秒），然后补发第二遍
            secondStarted = true;
        }
        sendBatch(budget, SECOND);
        if (SECOND.isEmpty()) {
            logSummary();
        }
    }

    private static void sendBatch(int budget, Deque<Pending> queue) {
        for (int i = 0; i < budget && !queue.isEmpty(); i++) {
            Pending pending = queue.poll();
            ServerLevel level = pending.level();
            int x = ChunkPos.getX(pending.chunkKey());
            int z = ChunkPos.getZ(pending.chunkKey());
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk == null) {
                continue;
            }
            List<ServerPlayer> players = level.getChunkSource().chunkMap.getPlayers(new ChunkPos(x, z), false);
            if (players.isEmpty()) {
                continue;
            }
            ClientboundLevelChunkWithLightPacket packet = new ClientboundLevelChunkWithLightPacket(
                    chunk, level.getLightEngine(), null, null);
            for (ServerPlayer player : players) {
                player.connection.send(packet);
            }
            sentChunks++;
        }
    }

    private static void logSummary() {
        if (!logged && sentChunks > 0) {
            logged = true;
            com.voidprint.Voidprint.LOGGER.info("[resync] re-sent {} chunk(s) to clients", sentChunks);
        }
    }

    public static int sentChunks() {
        return sentChunks;
    }
}

package com.voidprint.placement;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.Comparator;

/**
 * 区块加载：放置期间给目标区块列挂一个"加载到 FULL"的票据，等到区块真正可用再写入。
 *
 * <p>使用自定义票据而不是 {@code /forceload}，因此不会污染世界的强制加载列表，任务结束即释放。
 */
public final class ChunkLoader {
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("voidprint_placement", Comparator.comparingLong(ChunkPos::toLong));

    private ChunkLoader() {
    }

    public static void acquire(ServerLevel level, ChunkPos pos) {
        level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
    }

    public static void release(ServerLevel level, ChunkPos pos) {
        level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
    }

    /** 区块是否已经完整加载（FULL）。 */
    public static boolean isFull(ServerLevel level, ChunkPos pos) {
        return level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.FULL, false) instanceof LevelChunk;
    }
}

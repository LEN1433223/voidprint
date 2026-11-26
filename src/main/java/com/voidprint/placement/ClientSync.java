package com.voidprint.placement;

import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.List;

/**
 * 客户端同步：按 16³ section 批量发包。
 *
 * <p>3,800,000 个方块如果逐方块发包是 ~150 MB 且客户端会卡死数分钟；按 section 打包只有 ~10 MB。
 * 放置时 {@code Level#setBlock} 使用 {@code UPDATE_KNOWN_SHAPE}，不产生逐方块包，全部由这里负责。
 */
public final class ClientSync {
    private ClientSync() {
    }

    public static void sendSection(ServerLevel level, long sectionKey, ShortSet positions) {
        if (positions.isEmpty()) {
            return;
        }
        SectionPos sectionPos = SectionPos.of(sectionKey);
        LevelChunk chunk = level.getChunkSource().getChunkNow(sectionPos.x(), sectionPos.z());
        if (chunk == null) {
            return;
        }
        int sectionIndex = chunk.getSectionIndex(sectionPos.minBlockY());
        LevelChunkSection section = chunk.getSection(sectionIndex);
        ClientboundSectionBlocksUpdatePacket packet =
                new ClientboundSectionBlocksUpdatePacket(sectionPos, positions, section);

        List<ServerPlayer> players = level.getChunkSource().chunkMap
                .getPlayers(new ChunkPos(sectionPos.x(), sectionPos.z()), false);
        for (ServerPlayer player : players) {
            player.connection.send(packet);
        }
    }

    public static ShortSet newPositionSet() {
        return new ShortOpenHashSet();
    }
}

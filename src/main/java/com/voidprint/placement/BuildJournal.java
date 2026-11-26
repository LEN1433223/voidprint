package com.voidprint.placement;

import com.voidprint.Voidprint;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 建造日志：把「正在建造」的任务写到存档里，服务器重启/崩溃后自动续建。
 *
 * <p>支持**多条并存**（多座石碑同时建造）。不需要保存游标：放置是幂等的，重跑一次已经建好的区域
 * 只是读一遍方块状态再跳过（实测 381 万方块重扫约 2 秒），所以只要记住
 * 蓝图 / 锚点 / 旋转 / 石碑位置 / 维度 / 发起人即可。
 *
 * <p>日志文件：{@code <world>/data/voidprint_pending.dat}；没有任务时文件被删除。
 * 旧版单条格式（顶层直接是 {@code Blueprint}/{@code Anchor}/...）仍可读取。
 */
public final class BuildJournal {
    private static final String FILE = "voidprint_pending.dat";
    private static final String TAG_VERSION = "Version";
    private static final String TAG_JOBS = "Jobs";
    private static final int VERSION = 2;

    private static final String TAG_BLUEPRINT = "Blueprint";
    private static final String TAG_ANCHOR = "Anchor";
    private static final String TAG_ROTATION = "Rotation";
    private static final String TAG_OWNER = "Owner";
    private static final String TAG_OWNER_NAME = "OwnerName";
    private static final String TAG_STELE = "Stele";
    private static final String TAG_DIMENSION = "Dimension";

    public record Entry(String blueprintId, BlockPos anchor, int rotation,
                        UUID owner, String ownerName, BlockPos stele, String dimension) {
    }

    private BuildJournal() {
    }

    private static Path path(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE);
    }

    /** 读全部待续建任务；文件不存在或损坏时返回空表。 */
    public static List<Entry> loadAll(MinecraftServer server) {
        Path file = path(server);
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            if (root.contains(TAG_JOBS, Tag.TAG_LIST)) {
                ListTag jobs = root.getList(TAG_JOBS, Tag.TAG_COMPOUND);
                List<Entry> entries = new ArrayList<>(jobs.size());
                for (int i = 0; i < jobs.size(); i++) {
                    Entry entry = read(jobs.getCompound(i));
                    if (entry != null) {
                        entries.add(entry);
                    }
                }
                return entries;
            }
            Entry single = read(root);
            return single == null ? List.of() : List.of(single);
        } catch (IOException | RuntimeException ex) {
            Voidprint.LOGGER.warn("[journal] could not read {}: {}", file, ex.getMessage());
            return List.of();
        }
    }

    /** 新增或更新一条（按石碑位置 / 锚点去重）。 */
    public static void put(MinecraftServer server, Entry entry) {
        List<Entry> entries = new ArrayList<>(loadAll(server));
        entries.removeIf(existing -> sameKey(existing, entry));
        entries.add(entry);
        write(server, entries);
    }

    /** 删除一条（按石碑位置 / 锚点匹配）。 */
    public static void remove(MinecraftServer server, BlockPos stele, BlockPos anchor) {
        List<Entry> entries = new ArrayList<>(loadAll(server));
        boolean changed = entries.removeIf(existing ->
                (stele != null && stele.equals(existing.stele()))
                        || (stele == null && existing.stele() == null && anchor != null
                        && anchor.equals(existing.anchor())));
        if (changed) {
            write(server, entries);
        }
    }

    public static boolean hasPending(MinecraftServer server) {
        return !loadAll(server).isEmpty();
    }

    public static void clear(MinecraftServer server) {
        try {
            Files.deleteIfExists(path(server));
        } catch (IOException ex) {
            Voidprint.LOGGER.warn("[journal] could not delete pending builds: {}", ex.getMessage());
        }
    }

    private static boolean sameKey(Entry a, Entry b) {
        if (a.stele() != null || b.stele() != null) {
            return a.stele() != null && a.stele().equals(b.stele());
        }
        return a.anchor().equals(b.anchor()) && a.dimension().equals(b.dimension());
    }

    private static Entry read(CompoundTag tag) {
        String blueprintId = tag.getString(TAG_BLUEPRINT);
        if (blueprintId.isEmpty() || !tag.contains(TAG_ANCHOR)) {
            return null;
        }
        UUID owner = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : new UUID(0L, 0L);
        BlockPos stele = tag.contains(TAG_STELE) ? BlockPos.of(tag.getLong(TAG_STELE)) : null;
        String dimension = tag.contains(TAG_DIMENSION) ? tag.getString(TAG_DIMENSION) : "minecraft:overworld";
        return new Entry(blueprintId, BlockPos.of(tag.getLong(TAG_ANCHOR)), tag.getInt(TAG_ROTATION),
                owner, tag.getString(TAG_OWNER_NAME), stele, dimension);
    }

    private static CompoundTag write(Entry entry) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_BLUEPRINT, entry.blueprintId());
        tag.putLong(TAG_ANCHOR, entry.anchor().asLong());
        tag.putInt(TAG_ROTATION, entry.rotation());
        tag.putUUID(TAG_OWNER, entry.owner());
        tag.putString(TAG_OWNER_NAME, entry.ownerName());
        if (entry.stele() != null) {
            tag.putLong(TAG_STELE, entry.stele().asLong());
        }
        tag.putString(TAG_DIMENSION, entry.dimension());
        return tag;
    }

    private static void write(MinecraftServer server, List<Entry> entries) {
        if (entries.isEmpty()) {
            clear(server);
            return;
        }
        CompoundTag root = new CompoundTag();
        root.putInt(TAG_VERSION, VERSION);
        ListTag jobs = new ListTag();
        entries.forEach(entry -> jobs.add(write(entry)));
        root.put(TAG_JOBS, jobs);
        try {
            Path file = path(server);
            Files.createDirectories(file.getParent());
            NbtIo.writeCompressed(root, file);
        } catch (IOException ex) {
            Voidprint.LOGGER.warn("[journal] could not save pending builds: {}", ex.getMessage());
        }
    }
}

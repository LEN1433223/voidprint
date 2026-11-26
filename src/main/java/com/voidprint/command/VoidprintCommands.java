package com.voidprint.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.placement.PlacementJob;
import com.voidprint.placement.ChunkResync;
import com.voidprint.placement.PlacementManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.CommandSourceStack;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.Locale;

/** {@code /voidprint ...} 管理命令。 */
public final class VoidprintCommands {
    private VoidprintCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("voidprint")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("list").executes(context -> list(context.getSource())))
                .then(Commands.literal("place")
                        .then(Commands.argument("blueprint", StringArgumentType.word())
                                .executes(context -> place(context.getSource(),
                                        StringArgumentType.getString(context, "blueprint")))))
                .then(Commands.literal("cancel").executes(context -> cancel(context.getSource())))
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(Commands.literal("steles").executes(context -> steles(context.getSource())))
                .then(Commands.literal("audit").executes(context -> audit(context.getSource())))
                .then(Commands.literal("reload").executes(context -> reload(context.getSource())))
                .then(Commands.literal("resync")
                        .executes(context -> resync(context.getSource(), 8))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32))
                                .executes(context -> resync(context.getSource(),
                                        IntegerArgumentType.getInteger(context, "radius"))))));
    }

    /** 列出所有石碑：方块 id、光照、蓝图、状态/尺寸。 */
    /** 诊断：每个迁移命名空间的注册数 vs 材质表；每份蓝图里有多少方块状态没注册。 */
    private static int audit(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("Voidprint migration audit:").withStyle(ChatFormatting.AQUA), false);
        int problems = 0;
        for (com.voidprint.migrate.Migration.Spec spec : com.voidprint.migrate.MigrationCatalog.ALL) {
            int expected;
            try {
                expected = com.voidprint.migrate.MaterialCatalog.load(spec.tablePath()).size();
            } catch (RuntimeException ex) {
                source.sendSuccess(() -> Component.literal(" - " + spec.namespace() + "  TABLE MISSING: " + ex.getMessage())
                        .withStyle(ChatFormatting.RED), false);
                problems++;
                continue;
            }
            int registered = 0;
            for (net.minecraft.resources.ResourceLocation key : net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet()) {
                if (key.getNamespace().equals(spec.namespace())) {
                    registered++;
                }
            }
            int count = registered;
            String status = count == expected ? "OK" : (count == 0 ? "SKIPPED (original mod installed?)" : "PARTIAL");
            if (count != expected) {
                problems++;
            }
            ChatFormatting color = count == expected ? ChatFormatting.GRAY : ChatFormatting.YELLOW;
            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                    " - %-16s table=%-3d registered=%-3d %s", spec.namespace(), expected, count, status))
                    .withStyle(color), false);
        }
        for (String id : BlueprintLibrary.ids()) {
            Blueprint blueprint = BlueprintLibrary.get(id);
            if (blueprint == null) {
                source.sendSuccess(() -> Component.literal(" - blueprint " + id + " UNREADABLE")
                        .withStyle(ChatFormatting.RED), false);
                problems++;
                continue;
            }
            java.util.List<String> unresolved = new java.util.ArrayList<>();
            for (String stateKey : blueprint.palette()) {
                if (!com.voidprint.blueprint.StateMapper.blockExists(stateKey)) {
                    unresolved.add(stateKey);
                }
            }
            if (!unresolved.isEmpty()) {
                problems++;
                String sample = String.join(", ", unresolved.subList(0, Math.min(4, unresolved.size())));
                source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                        " - blueprint %-18s unresolved=%d/%d %s", id, unresolved.size(), blueprint.palette().size(), sample))
                        .withStyle(ChatFormatting.RED), false);
            } else {
                source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                        " - blueprint %-18s states=%-3d all registered", id, blueprint.palette().size()))
                        .withStyle(ChatFormatting.GRAY), false);
            }
        }
        final int total = problems;
        source.sendSuccess(() -> Component.literal(total == 0
                        ? "audit: everything OK"
                        : "audit: " + total + " problem(s) found")
                .withStyle(total == 0 ? ChatFormatting.GREEN : ChatFormatting.RED), false);
        return total;
    }

    private static int steles(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("Voidprint steles:").withStyle(ChatFormatting.AQUA), false);
        for (com.voidprint.stele.SteleSpec spec : com.voidprint.stele.SteleCatalog.SPECS) {
            Blueprint blueprint = BlueprintLibrary.get(spec.blueprintId());
            String status = blueprint == null
                    ? "MISSING"
                    : blueprint.sizeX() + "x" + blueprint.sizeY() + "x" + blueprint.sizeZ()
                    + "  " + blueprint.blockCount() + " blocks";
            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, " - %-18s light=%-2d %-18s %s",
                    spec.blockId(), spec.light(), spec.blueprintId(), status)).withStyle(ChatFormatting.GRAY), false);
        }
        return com.voidprint.stele.SteleCatalog.SPECS.size();
    }

    private static int list(CommandSourceStack source) {
        List<String> ids = BlueprintLibrary.ids();
        if (ids.isEmpty()) {
            source.sendFailure(Component.translatable("message.voidprint.no_blueprints"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Voidprint blueprints:").withStyle(ChatFormatting.AQUA), false);
        for (String id : ids) {
            Blueprint blueprint = BlueprintLibrary.get(id);
            if (blueprint == null) {
                source.sendSuccess(() -> Component.literal(" - " + id + " (unreadable)").withStyle(ChatFormatting.RED), false);
                continue;
            }
            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, " - %s  %s  %dx%dx%d  %d blocks  anchor(%d,0,%d)",
                            id, blueprint.displayName(), blueprint.sizeX(), blueprint.sizeY(), blueprint.sizeZ(),
                            blueprint.blockCount(), blueprint.anchorX(), blueprint.anchorZ()))
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return ids.size();
    }

    /** 手动整块重发：把玩家周围 radius 个区块重新发给客户端（不需要退出重进）。 */
    private static int resync(CommandSourceStack source, int radius) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
            source.sendFailure(Component.literal("This command needs a player"));
            return 0;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return 0;
        }
        int centerX = player.blockPosition().getX() >> 4;
        int centerZ = player.blockPosition().getZ() >> 4;
        Set<Long> chunks = new LinkedHashSet<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int x = centerX + dx;
                int z = centerZ + dz;
                if (level.getChunkSource().getChunkNow(x, z) != null) {
                    chunks.add(net.minecraft.world.level.ChunkPos.asLong(x, z));
                }
            }
        }
        ChunkResync.enqueue(level, chunks);
        source.sendSuccess(() -> Component.translatable("message.voidprint.resync", chunks.size()), false);
        return chunks.size();
    }

    private static int place(CommandSourceStack source, String blueprintId) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
            source.sendFailure(Component.literal("This command needs a player"));
            return 0;
        }
        Blueprint blueprint = BlueprintLibrary.get(blueprintId);
        if (blueprint == null) {
            source.sendFailure(Component.translatable("message.voidprint.unknown_blueprint", blueprintId));
            return 0;
        }
        BlockPos anchor = player.blockPosition().below().immutable();
        int rotation = BlueprintTransform.rotationFromYaw(player.getYRot());
        return PlacementManager.requestBatch(player, blueprint, anchor, rotation) ? 1 : 0;
    }

    private static int cancel(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            if (PlacementManager.cancel(player.getUUID())) {
                source.sendSuccess(() -> Component.translatable("message.voidprint.job_cancelled", "?"),
                        false);
                return 1;
            }
            source.sendFailure(Component.translatable("message.voidprint.no_job"));
            return 0;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
            PlacementManager.cancelAll();
            source.sendSuccess(() -> Component.literal("All placement jobs cancelled"), false);
            return 1;
        }
    }

    private static int status(CommandSourceStack source) {
        List<PlacementJob> jobs = PlacementManager.jobs();
        if (jobs.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("message.voidprint.no_job"), false);
            return 0;
        }
        for (PlacementJob job : jobs) {
            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "%s: %s",
                    job.ownerName(), job.progressText())), false);
        }
        return jobs.size();
    }

    private static int reload(CommandSourceStack source) {
        int resident = BlueprintLibrary.residentCount();
        int cached = BlueprintLibrary.cachedCount();
        BlueprintLibrary.clearCache();
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "Voidprint blueprint cache cleared (was %d/%d resident, soft references)", resident, cached)), false);
        return 1;
    }
}

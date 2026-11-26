package com.voidprint.client;

import com.voidprint.Voidprint;
import com.voidprint.registry.ModBlocks;
import com.voidprint.stele.RitualSteleBlock;
import com.voidprint.stele.RitualSteleBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 客户端自测钩子（普通游玩不会触发），由 {@code config/voidprint/uitest.txt} 打开：
 *
 * <ul>
 *   <li>{@code open=true}：在玩家正前方放一座石碑并打开面板，约 1 秒后截图；</li>
 *   <li>{@code preview=true}：放石碑 + 触发预览，在两个朝向下各截一张，用来确认
 *       包围盒固定在世界里、且落在石碑背面。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class UiTestHook {
    private static boolean checked;
    private static boolean enabled;
    private static boolean previewMode;
    private static boolean probeMode;
    private static boolean buildMode;
    private static boolean started;
    private static int ticks;
    private static BlockPos stelePos;

    private UiTestHook() {
    }

    public static void tick() {
        if (!checked) {
            checked = true;
            readFlags();
        }
        if (!enabled) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getSingleplayerServer() == null || minecraft.getOverlay() != null) {
            return;
        }
        if (!started) {
            started = true;
            placeStele(minecraft);
            return;
        }
        if (stelePos == null) {
            return;
        }
        ticks++;
        if (buildMode) {
            tickBuild(minecraft);
        } else if (probeMode) {
            tickProbe(minecraft);
        } else if (previewMode) {
            tickPreview(minecraft);
        } else {
            tickOpen(minecraft);
        }
    }

    private static void placeStele(Minecraft minecraft) {
        ServerLevel level = minecraft.getSingleplayerServer().overworld();
        BlockPos pos = minecraft.player.blockPosition().offset(0, 0, 3);
        // 正面朝北 = 朝向玩家（玩家在 z-3 一侧），建筑落在背面（+Z）
        level.setBlock(pos, ModBlocks.RITUAL_STELE.get().defaultBlockState()
                .setValue(RitualSteleBlock.FACING, Direction.NORTH), 3);
        stelePos = pos;
        minecraft.player.setYRot(0.0F);
        minecraft.player.setYHeadRot(0.0F);
        minecraft.player.setXRot(12.0F);
        Voidprint.LOGGER.info("UI test: stele placed at {}", pos);
    }

    private static void tickOpen(Minecraft minecraft) {
        if (ticks == 5) {
            minecraft.setScreen(new SteleScreen(stelePos));
            Voidprint.LOGGER.info("UI test: stele screen opened");
        } else if (ticks == 30) {
            grab(minecraft, "stele_ui.png");
        }
    }

    private static void tickPreview(Minecraft minecraft) {
        if (ticks == 5) {
            StelePreview.toggle(stelePos);
            Voidprint.LOGGER.info("UI test: preview toggled for {}", stelePos);
        } else if (ticks == 20) {
            grab(minecraft, "stele_preview_a.png");
        } else if (ticks == 45) {
            minecraft.player.setYRot(minecraft.player.getYRot() + 30.0F);
            minecraft.player.setYHeadRot(minecraft.player.getYRot());
            grab(minecraft, "stele_preview_b.png");
        }
    }

    /** 端到端：让服务端真的开始建造，建完后截图，用来检查客户端有没有"漏方块"。 */
    private static void tickBuild(Minecraft minecraft) {
        var server = minecraft.getSingleplayerServer();
        if (ticks == 5) {
            // 挪到一片空地，避免和已建好的宫殿重叠
            server.execute(() -> {
                var level = server.overworld();
                var sp = level.getServer().getPlayerList().getPlayer(minecraft.player.getUUID());
                if (sp == null) {
                    return;
                }
                sp.teleportTo(level, 2600.5D, 150.0D, 2600.5D, 0.0F, 10.0F);
                sp.getAbilities().mayfly = true;
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                Voidprint.LOGGER.info("UI test: player hovering at 2600/150/2600");
            });
        } else if (ticks == 20) {
            server.execute(() -> {
                var level = server.overworld();
                var sp = level.getServer().getPlayerList().getPlayer(minecraft.player.getUUID());
                if (sp == null) {
                    return;
                }
                BlockPos pos = sp.blockPosition().offset(0, 0, 3);
                level.setBlock(pos, ModBlocks.RITUAL_STELE.get().defaultBlockState()
                        .setValue(RitualSteleBlock.FACING, Direction.NORTH), 3);
                stelePos = pos;
                Voidprint.LOGGER.info("UI test: build-test stele at {}", pos);
            });
        } else if (ticks == 40) {
            server.execute(() -> {
                var level = server.overworld();
                var sp = level.getServer().getPlayerList().getPlayer(minecraft.player.getUUID());
                if (sp == null || stelePos == null) {
                    return;
                }
                var blueprint = com.voidprint.blueprint.BlueprintLibrary.get(RitualSteleBlockEntity.DEFAULT_BLUEPRINT);
                var facing = level.getBlockState(stelePos).getValue(RitualSteleBlock.FACING);
                var anchor = com.voidprint.stele.RitualSteleGeometry.anchor(stelePos, facing);
                boolean started = com.voidprint.placement.PlacementManager.requestBatch(sp, blueprint,
                        anchor, com.voidprint.stele.RitualSteleGeometry.rotationFor(facing));
                Voidprint.LOGGER.info("UI test: build started={} anchor={}", started, anchor);
            });
        } else if (ticks == 400) {
            grab(minecraft, "stele_built.png");
            Voidprint.LOGGER.info("UI test: jobs running {}, resync pending {}",
                    com.voidprint.placement.PlacementManager.jobs().size(),
                    com.voidprint.placement.ChunkResync.pending());
        } else if (ticks == 700) {
            grab(minecraft, "stele_built_final.png");
            Voidprint.LOGGER.info("UI test: final jobs {}, resync pending {}, sent {}",
                    com.voidprint.placement.PlacementManager.jobs().size(),
                    com.voidprint.placement.ChunkResync.pending(),
                    com.voidprint.placement.ChunkResync.sentChunks());
        }
    }

    /** 探针：把石碑方块本身框起来，验证线框确实贴在方块上（而不是跟着镜头）。 */
    private static void tickProbe(Minecraft minecraft) {
        if (ticks == 5) {
            net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(
                    stelePos.getX(), stelePos.getY(), stelePos.getZ(),
                    stelePos.getX() + 1, stelePos.getY() + 1, stelePos.getZ() + 1);
            StelePreview.toggleRaw(stelePos, box);
            Voidprint.LOGGER.info("UI test: probe box {} around stele", box);
        } else if (ticks == 20) {
            grab(minecraft, "stele_probe_a.png");
        } else if (ticks == 45) {
            minecraft.player.setYRot(minecraft.player.getYRot() + 30.0F);
            minecraft.player.setYHeadRot(minecraft.player.getYRot());
            grab(minecraft, "stele_probe_b.png");
        }
    }

    private static void grab(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(),
                message -> Voidprint.LOGGER.info("UI test screenshot {}: {}", name, message.getString()));
    }

    private static void readFlags() {
        Path path = FMLPaths.CONFIGDIR.get().resolve("voidprint").resolve("uitest.txt");
        if (!Files.isRegularFile(path)) {
            return;
        }
        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            previewMode = content.contains("preview=true");
            probeMode = content.contains("probe=true");
            buildMode = content.contains("build=true");
            enabled = previewMode || probeMode || buildMode || content.contains("open=true");
        } catch (IOException ex) {
            enabled = false;
        }
    }
}

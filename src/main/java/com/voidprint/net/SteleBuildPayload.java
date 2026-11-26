package com.voidprint.net;

import com.voidprint.Voidprint;
import com.voidprint.blueprint.Blueprint;
import com.voidprint.placement.PlacementManager;
import com.voidprint.stele.RitualSteleBlock;
import com.voidprint.stele.RitualSteleBlockEntity;
import com.voidprint.stele.RitualSteleGeometry;
import com.voidprint.stele.SteleRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：对某个石碑按一次「成型」。
 *
 * <p>面板只发位置；蓝图、朝向、落点全部由服务端按方块实体重新解析，客户端改包也放不出别的东西。
 * 任何拒绝都会回一条提示，不再静默丢弃。
 */
public record SteleBuildPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<SteleBuildPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Voidprint.MODID, "stele_build"));

    public static final StreamCodec<FriendlyByteBuf, SteleBuildPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, SteleBuildPayload::pos, SteleBuildPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SteleBuildPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.level() instanceof net.minecraft.server.level.ServerLevel level)) {
                return;
            }
            if (!level.isLoaded(payload.pos())) {
                player.displayClientMessage(Component.translatable("message.voidprint.chunk_not_loaded"), true);
                return;
            }
            if (!SteleRegistry.isStele(level.getBlockState(payload.pos()))) {
                player.displayClientMessage(Component.translatable("message.voidprint.not_a_stele"), true);
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof RitualSteleBlockEntity stele)) {
                player.displayClientMessage(Component.translatable("message.voidprint.not_a_stele"), true);
                return;
            }
            stele.refreshSize();
            Blueprint blueprint = stele.blueprint();
            if (blueprint == null) {
                player.displayClientMessage(
                        Component.translatable("message.voidprint.panel_missing_blueprint", stele.blueprintId()), true);
                return;
            }
            Direction facing = level.getBlockState(payload.pos()).getValue(RitualSteleBlock.FACING);
            BlockPos anchor = RitualSteleGeometry.anchor(payload.pos(), facing);
            PlacementManager.requestBatch(player, blueprint, anchor, RitualSteleGeometry.rotationFor(facing),
                    payload.pos());
        });
    }
}

package com.voidprint.stele;

import com.voidprint.Voidprint;
import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintHeader;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 仪式石碑的方块实体：记住绑定哪份蓝图、缓存尺寸（客户端预览要用）。
 *
 * <p>所有石碑共用这一个方块实体类型；默认蓝图来自方块自身的 {@link SteleSpec}。
 */
public class RitualSteleBlockEntity extends BlockEntity {
    /** 兜底蓝图（沉釜熬炼仪式群）；正常情况由方块规格给出。 */
    public static final String DEFAULT_BLUEPRINT = "aurora_sanctum";

    private static final String TAG_BLUEPRINT = "Blueprint";
    private static final String TAG_SIZE = "Size";
    private static final String TAG_VERSION = "Version";
    private static final int DATA_VERSION = 1;

    private String blueprintId = DEFAULT_BLUEPRINT;
    private int sizeX;
    private int sizeY;
    private int sizeZ;

    public RitualSteleBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.RITUAL_STELE_BE.get(), pos, state);
        if (state.getBlock() instanceof RitualSteleBlock stele) {
            this.blueprintId = stele.defaultBlueprint();
        }
    }

    public String blueprintId() {
        return blueprintId;
    }

    public void setBlueprintId(String id) {
        this.blueprintId = id;
        this.sizeX = 0;
        this.sizeY = 0;
        this.sizeZ = 0;
        setChanged();
        sync();
        refreshSize();
    }

    public int sizeX() {
        return sizeX;
    }

    public int sizeY() {
        return sizeY;
    }

    public int sizeZ() {
        return sizeZ;
    }

    /** 服务端：从蓝图库里读尺寸并同步给客户端（找不到时保持 0）。 */
    public void refreshSize() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        BlueprintHeader blueprint = BlueprintLibrary.header(blueprintId);
        if (blueprint == null) {
            Voidprint.LOGGER.warn("[stele] blueprint '{}' not found at {}", blueprintId, worldPosition);
            return;
        }
        if (blueprint.sizeX() != sizeX || blueprint.sizeY() != sizeY || blueprint.sizeZ() != sizeZ) {
            sizeX = blueprint.sizeX();
            sizeY = blueprint.sizeY();
            sizeZ = blueprint.sizeZ();
            setChanged();
            sync();
            Voidprint.LOGGER.info("[stele] blueprint {} size {}x{}x{} ({} blocks)",
                    blueprintId, sizeX, sizeY, sizeZ, blueprint.blockCount());
        }
    }

    @Nullable
    public Blueprint blueprint() {
        return BlueprintLibrary.get(blueprintId);
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString(TAG_BLUEPRINT, blueprintId);
        tag.putIntArray(TAG_SIZE, new int[]{sizeX, sizeY, sizeZ});
        tag.putInt(TAG_VERSION, DATA_VERSION);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 旧存档没有 Version，按 1 处理
        int version = tag.contains(TAG_VERSION) ? tag.getInt(TAG_VERSION) : 1;
        String fallback = getBlockState().getBlock() instanceof RitualSteleBlock stele
                ? stele.defaultBlueprint() : DEFAULT_BLUEPRINT;
        if (tag.contains(TAG_BLUEPRINT)) {
            String parsed = tag.getString(TAG_BLUEPRINT);
            if (!parsed.isEmpty()) {
                blueprintId = parsed;
            }
        }
        if (BlueprintLibrary.header(blueprintId) == null && !blueprintId.equals(fallback)) {
            Voidprint.LOGGER.warn("[stele] saved blueprint '{}' at {} is unknown (data version {}), falling back to '{}'",
                    blueprintId, worldPosition, version, fallback);
            blueprintId = fallback;
        }
        int[] size = tag.getIntArray(TAG_SIZE);
        if (size.length == 3) {
            sizeX = size[0];
            sizeY = size[1];
            sizeZ = size[2];
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

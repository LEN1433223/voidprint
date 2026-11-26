package com.voidprint.stele;

import com.mojang.serialization.MapCodec;
import com.voidprint.client.ClientScreens;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 仪式石碑：右击打开与虚空石碑同款的面板（预览 / 成型）。
 *
 * <p>石碑正面朝向玩家；建筑落在石碑背面（见 {@link RitualSteleGeometry}）。
 * 每座石碑的区别只有 {@link SteleSpec}（方块 id、默认蓝图、光照），行为完全共用。
 */
public class RitualSteleBlock extends BaseEntityBlock {
    public static final MapCodec<RitualSteleBlock> CODEC = simpleCodec(RitualSteleBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private final @Nullable SteleSpec spec;

    /** 供 {@link #CODEC} / 数据生成使用；运行时规格由注册时的 id 反查。 */
    public RitualSteleBlock(Properties properties) {
        this(properties, null);
    }

    public RitualSteleBlock(Properties properties, @Nullable SteleSpec spec) {
        super(properties);
        this.spec = spec;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** 这块石碑的规格；codec 构造出的实例会按注册 id 回查 {@link SteleCatalog}。 */
    @Nullable
    public SteleSpec spec() {
        if (spec != null) {
            return spec;
        }
        var key = BuiltInRegistries.BLOCK.getKey(this);
        return key == null ? null : SteleCatalog.byBlockId(key.getPath()).orElse(null);
    }

    /** 默认绑定的蓝图 id。 */
    public String defaultBlueprint() {
        SteleSpec resolved = spec();
        return resolved == null ? RitualSteleBlockEntity.DEFAULT_BLUEPRINT : resolved.blueprintId();
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    /** 放置时正面朝向玩家。 */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RitualSteleBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                              BlockHitResult hit) {
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof RitualSteleBlockEntity stele) {
                stele.refreshSize();
            }
            return InteractionResult.CONSUME;
        }
        ClientScreens.openStele(pos);
        return InteractionResult.SUCCESS;
    }

    /** 石碑被破坏：取消由它发起的建造（占位随之释放）。 */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            com.voidprint.placement.PlacementManager.cancelByStele(serverLevel, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}

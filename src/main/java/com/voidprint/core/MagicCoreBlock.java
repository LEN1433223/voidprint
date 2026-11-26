package com.voidprint.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 魔能核心方块：静态是带金环/星盘的发光立方体（贴图 12 帧动画 + 自发光 + 方块光），
 * 动态部分由 {@link #animateTick} 在每个客户端随机 tick 里补粒子与音效：
 *
 * <ul>
 *   <li><b>冠位核心</b>：向上升腾的末地烛光、环绕的电火花、偶尔的火焰与紫水晶清音；</li>
 *   <li><b>色位核心</b>：环绕飘浮的附魔符文、间歇的荧光点；</li>
 *   <li><b>典位核心</b>：缓慢上升的符文、底部的小火苗与偶尔的巫术烟。</li>
 * </ul>
 */
public class MagicCoreBlock extends Block {
    private final CoreTier tier;

    public MagicCoreBlock(Properties properties, CoreTier tier) {
        super(properties);
        this.tier = tier;
    }

    public CoreTier tier() {
        return tier;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!level.isClientSide) {
            return;
        }
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        switch (tier) {
            case CROWN -> {
                if (random.nextFloat() < 0.55F) {
                    level.addParticle(ParticleTypes.END_ROD,
                            x + offset(random, 0.42D), y + 0.15D + random.nextDouble() * 0.7D,
                            z + offset(random, 0.42D),
                            0.0D, 0.012D + random.nextDouble() * 0.02D, 0.0D);
                }
                if (random.nextFloat() < 0.30F) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            x + Math.cos(angle) * 0.52D, y + random.nextDouble() * 0.9D,
                            z + Math.sin(angle) * 0.52D,
                            -Math.cos(angle) * 0.02D, 0.01D, -Math.sin(angle) * 0.02D);
                }
                if (random.nextFloat() < 0.06F) {
                    level.addParticle(ParticleTypes.FLAME,
                            x + offset(random, 0.3D), y + 0.1D, z + offset(random, 0.3D),
                            0.0D, 0.02D, 0.0D);
                }
                if (random.nextFloat() < 0.008F) {
                    level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS,
                            0.28F, 1.8F, false);
                }
            }
            case CHROMA -> {
                if (random.nextFloat() < 0.45F) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    level.addParticle(ParticleTypes.ENCHANT,
                            x + Math.cos(angle) * 0.55D, y + random.nextDouble() * 0.9D,
                            z + Math.sin(angle) * 0.55D,
                            0.0D, 0.01D, 0.0D);
                }
                if (random.nextFloat() < 0.20F) {
                    level.addParticle(ParticleTypes.GLOW,
                            x + offset(random, 0.45D), y + random.nextDouble() * 0.8D,
                            z + offset(random, 0.45D),
                            0.0D, 0.008D, 0.0D);
                }
                if (random.nextFloat() < 0.004F) {
                    level.playLocalSound(pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS,
                            0.22F, 1.4F, false);
                }
            }
            case CODEX -> {
                if (random.nextFloat() < 0.32F) {
                    level.addParticle(ParticleTypes.ENCHANT,
                            x + offset(random, 0.5D), y + 0.2D + random.nextDouble() * 0.6D,
                            z + offset(random, 0.5D),
                            0.0D, 0.012D, 0.0D);
                }
                if (random.nextFloat() < 0.14F) {
                    level.addParticle(ParticleTypes.SMALL_FLAME,
                            x + offset(random, 0.3D), y + 0.05D, z + offset(random, 0.3D),
                            0.0D, 0.01D, 0.0D);
                }
                if (random.nextFloat() < 0.03F) {
                    level.addParticle(ParticleTypes.WITCH,
                            x + offset(random, 0.45D), y + 0.1D, z + offset(random, 0.45D),
                            0.0D, 0.02D, 0.0D);
                }
            }
            default -> {
            }
        }
    }

    private static double offset(RandomSource random, double spread) {
        return (random.nextDouble() - 0.5D) * spread * 2.0D;
    }
}

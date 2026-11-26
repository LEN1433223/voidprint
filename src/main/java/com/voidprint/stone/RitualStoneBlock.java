package com.voidprint.stone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 仪式之石方块：静态是带刻纹的发光石块（12 帧动画 + 自发光 + 方块光），
 * 动态部分是 {@link #animateTick} 里的专属粒子——七种石头各有各的"呼吸方式"。
 */
public class RitualStoneBlock extends Block {
    private final RitualStone stone;

    public RitualStoneBlock(Properties properties, RitualStone stone) {
        super(properties);
        this.stone = stone;
    }

    public RitualStone stone() {
        return stone;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!level.isClientSide) {
            return;
        }
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        switch (stone) {
            case REFINE -> {
                if (random.nextFloat() < 0.26F) {
                    level.addParticle(ParticleTypes.SMALL_FLAME,
                            x + offset(random, 0.34D), y + 0.1D + random.nextDouble() * 0.7D,
                            z + offset(random, 0.34D), 0.0D, 0.02D, 0.0D);
                }
                if (random.nextFloat() < 0.16F) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            x + Math.cos(angle) * 0.45D, y + random.nextDouble() * 0.9D,
                            z + Math.sin(angle) * 0.45D, 0.0D, 0.01D, 0.0D);
                }
            }
            case RECALL -> {
                if (random.nextFloat() < 0.24F) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    level.addParticle(ParticleTypes.ENCHANT,
                            x + Math.cos(angle) * 0.5D, y + random.nextDouble() * 0.9D,
                            z + Math.sin(angle) * 0.5D, 0.0D, 0.012D, 0.0D);
                }
                if (random.nextFloat() < 0.10F) {
                    level.addParticle(ParticleTypes.END_ROD,
                            x + offset(random, 0.3D), y + 0.2D, z + offset(random, 0.3D),
                            0.0D, 0.015D, 0.0D);
                }
            }
            case EPITAPH -> {
                if (random.nextFloat() < 0.18F) {
                    level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            x + offset(random, 0.32D), y + 0.05D + random.nextDouble() * 0.5D,
                            z + offset(random, 0.32D), 0.0D, 0.008D, 0.0D);
                }
                if (random.nextFloat() < 0.08F) {
                    level.addParticle(ParticleTypes.SMOKE,
                            x + offset(random, 0.28D), y + 0.7D, z + offset(random, 0.28D),
                            0.0D, 0.01D, 0.0D);
                }
            }
            case PYRE -> {
                if (random.nextFloat() < 0.34F) {
                    level.addParticle(ParticleTypes.FLAME,
                            x + offset(random, 0.36D), y + 0.15D + random.nextDouble() * 0.6D,
                            z + offset(random, 0.36D), 0.0D, 0.025D, 0.0D);
                }
                if (random.nextFloat() < 0.05F) {
                    level.addParticle(ParticleTypes.LAVA,
                            x + offset(random, 0.2D), y + 0.9D, z + offset(random, 0.2D),
                            0.0D, 0.0D, 0.0D);
                }
            }
            case ABSINTHE -> {
                if (random.nextFloat() < 0.20F) {
                    level.addParticle(ParticleTypes.WITCH,
                            x + offset(random, 0.4D), y + 0.1D + random.nextDouble() * 0.7D,
                            z + offset(random, 0.4D), 0.0D, 0.01D, 0.0D);
                }
                if (random.nextFloat() < 0.10F) {
                    level.addParticle(ParticleTypes.GLOW,
                            x + offset(random, 0.32D), y + random.nextDouble() * 0.8D,
                            z + offset(random, 0.32D), 0.0D, 0.006D, 0.0D);
                }
            }
            case WARD -> {
                if (random.nextFloat() < 0.30F) {
                    level.addParticle(ParticleTypes.END_ROD,
                            x + offset(random, 0.36D), y + 0.2D + random.nextDouble() * 0.6D,
                            z + offset(random, 0.36D), 0.0D, 0.014D, 0.0D);
                }
                if (random.nextFloat() < 0.12F) {
                    level.addParticle(ParticleTypes.FLAME,
                            x + offset(random, 0.22D), y + 0.85D, z + offset(random, 0.22D),
                            0.0D, 0.01D, 0.0D);
                }
            }
            case CURSE -> {
                if (random.nextFloat() < 0.22F) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    level.addParticle(ParticleTypes.ENCHANT,
                            x + Math.cos(angle) * 0.46D, y + random.nextDouble() * 0.9D,
                            z + Math.sin(angle) * 0.46D, 0.0D, 0.01D, 0.0D);
                }
                if (random.nextFloat() < 0.12F) {
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            x + offset(random, 0.3D), y + 0.2D + random.nextDouble() * 0.6D,
                            z + offset(random, 0.3D), 0.0D, 0.012D, 0.0D);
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

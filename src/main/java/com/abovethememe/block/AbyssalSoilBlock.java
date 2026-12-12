package com.abovethememe.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * Condensed black mud of 5 dissolved OOB-Impostors.
 * Exhibits slow creeping dark particles when placed prior to containment sealing.
 */
public class AbyssalSoilBlock extends Block {

    public AbyssalSoilBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .strength(0.75f, 3.0f)
                .sound(SoundType.MUD));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) == 0) {
            double px = pos.getX() + 0.15 + random.nextDouble() * 0.7;
            double py = pos.getY() + 0.98 + random.nextDouble() * 0.12;
            double pz = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
            level.addParticle(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                    px, py, pz,
                    0.0, 0.02, 0.0);
        }
        if (random.nextInt(5) == 0) {
            double px = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.7;
            double py = pos.getY() + 1.05;
            double pz = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.7;
            level.addParticle(ParticleTypes.SCULK_SOUL, px, py, pz, 0.0, 0.025, 0.0);
        }
    }
}

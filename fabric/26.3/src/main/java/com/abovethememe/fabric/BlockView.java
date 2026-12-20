package com.abovethememe.fabric;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Resolve positional overrides at the caller. 26.3 caches occlusion on shared block states. */
public final class BlockView {
    private BlockView() {}
    public static final int CLEAR=-1, NORMAL=0, OPAQUE=1;
    private static final int FLOW=BlockMechanicManager.GRAFT_TRANSPARENT |
        BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA;

    public static int opacity(BlockGetter world,BlockPos pos) {
        int cut=BlockMechanicManager.getMask(world,pos), graft=BlockMechanicManager.getGraftMask(world,pos);
        if ((cut&BlockMechanicManager.BLOCK_OPACITY)!=0 || (graft&FLOW)!=0) return CLEAR;
        if ((cut&BlockMechanicManager.BLOCK_TRANSPARENCY)!=0 || (graft&BlockMechanicManager.GRAFT_OPAQUE)!=0) return OPAQUE;
        return NORMAL;
    }

    // This view exists only for light propagation. It never changes the block in the world.
    public static BlockState light(BlockGetter world,BlockPos pos,BlockState state) {
        if (state.isAir()) return state;
        return switch (opacity(world,pos)) {
            case CLEAR -> state.getLightEmission()==0 ? Blocks.AIR.defaultBlockState()
                : Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL,state.getLightEmission());
            case OPAQUE -> state.getLightDampening()==15 ? state : Blocks.STONE.defaultBlockState();
            default -> state;
        };
    }
}

package com.abovethememe.photo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.*;

/** Palette slots are local to a photograph. The actual material never enters the global registry. */
public final class FilmBlock extends Block {
    static final IntegerProperty SLOT=IntegerProperty.create("slot",0,127);
    static final IntegerProperty SHAPE=IntegerProperty.create("shape",0,3);
    private static final VoxelShape LOWER=box(0,0,0,16,8,16), UPPER=box(0,8,0,16,16,16);

    public FilmBlock() { super(Properties.of().strength(1).noOcclusion()); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> states) {
        states.add(SLOT,SHAPE);
    }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
    @Override public VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return switch (state.getValue(SHAPE)) {
            case 2 -> LOWER;
            case 3 -> UPPER;
            default -> Shapes.block();
        };
    }
    @Override public VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return state.getValue(SHAPE)==0?Shapes.empty():getShape(state,level,pos,ctx);
    }
}

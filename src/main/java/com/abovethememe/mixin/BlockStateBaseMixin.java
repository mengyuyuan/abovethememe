package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.PistonTransit;

import com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager;
import com.abovethememe.core.conceptknife.PistonParts;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {

    private static final VoxelShape SEVERED_FLUID_WALK_SHAPE = Shapes.box(0.0, 0.0, 0.0, 1.0, 0.875, 1.0);
    private static final VoxelShape[] FLUID_SHAPES = new VoxelShape[9];

    static {
        for (int lvl = 0; lvl <= 8; lvl++) {
            double h = lvl == 0 ? 1.0 : Mth.clamp(0.06 + lvl * 0.1025, 0.14, 0.88);
            FLUID_SHAPES[lvl] = Shapes.box(0.0, 0.0, 0.0, 1.0, h, 1.0);
        }
    }

    @Inject(method="onRemove",at=@At("HEAD"))
    private void above$removePistonParts(Level level,BlockPos pos,BlockState next,boolean moving,CallbackInfo ci) {
        BlockState state=(BlockState)(Object)this;
        if (level instanceof ServerLevel server && server.getServer().isSameThread()
                && ((moving && PistonTransit.clearing(server,pos))
                || (state.is(net.minecraft.world.level.block.Blocks.MOVING_PISTON) && PistonTransit.landing(server,pos,next)))) return;
        if (level instanceof ServerLevel sl) com.abovethememe.core.conceptknife.ActionSites.transition(sl,pos,state,next);
        if (level instanceof ServerLevel server && state.getBlock()!=next.getBlock()) {
            com.abovethememe.core.conceptknife.MiningException.removed(server,pos,state);
            PistonParts.removed(server,pos,state,next);
        }
    }

    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$severCollision2Arg(BlockGetter level, BlockPos pos,
                                                 CallbackInfoReturnable<VoxelShape> cir) {
        int mask = BlockMechanicManager.getMask(level, pos);
        int gMask = BlockMechanicManager.getGraftMask(level, pos);
        if ((mask & BlockMechanicManager.BLOCK_NO_COLLISION) != 0
                || (gMask & BlockMechanicManager.GRAFT_SOLID_COLLISION) != 0) {
            cir.setReturnValue(Shapes.block());
            return;
        }
        if ((mask & BlockMechanicManager.BLOCK_COLLISION) != 0
                || (gMask & BlockMechanicManager.GRAFT_NO_COLLISION) != 0) {
            cir.setReturnValue(Shapes.empty());
        }
    }

    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$severCollision(BlockGetter level, BlockPos pos, CollisionContext context,
                                             CallbackInfoReturnable<VoxelShape> cir) {
        int mask = BlockMechanicManager.getMask(level, pos);
        int gMask = BlockMechanicManager.getGraftMask(level, pos);
        if ((mask & BlockMechanicManager.BLOCK_NO_COLLISION) != 0
                || (gMask & BlockMechanicManager.GRAFT_SOLID_COLLISION) != 0) {
            cir.setReturnValue(Shapes.block());
            return;
        }
        if ((mask & BlockMechanicManager.BLOCK_COLLISION) != 0
                || (gMask & BlockMechanicManager.GRAFT_NO_COLLISION) != 0) {
            cir.setReturnValue(Shapes.empty());
            return;
        }
        if ((mask & BlockMechanicManager.BLOCK_FLUID) != 0
                && !((BlockBehaviour.BlockStateBase) (Object) this).getFluidState().isEmpty()
                && context instanceof EntityCollisionContext ecc
                && ecc.getEntity() != null
                && !ecc.getEntity().isShiftKeyDown()
                && ecc.getEntity().getY() >= pos.getY() + 0.72) {
            cir.setReturnValue(SEVERED_FLUID_WALK_SHAPE);
        }
    }

    @Inject(method = "getDestroySpeed(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$severHardness(BlockGetter level, BlockPos pos,
                                            CallbackInfoReturnable<Float> cir) {
        if (AuthorBlockAnnotationManager.isIndestructible(level, pos)) {
            cir.setReturnValue(-1.0f);
            return;
        }
        if (BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_HARDNESS)) {
            cir.setReturnValue(BlockMechanicManager.getGraftedHardness(level, pos));
            return;
        }
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_HARDNESS)) {
            cir.setReturnValue(0.2f);
        }
    }

    @Inject(method = "getSignal(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)I",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$severSignal(BlockGetter level, BlockPos pos, Direction direction,
                                          CallbackInfoReturnable<Integer> cir) {
        if (BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_REDSTONE)) {
            cir.setReturnValue(15);
            return;
        }
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_SPECIAL)) {
            // Cancel the original signal only. A HEAD cancellation skips the normal overlay at RETURN.
            cir.setReturnValue(GraftedRedstone.signal(level, pos, direction, false, 0));
            return;
        }
        if (BlockMechanicManager.isDynamicRedstonePos(level, pos)) {
            cir.setReturnValue(15);
        }
    }

    @Inject(method = "getDirectSignal(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)I",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$severOrEmitDirectSignal(BlockGetter level, BlockPos pos, Direction direction,
                                                      CallbackInfoReturnable<Integer> cir) {
        if (BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_REDSTONE)) {
            cir.setReturnValue(15);
            return;
        }
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_SPECIAL)) {
            cir.setReturnValue(GraftedRedstone.signal(level, pos, direction, true, 0));
            return;
        }
        if (BlockMechanicManager.isDynamicRedstonePos(level, pos)) {
            cir.setReturnValue(15);
        }
    }

    @Inject(method = "isSolidRender(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$flowingNotSolidRender(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_OPACITY)
                || BlockMechanicManager.hasGraftFlag(level, pos,
                BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA | BlockMechanicManager.GRAFT_TRANSPARENT)) {
            cir.setReturnValue(false);
        } else if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_TRANSPARENCY)
                || BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_OPAQUE)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getOcclusionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$flowingEmptyOcclusion(BlockGetter level, BlockPos pos, CallbackInfoReturnable<VoxelShape> cir) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_OPACITY)
                || BlockMechanicManager.hasGraftFlag(level, pos,
                BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA | BlockMechanicManager.GRAFT_TRANSPARENT)) {
            cir.setReturnValue(Shapes.empty());
        } else if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_TRANSPARENCY)
                || BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_OPAQUE)) {
            cir.setReturnValue(Shapes.block());
        }
    }

    @Inject(method = "getFaceOcclusionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$flowingEmptyFaceOcclusion(BlockGetter level, BlockPos pos, Direction direction,
                                                        CallbackInfoReturnable<VoxelShape> cir) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_OPACITY)
                || BlockMechanicManager.hasGraftFlag(level, pos,
                BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA | BlockMechanicManager.GRAFT_TRANSPARENT)) {
            cir.setReturnValue(Shapes.empty());
        } else if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_TRANSPARENCY)
                || BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_OPAQUE)) {
            cir.setReturnValue(Shapes.block());
        }
    }

    @Inject(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$flowingSlopedShape2(BlockGetter level, BlockPos pos, CallbackInfoReturnable<VoxelShape> cir) {
        var ge = BlockMechanicManager.getGraft(level, pos);
        if (ge != null && (ge.graftMask() & (BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) != 0) {
            if (BlockMechanicManager.hasGraftFlag(level, pos.above(), BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) {
                cir.setReturnValue(Shapes.block());
            } else {
                int lvl = Mth.clamp(ge.flowLevel() > 0 ? ge.flowLevel() : 8, 1, 8);
                cir.setReturnValue(FLUID_SHAPES[lvl]);
            }
        }
    }

    @Inject(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$flowingSlopedShape3(BlockGetter level, BlockPos pos, CollisionContext context,
                                                  CallbackInfoReturnable<VoxelShape> cir) {
        var ge = BlockMechanicManager.getGraft(level, pos);
        if (ge != null && (ge.graftMask() & (BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) != 0) {
            if (BlockMechanicManager.hasGraftFlag(level, pos.above(), BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) {
                cir.setReturnValue(Shapes.block());
            } else {
                int lvl = Mth.clamp(ge.flowLevel() > 0 ? ge.flowLevel() : 8, 1, 8);
                cir.setReturnValue(FLUID_SHAPES[lvl]);
            }
        }
    }

    @Inject(method = "getLightBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)I",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$flowingZeroLightBlock(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_OPACITY)
                || BlockMechanicManager.hasGraftFlag(level, pos,
                BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA | BlockMechanicManager.GRAFT_TRANSPARENT)) {
            cir.setReturnValue(0);
        } else if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_TRANSPARENCY)
                || BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_OPAQUE)) {
            cir.setReturnValue(15);
        }
    }

    @Inject(method = "propagatesSkylightDown(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$flowingSkylightDown(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_OPACITY)
                || BlockMechanicManager.hasGraftFlag(level, pos,
                BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA | BlockMechanicManager.GRAFT_TRANSPARENT)) {
            cir.setReturnValue(true);
        } else if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_TRANSPARENCY)
                || BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_OPAQUE)) {
            cir.setReturnValue(false);
        }
    }
}

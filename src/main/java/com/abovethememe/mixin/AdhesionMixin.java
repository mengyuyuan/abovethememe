package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.Adhesion;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Keep pushability, destruction and the push list on the actual host blocks. */
@Mixin(PistonStructureResolver.class)
public abstract class AdhesionMixin implements Adhesion.Resolved {
    @Shadow @Final private Level level;
    @Shadow @Final private BlockPos pistonPos;
    @Unique private Adhesion.Stroke above$stroke;

    @Override public Adhesion.Stroke above$adhesion() { return above$stroke; }

    @Inject(method="resolve",at=@At("HEAD"))
    private void above$start(CallbackInfoReturnable<Boolean> cir) {
        above$stroke=new Adhesion.Stroke();
    }

    // Each recursive line has its own cursor. Two neighbours can share the exact same
    // BlockState instance while only one carries a graft, so identity cannot locate them.
    @WrapOperation(method={"resolve","addBlockLine"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState above$remember(Level world,BlockPos pos,Operation<BlockState> read,
                                      @Share("previous") LocalRef<BlockPos> previous,
                                      @Share("current") LocalRef<BlockPos> current) {
        previous.set(current.get());
        current.set(pos);
        return read.call(world,pos);
    }

    @WrapOperation(method={"resolve","addBlockLine"},at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/level/block/state/BlockState;isStickyBlock()Z"))
    private boolean above$sticky(BlockState state,Operation<Boolean> test,
                                 @Share("current") LocalRef<BlockPos> current) {
        return test.call(above$stroke.read(level,pistonPos,current.get(),state));
    }

    // Both loaders ask the previous block about the next block, then the reverse.
    @WrapOperation(method="addBlockLine",at=@At(value="INVOKE",ordinal=0,remap=false,
            target="Lnet/minecraft/world/level/block/state/BlockState;canStickTo(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean above$forward(BlockState a,BlockState b,Operation<Boolean> test,
                                  @Share("previous") LocalRef<BlockPos> previous,
                                  @Share("current") LocalRef<BlockPos> current) {
        return test.call(above$stroke.read(level,pistonPos,previous.get(),a),above$stroke.read(level,pistonPos,current.get(),b));
    }

    @WrapOperation(method="addBlockLine",at=@At(value="INVOKE",ordinal=1,remap=false,
            target="Lnet/minecraft/world/level/block/state/BlockState;canStickTo(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean above$backward(BlockState b,BlockState a,Operation<Boolean> test,
                                   @Share("previous") LocalRef<BlockPos> previous,
                                   @Share("current") LocalRef<BlockPos> current) {
        return test.call(above$stroke.read(level,pistonPos,current.get(),b),above$stroke.read(level,pistonPos,previous.get(),a));
    }

    // In the side-branch loop both reads feed only the two canStickTo calls. The
    // subsequent addBlockLine re-reads the actual neighbour for its movement checks.
    @WrapOperation(method="addBranchingBlocks",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState above$side(Level world,BlockPos pos,Operation<BlockState> read) {
        return above$stroke.read(world,pistonPos,pos,read.call(world,pos));
    }
}

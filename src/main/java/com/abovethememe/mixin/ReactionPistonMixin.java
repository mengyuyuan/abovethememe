package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.Adhesion;
import com.abovethememe.core.conceptknife.PistonTransit;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import com.abovethememe.core.conceptknife.PistonMotion;
import com.abovethememe.core.conceptknife.PistonParts;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import com.abovethememe.block.MinedEntityBlock;
import com.abovethememe.core.conceptknife.MovingBody;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonBaseBlock.class)
public abstract class ReactionPistonMixin {
    @WrapOperation(method="moveBlocks",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"))
    private boolean above$prepare(PistonStructureResolver resolver,Operation<Boolean> vanilla,
                                  Level world,BlockPos base,Direction dir,boolean extending,
                                  @Share("cargo") LocalRef<PistonTransit> cargo) {
        if (!vanilla.call(resolver)) return false;
        if (!(world instanceof ServerLevel level)) return true;
        var stroke=PistonTransit.prepare(level,resolver,extending ? dir : dir.getOpposite());
        if (stroke!=null && resolver instanceof Adhesion.Resolved resolved && resolved.above$adhesion()!=null)
            resolved.above$adhesion().send(level,base);
        cargo.set(stroke);
        return stroke!=null;
    }

    @WrapOperation(method="moveBlocks",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;setBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
    private void above$transfer(Level level,BlockEntity entity,Operation<Void> vanilla,
                                @Share("cargo") LocalRef<PistonTransit> cargo) {
        vanilla.call(level,entity);
        if (cargo.get()!=null && entity instanceof PistonMovingBlockEntity piston && !piston.isSourcePiston()
                && level.getBlockEntity(piston.getBlockPos())==piston) cargo.get().move(piston.getBlockPos());
    }

    // Carry the chosen mechanics through vanilla's block event so remote
    // players run the same movement and sound branch as the server.
    @WrapOperation(method="checkIfExtend", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;blockEvent(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;II)V"))
    private void above$parts(Level level,BlockPos pos,Block block,int action,int data,Operation<Void> nativeCall) {
        int packed=PistonParts.eventData(level,pos,data);
        if (!com.abovethememe.core.conceptknife.CircuitParts.defer(level,pos,block,action,packed))
            nativeCall.call(level,pos,block,action,packed);
    }

    // The first isSticky read controls the visual type of the retracted
    // base. Only the second read governs the attempt to pull a block.
    @ModifyExpressionValue(method="triggerEvent", at=@At(value="FIELD",
            target="Lnet/minecraft/world/level/block/piston/PistonBaseBlock;isSticky:Z",ordinal=1))
    private boolean above$pull(boolean sticky,BlockState state,Level world,BlockPos base,int action,int data) {
        return PistonParts.pull(sticky,data);
    }

    @Inject(method="triggerEvent",at=@At("HEAD"),cancellable=true)
    private void above$emptyOnly(BlockState state,Level world,BlockPos base,int action,int data,
                                 CallbackInfoReturnable<Boolean> cir) {
        if (action==PistonBaseBlock.TRIGGER_EXTEND && (data&PistonParts.NO_PUSH)!=0
                && !world.isEmptyBlock(base.relative(state.getValue(PistonBaseBlock.FACING))))
            cir.setReturnValue(false);
    }

    @WrapOperation(method="triggerEvent",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
    private void above$stroke(Level level,Player player,BlockPos pos,SoundEvent sound,SoundSource src,
                              float volume,float pitch,Operation<Void> nativeCall,
                              BlockState state,Level world,BlockPos base,int action,int data) {
        if ((data&PistonParts.CHANGE_SOUND)==0) nativeCall.call(level,player,pos,sound,src,volume,pitch);
    }

    // An ordinary resolver rejects block entities before Forge fires its piston pre-event.
    // Only queue an event here. No world edits until vanilla rechecked power and Forge accepted it.
    @Inject(method = "checkIfExtend", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"), cancellable = true)
    private void abovethememe$queueBody(Level world, BlockPos base, BlockState state, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;
        Direction dir = state.getValue(PistonBaseBlock.FACING);
        BlockPos front = base.relative(dir);
        if (level.getBlockState(front).getBlock() instanceof MinedEntityBlock && MovingBody.canPush(level, front, dir)) {
            level.blockEvent(base, state.getBlock(), PistonBaseBlock.TRIGGER_EXTEND, PistonParts.eventData(world,base,dir.get3DDataValue()));
            ci.cancel();
        }
    }

    @Inject(method = "moveBlocks", at = @At("HEAD"), cancellable = true)
    private void abovethememe$pushBody(Level world, BlockPos base, Direction dir, boolean extending,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (extending && world instanceof ServerLevel level) {
            BlockPos front = base.relative(dir);
            if (level.getBlockState(front).getBlock() instanceof MinedEntityBlock
                    && !MovingBody.move(level, front, dir, true)) cir.setReturnValue(false);
        }
    }

    @Inject(method = "triggerEvent", at = @At("RETURN"))
    private void abovethememe$pullBody(BlockState state, Level world, BlockPos base, int action, int data,
                                       CallbackInfoReturnable<Boolean> cir) {
        Adhesion.end(world,base);
        if (cir.getReturnValue() && world.isClientSide)
            PistonMotion.stroke(world,base,state.getValue(PistonBaseBlock.FACING),action,data);
        if (world instanceof ServerLevel level && action == PistonBaseBlock.TRIGGER_CONTRACT
                && PistonParts.pull(state.is(Blocks.STICKY_PISTON),data) && cir.getReturnValue()) {
            Direction dir = state.getValue(PistonBaseBlock.FACING);
            BlockPos from = base.relative(dir, 2);
            if (level.getBlockState(from).getBlock() instanceof MinedEntityBlock)
                MovingBody.move(level, from, dir.getOpposite(), true);
        }
    }
}

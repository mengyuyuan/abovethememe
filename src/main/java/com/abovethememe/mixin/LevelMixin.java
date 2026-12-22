package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.PistonTransit;

import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.HitEffects;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import com.abovethememe.core.conceptknife.VirtualMachineScope;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at=@At("HEAD"),cancellable=true)
    private void above$keepReliefVisual(BlockPos pos,BlockState state,int flags,int recursion,CallbackInfoReturnable<Boolean> result) {
        if ((Object)this instanceof ServerLevel sl && sl.dimension()==com.abovethememe.photo.Photos.STUDIO &&
                com.abovethememe.photo.FrameHistory.outsidePrint(sl,pos)) result.setReturnValue(false);
    }

    @Inject(method="blockEntityChanged",at=@At("HEAD"))
    private void above$photoInventory(BlockPos pos,CallbackInfo ci) {
        if ((Object)this instanceof ServerLevel sl) com.abovethememe.photo.FrameHistory.inventory(sl,pos);
    }


    // Observe the returned candidates without changing selection or retaining
    // an entity list beyond the native hit callback.
    @ModifyReturnValue(method="getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",at=@At("RETURN"))
    private List<?> above$typedSweep(List<?> found,EntityTypeTest<?,?> type,AABB area,Predicate<?> filter) {
        if (!found.isEmpty() && (Object)this instanceof ServerLevel) HitEffects.query(area,found);
        return found;
    }

    @ModifyReturnValue(method="getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",at=@At("RETURN"))
    private List<?> above$sweep(List<?> found,Entity except,AABB area,Predicate<?> filter) {
        if (!found.isEmpty() && (Object)this instanceof ServerLevel) HitEffects.query(area,found);
        return found;
    }

    // Level.addParticle is empty on dedicated servers. Relay the donor's
    // directed particles only while its melee callback is actually running.
    @Inject(method="addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",at=@At("HEAD"))
    private void above$hitLocalParticle(net.minecraft.core.particles.ParticleOptions options,
            double x,double y,double z,double dx,double dy,double dz,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!((Object)this instanceof ServerLevel level)) return;
        var media=com.abovethememe.core.conceptknife.HitEffects.media();
        if (media!=null && media.level()==level)
            media.relay(options,x,y,z,dx,dy,dz);
    }

    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void abovethememe$machineState(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        if ((Object)this instanceof ServerLevel level) {
            BlockState view = VirtualMachineScope.state(level,pos);
            if (view != null) cir.setReturnValue(view);
        }
    }

    @Inject(method = "getBlockEntity", at = @At("HEAD"), cancellable = true)
    private void abovethememe$machineEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if ((Object)this instanceof ServerLevel level && VirtualMachineScope.override(level,pos))
            cir.setReturnValue(BlockUiGraftManager.getTickingPortableBe());
    }

    @Inject(method = "removeBlockEntity", at = @At("HEAD"), cancellable = true)
    private void abovethememe$keepRealEntity(BlockPos pos, CallbackInfo ci) {
        if ((Object)this instanceof ServerLevel level && VirtualMachineScope.override(level,pos)) ci.cancel();
    }

    @Inject(method = "setBlockEntity", at = @At("RETURN"))
    private void above$movingSurface(BlockEntity entity,CallbackInfo ci) {
        if (entity instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity piston
                && (Object)this instanceof ServerLevel level && level.getServer().isSameThread()
                && level.getBlockEntity(entity.getBlockPos())==entity)
            com.abovethememe.core.conceptknife.BlockSurfaces.moving(level,piston);
    }

    @Inject(method = "setBlockEntity", at = @At("HEAD"), cancellable = true)
    private void abovethememe$keepExistingEntity(BlockEntity be, CallbackInfo ci) {
        if ((Object)this instanceof ServerLevel level && VirtualMachineScope.override(level,be.getBlockPos())) ci.cancel();
    }

    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$preventFlowCloneDestroyDrops(BlockPos pos, boolean dropBlock, @Nullable Entity entity,
                                                           int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof ServerLevel level && VirtualMachineScope.override(level,pos)) {
            cir.setReturnValue(false);
            return;
        }
        if ((Object) this instanceof ServerLevel sl
                && com.abovethememe.core.conceptknife.BlockMechanicManager.hasFlag(sl, pos,
                com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW_CLONE)) {
            com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(sl, pos);
            sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getBlockEntity", at = @At("RETURN"), cancellable = true)
    private void abovethememe$resolveVirtualBlockEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if (cir.getReturnValue() == null) {
            if ((Object)this instanceof ServerLevel level && VirtualMachineScope.override(level,pos)) return;
            if (BlockUiGraftManager.hasAnyVirtualBe()) {
                Level self = (Level) (Object) this;
                if (self instanceof ServerLevel sl && !sl.getServer().isSameThread()) {
                    return;
                }
                BlockEntity vbe = BlockUiGraftManager.getVirtualBlockEntity(self, pos);
                if (vbe != null) {
                    cir.setReturnValue(vbe);
                }
            }
        }
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$guardVirtualTickSetBlock(BlockPos pos, BlockState newState, int flags, int recursionLeft,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof ServerLevel sl && VirtualMachineScope.override(sl,pos)) {
            cir.setReturnValue(VirtualMachineScope.setState(sl,pos,newState));
        }
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("RETURN"))
    private void abovethememe$clearReplacedAbilities(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerLevel level && cir.getReturnValueZ() && level.getServer().isSameThread()) {
            if (VirtualMachineScope.override(level,pos)
                    || com.abovethememe.core.conceptknife.BlockPlacement.defer(level,pos)) return;
            if ((flags & net.minecraft.world.level.block.Block.UPDATE_MOVE_BY_PISTON)!=0 && PistonTransit.clearing(level,pos)) return;
            com.abovethememe.core.authorbrush.BlastHistory.changed(level,pos,state);
            PistonTransit.arrived(level,pos,state);
            com.abovethememe.core.conceptknife.BlockSkillGrafts.replaced(level, pos, state);
            BlockUiGraftManager.replaced(level,pos,state);
        }
    }
}

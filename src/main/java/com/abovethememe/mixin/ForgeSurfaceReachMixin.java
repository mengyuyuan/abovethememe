package com.abovethememe.mixin;

import com.abovethememe.core.dayun.SurfaceSpace;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge 1.20.1 checks the entity itself instead of the box read by vanilla. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ForgeSurfaceReachMixin {
    @WrapOperation(method="handleInteract", at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/server/level/ServerPlayer;canReachRaw(Lnet/minecraft/world/entity/Entity;D)Z"))
    private boolean above$surfaceReach(ServerPlayer player, Entity target, double padding, Operation<Boolean> vanilla) {
        if (vanilla.call(player,target,padding)) return true;
        var box=target.getBoundingBox();
        var projected=SurfaceSpace.reachBox(player,target,box);
        double reach=player.getEntityReach();
        return projected!=box && projected.distanceToSqr(player.getEyePosition())<=reach*reach;
    }
}

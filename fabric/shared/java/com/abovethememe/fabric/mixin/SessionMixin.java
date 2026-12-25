package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import com.mojang.datafixers.util.Either;

@Mixin(ServerPlayer.class)
abstract class SessionMixin {
    @Inject(method="initMenu",at=@At("RETURN"))
    private void oob$open(AbstractContainerMenu menu,CallbackInfo ci) {
        var player=(ServerPlayer)(Object)this;
        if(menu!=player.inventoryMenu) Platform.EVENT_BUS.post(new PlayerContainerEvent.Open(player,menu));
    }

    // Match Forge: close listeners flush portable state after removed(), before the menu is replaced.
    @Inject(method="doCloseContainer",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/inventory/AbstractContainerMenu;removed(Lnet/minecraft/world/entity/player/Player;)V",
            shift=At.Shift.AFTER))
    private void oob$closed(CallbackInfo ci) {
        var player=(ServerPlayer)(Object)this;
        if(player.containerMenu!=player.inventoryMenu) Platform.EVENT_BUS.post(new PlayerContainerEvent.Close(player,player.containerMenu));
    }

    @Inject(method="setRespawnPosition",at=@At("HEAD"),cancellable=true)
    private void oob$bed(ResourceKey<Level> dimension,BlockPos pos,float yaw,boolean force,boolean notify,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new PlayerSetSpawnEvent((ServerPlayer)(Object)this,pos))) ci.cancel();
    }

    @Inject(method="startSleepInBed",at=@At("HEAD"),cancellable=true)
    private void oob$sleep(BlockPos pos,CallbackInfoReturnable<Either<Player.BedSleepingProblem,Unit>> cir) {
        var event=Platform.EVENT_BUS.fire(new PlayerSleepInBedEvent((ServerPlayer)(Object)this));
        if(event.getProblem()!=null) cir.setReturnValue(Either.left(event.getProblem()));
    }
}

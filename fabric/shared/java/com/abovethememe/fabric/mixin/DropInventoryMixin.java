package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.abovethememe.fabric.DropCapture;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;

@Mixin(net.minecraft.server.level.ServerPlayer.class)
abstract class DropInventoryMixin {
    @WrapOperation(method="drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean oob$collect(Level level,Entity item,Operation<Boolean> next) {
        return DropCapture.accept((Entity)(Object)this,item) || next.call(level,item);
    }
}

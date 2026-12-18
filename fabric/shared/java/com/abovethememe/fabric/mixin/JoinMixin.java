package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.CommonInit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PersistentEntitySectionManager.class)
abstract class JoinMixin {
    @Inject(method="addEntity",at=@At("HEAD"),cancellable=true)
    private void oob$spawn(EntityAccess candidate,boolean loaded,CallbackInfoReturnable<Boolean> ci) {
        if (candidate instanceof Entity e && CommonInit.entering(e,loaded)) ci.setReturnValue(false);
    }
}

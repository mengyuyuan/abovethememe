package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SnowGolem.class)
public abstract class SnowGolemMixin {

    @WrapOperation(
            method = "aiStep()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraftforge/event/ForgeEventFactory;getMobGriefingEvent(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;)Z", remap = false),
            require = 0
    )
    private boolean abovethememe$severSnowTrail(Level level, Entity entity, Operation<Boolean> original) {
        if (NativeMobMechanicEngine.hasSeveredBio((SnowGolem) (Object) this, NativeMobMechanicEngine.BIO_SNOW_TRAIL)) {
            return false;
        }
        return original.call(level, entity);
    }
}

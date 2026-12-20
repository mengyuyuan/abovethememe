package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.abovethememe.fabric.DropCapture;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

@Mixin(LivingEntity.class)
abstract class LootMixin {
    @WrapMethod(method="dropAllDeathLoot")
    private void oob$collect(ServerLevel level,DamageSource source,Operation<Void> next) {
        DropCapture.run((LivingEntity)(Object)this,source,()->next.call(level,source));
    }

    @WrapOperation(method="dropExperience",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/ExperienceOrb;award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V"))
    private void oob$reward(ServerLevel level,Vec3 pos,int amount,Operation<Void> next) {
        var reward=Platform.EVENT_BUS.fire(new LivingExperienceDropEvent((LivingEntity)(Object)this,amount));
        if(!reward.isCanceled() && reward.getDroppedExperience()>0) next.call(level,pos,reward.getDroppedExperience());
    }
}

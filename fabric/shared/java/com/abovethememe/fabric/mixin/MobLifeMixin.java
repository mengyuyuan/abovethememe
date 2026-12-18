package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.*;
import com.abovethememe.fabric.Bus.Event.Result;

@Mixin(Mob.class)
abstract class MobLifeMixin {
    @WrapMethod(method="setTarget")
    private void oob$target(LivingEntity next,Operation<Void> original) {
        var event=Platform.EVENT_BUS.fire(new LivingChangeTargetEvent((Mob)(Object)this,next));
        if(!event.isCanceled()) original.call(event.getNewTarget());
    }

    @Inject(method="checkDespawn",at=@At("HEAD"),cancellable=true)
    private void oob$allowDespawn(CallbackInfo ci) {
        var mob=(Mob)(Object)this;
        if(mob.level().isClientSide || mob.isRemoved()) return;
        var event=Platform.EVENT_BUS.fire(new MobSpawnEvent.AllowDespawn(mob));
        if(event.getResult()==Result.ALLOW) mob.discard();
        if(event.getResult()!=Result.DEFAULT || event.isCanceled()) ci.cancel();
    }

    @Inject(method="finalizeSpawn",at=@At("HEAD"))
    private void oob$spawn(CallbackInfoReturnable<SpawnGroupData> cir,@Local(argsOnly=true) MobSpawnType reason) {
        Platform.EVENT_BUS.post(new MobSpawnEvent.FinalizeSpawn((Mob)(Object)this,reason));
    }

    @WrapMethod(method="convertTo")
    private Mob oob$convert(EntityType<?> type,boolean keep,Operation<Mob> original) {
        var source=(Mob)(Object)this;
        if(Platform.EVENT_BUS.post(new LivingConversionEvent.Pre(source,type))) return null;
        Mob result=original.call(type,keep);
        if(result!=null) Platform.EVENT_BUS.post(new LivingConversionEvent.Post(source,result));
        return result;
    }
}

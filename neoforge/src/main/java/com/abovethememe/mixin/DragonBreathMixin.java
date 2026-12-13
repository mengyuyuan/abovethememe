package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** IceAndFire CE routes normal breath and charged shots through one method. */
@Pseudo
@Mixin(targets="com.iafenvoy.iceandfire.entity.DragonBaseEntity",remap=false)
public abstract class DragonBreathMixin {
    @Inject(method="breathAttack(DDDZ)V",at=@At("HEAD"),cancellable=true,require=0,remap=false)
    private void abovethememe$severBreath(double x,double y,double z,boolean charged,CallbackInfo callback) {
        if (!charged && NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(
                (LivingEntity)(Object)this,"dragon_breath|iceandfire:")) callback.cancel();
    }
}

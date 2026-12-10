package com.abovethememe.mixin;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Spider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Spider.class)
public abstract class SpiderMixin {

    @Inject(method = "isClimbing()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severSpiderClimb(CallbackInfoReturnable<Boolean> cir) {
        if (NativeMobMechanicEngine.hasSeveredBio((Spider) (Object) this, NativeMobMechanicEngine.BIO_WALL_CLIMB)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$allowSeveredSpiderEffects(MobEffectInstance effect,
                                                        CallbackInfoReturnable<Boolean> cir) {
        boolean severed = SeveredCapabilityProvider.get((LivingEntity) (Object) this)
                .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false);
        if (severed) {
            cir.setReturnValue(true);
        }
    }
}

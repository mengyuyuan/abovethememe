package com.abovethememe.mixin;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WitherSkeleton.class)
public abstract class WitherSkeletonMixin extends AbstractSkeleton {

    protected WitherSkeletonMixin(EntityType<? extends AbstractSkeleton> type, Level level) {
        super(type, level);
    }

    @Inject(method = "canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$allowSeveredWitherSkeletonEffects(MobEffectInstance effect,
                                                                      CallbackInfoReturnable<Boolean> cir) {
        boolean severed = SeveredCapabilityProvider.get((LivingEntity) (Object) this)
                .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false);
        if (severed) {
            cir.setReturnValue(true);
        }
    }
}

package com.abovethememe.mixin;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

@Mixin(WitherBoss.class)
public abstract class WitherBossMixin extends Monster {

    // All three heads, including idle blue skulls, use this final launch method.
    @Inject(method="performRangedAttack(IDDDZ)V",at=@At("HEAD"),cancellable=true)
    private void above$closeQuarters(int head,double x,double y,double z,boolean blue,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if(com.abovethememe.core.longji.SpineDuel.engaged(this)) ci.cancel();
    }

    protected WitherBossMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$allowSeveredWitherEffects(MobEffectInstance effect, @Nullable Entity source,
                                                         CallbackInfoReturnable<Boolean> cir) {
        boolean severed = SeveredCapabilityProvider.get((LivingEntity) (Object) this)
                .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false);
        if (severed) {
            cir.setReturnValue(super.addEffect(effect, source));
        }
    }

    @Inject(method = "canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$allowSeveredWitherCanBeAffected(MobEffectInstance effect,
                                                              CallbackInfoReturnable<Boolean> cir) {
        boolean severed = SeveredCapabilityProvider.get((LivingEntity) (Object) this)
                .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false);
        if (severed) {
            cir.setReturnValue(true);
        }
    }
}

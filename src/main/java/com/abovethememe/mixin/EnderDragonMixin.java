package com.abovethememe.mixin;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

@Mixin(EnderDragon.class)
public abstract class EnderDragonMixin extends Mob {

    @Inject(method="aiStep",at=@At("HEAD"))
    private void above$dive(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if(!level().isClientSide) com.abovethememe.core.longji.SpineDuel.dive((EnderDragon)(Object)this);
    }

    protected EnderDragonMixin(EntityType<? extends Mob> type, Level level) {
        super(type, level);
    }

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$allowSeveredDragonEffects(MobEffectInstance effect, @Nullable Entity source,
                                                         CallbackInfoReturnable<Boolean> cir) {
        boolean severed = SeveredCapabilityProvider.get((LivingEntity) (Object) this)
                .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES))
                .orElse(false);
        if (severed) {
            cir.setReturnValue(super.addEffect(effect, source));
        }
    }
}

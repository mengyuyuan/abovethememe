package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.EnchantmentInheritance;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobMixin {
    @org.spongepowered.asm.mixin.Shadow protected abstract void customServerAiStep();

    @Inject(method="serverAiStep",at=@At("HEAD"),cancellable=true)
    private void above$challenge(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        Mob self=(Mob)(Object)this;
        if(!com.abovethememe.core.longji.SpineDuel.fight(self)) return;
        if(self instanceof net.minecraft.world.entity.boss.wither.WitherBoss boss) {
            // Preserve the birth countdown, regeneration and boss bar, but no hovering target.
            customServerAiStep();
            boss.setAlternativeTarget(0,0);
        }
        ci.cancel();
    }

    @ModifyArg(method="doHurtTarget", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getDamageBonus(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/MobType;)F"),index=0)
    private ItemStack abovethememe$enchantedTool(ItemStack stack) {
        return EnchantmentInheritance.tool((Mob)(Object)this,stack,true);
    }


    @Inject(method = "isSunBurnTick()Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severUndeadSunburn(CallbackInfoReturnable<Boolean> cir) {
        Mob self = (Mob) (Object) this;
        if (NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_UNDEAD_SUNBURN)) {
            cir.setReturnValue(false);
        }
    }
}

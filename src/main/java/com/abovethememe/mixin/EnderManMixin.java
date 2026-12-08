package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnderMan.class)
public abstract class EnderManMixin extends Monster {

    protected EnderManMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Inject(method = "teleport(DDD)Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severEndermanTeleport(double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        EnderMan self = (EnderMan) (Object) this;
        if (NativeMobMechanicEngine.hasSeveredActiveSkillPrefix(self, "enderman_tp")) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severEndermanArrowDodge(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        EnderMan self = (EnderMan) (Object) this;
        if (source.getDirectEntity() instanceof ThrownPotion potion) {
            ItemStack stack = potion.getItem();
            boolean cleanWater = PotionUtils.getPotion(stack) == Potions.WATER && PotionUtils.getMobEffects(stack).isEmpty();
            if (cleanWater && NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_WATER_SENSITIVE)) {
                cir.setReturnValue(false);
                return;
            }
            if (NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_ARROW_DODGE)) {
                cir.setReturnValue(super.hurt(source, amount));
            }
            return;
        }
        if (source.is(DamageTypeTags.IS_PROJECTILE)
                && NativeMobMechanicEngine.hasSeveredBio(self, NativeMobMechanicEngine.BIO_ARROW_DODGE)) {
            cir.setReturnValue(super.hurt(source, amount));
        }
    }
}

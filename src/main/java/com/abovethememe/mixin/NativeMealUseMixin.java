package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.DeathMeal;
import com.abovethememe.core.conceptknife.NativeMealUse;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class NativeMealUseMixin implements NativeMealUse.Access {
    @Unique private NativeMealUse abovethememe$currentMeal;
    @Override public NativeMealUse abovethememe$meal() { return abovethememe$currentMeal; }
    @Override public void abovethememe$meal(NativeMealUse use) { abovethememe$currentMeal=use; }

    @WrapMethod(method="updateUsingItem")
    private void abovethememe$mealTick(ItemStack held,Operation<Void> original) {
        var user=(LivingEntity)(Object)this;
        if (!NativeMealUse.drive(user,held,false,stack->original.call(stack))) original.call(held);
    }

    @WrapMethod(method="completeUsingItem")
    private void abovethememe$mealComplete(Operation<Void> original) {
        var user=(LivingEntity)(Object)this;
        if (NativeMealUse.drive(user,user.getUseItem(),true,stack->original.call())) return;
        if (DeathMeal.has(user.getUseItem())) DeathMeal.complete(user,()->original.call());
        else original.call();
    }

    @WrapMethod(method="releaseUsingItem")
    private void abovethememe$mealInterrupted(Operation<Void> original) {
        var user=(LivingEntity)(Object)this;
        if (!NativeMealUse.drive(user,user.getUseItem(),false,stack->original.call())) original.call();
    }

    @Inject(method="stopUsingItem",at=@At("HEAD"))
    private void abovethememe$mealStop(CallbackInfo ci) {
        abovethememe$currentMeal=null;
    }
}

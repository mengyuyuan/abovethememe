package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.FoodBlockEffects;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class FoodBlockNutritionMixin {
    @Inject(method = "eat(IF)V", at = @At("RETURN"))
    private void abovethememe$ateServing(int nutrition, float saturation, CallbackInfo ci) {
        FoodBlockEffects.fed((FoodData)(Object)this, nutrition);
    }
}

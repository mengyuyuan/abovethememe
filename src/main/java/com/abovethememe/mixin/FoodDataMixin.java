package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.HudConceptHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$freezeSeveredHunger(Player player, CallbackInfo ci) {
        if (HudConceptHandler.isHungerSevered(player)) {
            ci.cancel();
        }
    }
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.LoomPattern;
import net.minecraft.world.item.BannerPatternItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="net.minecraft.world.inventory.LoomMenu$5")
public abstract class LoomPatternSlotMixin {
    @Inject(method="mayPlace",at=@At("HEAD"),cancellable=true)
    private void abovethememe$patternSlot(ItemStack stack,CallbackInfoReturnable<Boolean> cir) {
        if (LoomPattern.cut(stack) || LoomPattern.has(stack))
            cir.setReturnValue(LoomPattern.inLoom(stack,stack.getItem()) instanceof BannerPatternItem);
    }
}

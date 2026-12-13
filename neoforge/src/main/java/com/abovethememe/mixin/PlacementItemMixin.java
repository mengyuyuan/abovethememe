package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.PlacementPower;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class PlacementItemMixin {
    // Some water plants, dispensers and external callers enter place() directly.
    @Inject(method="place",at=@At("HEAD"),cancellable=true)
    private void abovethememe$severPlacement(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        // An ordinary item callback loan must not manufacture a second placement
        // for a BlockItem subclass that also overrides useOn.
        if (PlacementPower.cut(context.getItemInHand())
                || ConceptItemGrafting.isInItemPowerProxy() && !PlacementPower.placing())
            cir.setReturnValue(InteractionResult.FAIL);
    }

    // Edible crops normally fall back to Item.use on bad soil. A placement loan
    // never includes the donor's nutrition and must not begin eating the host.
    @ModifyExpressionValue(method="useOn",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;has(Lnet/minecraft/core/component/DataComponentType;)Z"))
    private boolean abovethememe$keepMealSeparate(boolean edible,net.minecraft.world.item.context.UseOnContext context) {
        return edible && !PlacementPower.placing()
                && !com.abovethememe.core.conceptknife.NativeMeal.cut(context.getItemInHand())
                && !com.abovethememe.core.conceptknife.NativeMeal.has(context.getItemInHand());
    }
}

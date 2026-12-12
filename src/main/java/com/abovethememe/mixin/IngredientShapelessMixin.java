package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.IngredientPower;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShapelessRecipe.class)
public abstract class IngredientShapelessMixin {
    // StackedContents loses per-stack data when the ingredients are all simple.
    @Inject(method="matches(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z",
            at=@At("HEAD"),cancellable=true)
    private void abovethememe$shapeless(CraftingContainer grid, Level world, CallbackInfoReturnable<Boolean> cir) {
        if (IngredientPower.changed(grid))
            cir.setReturnValue(IngredientPower.shapeless(grid,((ShapelessRecipe)(Object)this).getIngredients()));
    }
}

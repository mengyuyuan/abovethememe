package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftCopies;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.BannerDuplicateRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BannerDuplicateRecipe.class)
public abstract class BannerCopyMixin {
    @ModifyReturnValue(method="assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",at=@At("RETURN"))
    private ItemStack abovethememe$print(ItemStack result,CraftingInput grid) {
        return GraftCopies.print(grid,result);
    }
}

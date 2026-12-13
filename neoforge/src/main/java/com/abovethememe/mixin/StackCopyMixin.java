package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftCopies;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.BookCloningRecipe;
import net.minecraft.world.item.crafting.MapCloningRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A single stack of copies cannot represent different attachments on its members. */
@Mixin({BookCloningRecipe.class,MapCloningRecipe.class})
public abstract class StackCopyMixin {
    @Inject(method="matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z",at=@At("HEAD"),cancellable=true)
    private void abovethememe$matches(CraftingInput grid,Level level,CallbackInfoReturnable<Boolean> cir) {
        if (GraftCopies.attached(grid)) cir.setReturnValue(false);
    }

    @Inject(method="assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",at=@At("HEAD"),cancellable=true)
    private void abovethememe$assemble(CraftingInput grid,net.minecraft.core.HolderLookup.Provider access,CallbackInfoReturnable<ItemStack> cir) {
        if (GraftCopies.attached(grid)) cir.setReturnValue(ItemStack.EMPTY);
    }
}

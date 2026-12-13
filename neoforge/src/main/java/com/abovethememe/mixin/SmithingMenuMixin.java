package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.SmithingParts;
import com.abovethememe.core.conceptknife.UpgradePart;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

@Mixin(SmithingMenu.class)
public abstract class SmithingMenuMixin {
    @ModifyArg(method="createInputSlotDefinitions",at=@At(value="INVOKE",ordinal=0,
            target="Lnet/minecraft/world/inventory/ItemCombinerMenuSlotDefinition$Builder;withSlot(IIILjava/util/function/Predicate;)Lnet/minecraft/world/inventory/ItemCombinerMenuSlotDefinition$Builder;"),index=3)
    private Predicate<ItemStack> abovethememe$accept(Predicate<ItemStack> nativeCheck) {
        return host -> nativeCheck.test(SmithingParts.template(host));
    }

    @ModifyArg(method="findSlotMatchingIngredient",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/crafting/SmithingRecipe;isTemplateIngredient(Lnet/minecraft/world/item/ItemStack;)Z"),index=0)
    private static ItemStack abovethememe$quickMove(ItemStack input) { return SmithingParts.template(input); }

    @ModifyArg(method="createResult",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/crafting/RecipeManager;getRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/List;"),index=1)
    private net.minecraft.world.item.crafting.RecipeInput abovethememe$find(net.minecraft.world.item.crafting.RecipeInput slots) { return SmithingParts.inputs(slots); }

    @ModifyArg(method="createResult",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/crafting/SmithingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"),index=0)
    private net.minecraft.world.item.crafting.RecipeInput abovethememe$assemble(net.minecraft.world.item.crafting.RecipeInput slots) { return SmithingParts.inputs(slots); }

    @ModifyArg(method="mayPickup",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/crafting/SmithingRecipe;matches(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Z"),index=0)
    private net.minecraft.world.item.crafting.RecipeInput abovethememe$verify(net.minecraft.world.item.crafting.RecipeInput slots) { return SmithingParts.inputs(slots); }

    @WrapOperation(method="onTake",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/inventory/SmithingMenu;shrinkStackInSlot(I)V"))
    private void abovethememe$returnHost(SmithingMenu menu,int slot,Operation<Void> consume,Player user,ItemStack output) {
        var carrier=slot==0 && !user.level().isClientSide
                ? UpgradePart.remainder(menu.getSlot(0).getItem()) : ItemStack.EMPTY;
        consume.call(menu,slot);
        if (!carrier.isEmpty()) user.getInventory().placeItemBackInInventory(carrier);
    }
}

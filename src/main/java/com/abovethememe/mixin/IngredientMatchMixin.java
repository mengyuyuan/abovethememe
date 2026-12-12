package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.IngredientPower;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.common.crafting.DifferenceIngredient;
import net.minecraftforge.common.crafting.IntersectionIngredient;
import net.minecraftforge.common.crafting.PartialNBTIngredient;
import net.minecraftforge.common.crafting.StrictNBTIngredient;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Predicate.test keeps its Java name in the runtime jar. Each Forge override
 * must test one material at a time, even when it delegates to child predicates. */
@Mixin(value={Ingredient.class, CompoundIngredient.class, DifferenceIngredient.class,
        IntersectionIngredient.class, PartialNBTIngredient.class, StrictNBTIngredient.class},remap=false)
public abstract class IngredientMatchMixin {
    @Inject(method="test(Lnet/minecraft/world/item/ItemStack;)Z",at=@At("HEAD"),cancellable=true,remap=false)
    private void abovethememe$ingredient(ItemStack host, CallbackInfoReturnable<Boolean> cir) {
        if (com.abovethememe.core.conceptknife.FluidBody.occupied(host)) cir.setReturnValue(false);
        else if (IngredientPower.intercept(host))
            cir.setReturnValue(!IngredientPower.matching((Ingredient)(Object)this,host).isEmpty());
    }
}

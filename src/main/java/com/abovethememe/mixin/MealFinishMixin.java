package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ToolRatings;
import com.abovethememe.core.conceptknife.HitEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
public abstract class MealFinishMixin {
    @WrapOperation(method = "finishUsingItem", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/Item;finishUsingItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack abovethememe$afterMeal(Item item, ItemStack stack, Level level, LivingEntity consumer,
                                               Operation<ItemStack> original) {
        if (level.isClientSide) return HitEffects.finish(stack,consumer,()->original.call(item,stack,level,consumer));
        java.util.function.Supplier<ItemStack> meal=()->com.abovethememe.core.conceptknife.OrbRelations.finish(
                stack,consumer,()->com.abovethememe.core.conceptknife.Adhesion.finish(
                stack,consumer,()->com.abovethememe.core.conceptknife.SignalGrants.finish(
                stack,consumer,()->HitEffects.finish(stack,consumer,()->original.call(item,stack,level,consumer)))));
        return com.abovethememe.core.conceptknife.FollowMotion.finish(stack,consumer,()->{
            if (!ConceptItemGrafting.hasAnyGraft(stack) && !ToolRatings.hitGranted(stack)) return meal.get();
            return ConceptItemGrafting.onLivingUseItemFinishGraftedEffects(stack,consumer,meal);
        });
    }
}

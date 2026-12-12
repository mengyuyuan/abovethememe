package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.WearableRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class RuleFreezeMixin {
    // Keep the real tag for recipes, inspectors, and all other item lookups.
    @WrapOperation(method = "canFreeze", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean abovethememe$warmth(ItemStack stack, TagKey<Item> tag, Operation<Boolean> original) {
        return (tag != ItemTags.FREEZE_IMMUNE_WEARABLES || !ItemMechanicInspector.isSpecialSevered(stack))
                && original.call(stack,tag);
    }

    @ModifyReturnValue(method = "canFreeze", at = @At("RETURN"))
    private boolean abovethememe$freezeRule(boolean canFreeze) {
        return canFreeze && !WearableRules.warmth((LivingEntity)(Object)this);
    }
}

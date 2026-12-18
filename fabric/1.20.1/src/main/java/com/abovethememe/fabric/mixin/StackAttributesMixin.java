package com.abovethememe.fabric.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import com.abovethememe.fabric.*;
import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class StackAttributesMixin {
    @ModifyReturnValue(method="getAttributeModifiers",at=@At("RETURN"))
    private Multimap<Attribute,AttributeModifier> oob$grafts(Multimap<Attribute,AttributeModifier> original,EquipmentSlot slot) {
        var stack=(ItemStack)(Object)this;
        if (!stack.hasTag()) return original;
        return Platform.EVENT_BUS.fire(new ItemAttributeModifierEvent(stack,slot,original)).getModifiers();
    }
}

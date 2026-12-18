package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.*;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.function.BiConsumer;

@Mixin(ItemStack.class)
abstract class StackAttributesMixin {
    private ItemAttributeModifiers oob$grafts(ItemAttributeModifiers source) {
        var stack=(ItemStack)(Object)this;
        if (!stack.has(DataComponents.CUSTOM_DATA)) return source;
        return Platform.EVENT_BUS.fire(new ItemAttributeModifierEvent(stack,source)).result();
    }

    @WrapOperation(method="forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/component/ItemAttributeModifiers;forEach(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"))
    private void oob$applyEquipmentSlot(ItemAttributeModifiers base,net.minecraft.world.entity.EquipmentSlot slot,BiConsumer<?,?> cb,Operation<Void> call) {
        call.call(oob$grafts(base),slot,cb);
    }

    @WrapOperation(method="forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/component/ItemAttributeModifiers;forEach(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V"))
    private void oob$applyEquipmentSlotGroup(ItemAttributeModifiers base,net.minecraft.world.entity.EquipmentSlotGroup slot,BiConsumer<?,?> cb,Operation<Void> call) {
        call.call(oob$grafts(base),slot,cb);
    }
}

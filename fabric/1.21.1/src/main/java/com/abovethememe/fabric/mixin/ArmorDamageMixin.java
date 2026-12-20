package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

@Mixin(LivingEntity.class)
abstract class ArmorDamageMixin {
    @WrapOperation(method="doHurtEquipment",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"))
    private void oob$armor(ItemStack piece,int damage,LivingEntity wearer,EquipmentSlot slot,Operation<Void> next) {
        var event=Platform.EVENT_BUS.fire(new ArmorHurtEvent(wearer,slot,piece,damage));
        int adjusted=(int)event.getArmorMap().get(slot).damage;
        if(!event.isCanceled() && adjusted>0) next.call(piece,adjusted,wearer,slot);
    }
}

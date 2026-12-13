package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.abovethememe.core.conceptknife.MountArmor;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Horse.class)
public abstract class HorseArmorMixin {
    // Menu validation, quick moves and the native protection cast must agree. Keep the
    // original stack in both inventory[1] and CHEST for removal, saving and drops.
    @WrapOperation(method="isBodyArmorItem",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
    private Item abovethememe$horseArmor(ItemStack stack,Operation<Item> original) {
        return original.call(MountArmor.effective(stack));
    }
}

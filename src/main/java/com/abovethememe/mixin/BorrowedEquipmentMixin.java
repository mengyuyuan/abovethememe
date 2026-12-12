package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;

@Mixin({Player.class, Mob.class, ArmorStand.class})
public abstract class BorrowedEquipmentMixin {
    @ModifyReturnValue(method="getItemBySlot",at=@At("RETURN"))
    private ItemStack abovethememe$borrow(ItemStack actual, EquipmentSlot slot) {
        var scope = BorrowedEquipment.current((LivingEntity)(Object)this,slot);
        return scope == null ? actual : scope.result();
    }

    @Inject(method="setItemSlot",at=@At("HEAD"),cancellable=true)
    private void abovethememe$replace(EquipmentSlot slot, ItemStack stack, CallbackInfo ci) {
        var scope = BorrowedEquipment.current((LivingEntity)(Object)this,slot);
        if (scope != null) {
            scope.replace(stack);
            ci.cancel();
        }
    }
}

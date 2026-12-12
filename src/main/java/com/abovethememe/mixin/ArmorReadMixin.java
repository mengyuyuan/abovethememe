package com.abovethememe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.abovethememe.core.conceptknife.ArmorInheritance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Player.class,Mob.class,ArmorStand.class})
public abstract class ArmorReadMixin {
    @Inject(method="getItemBySlot",at=@At("RETURN"),cancellable=true)
    private void abovethememe$armorRead(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> cir) {
        var real=cir.getReturnValue();
        var view=ArmorInheritance.read((LivingEntity)(Object)this,slot,real);
        if (view!=real) cir.setReturnValue(view);
    }
}

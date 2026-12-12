package com.abovethememe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.abovethememe.core.conceptknife.ArmorShell;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.function.Consumer;

@Mixin(Inventory.class)
public abstract class ArmorInventoryMixin {
    @WrapOperation(method="hurtArmor",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V"))
    private void abovethememe$skipCut(ItemStack stack,int amount,LivingEntity owner,Consumer<?> broken,Operation<Void> original) {
        if (!ArmorShell.cut(stack)) original.call(stack,amount,owner,broken);
    }
}

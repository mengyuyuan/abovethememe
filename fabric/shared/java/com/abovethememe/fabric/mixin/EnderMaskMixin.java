package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.abovethememe.core.conceptknife.WearableRules;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;

@Mixin(EnderMan.class)
abstract class EnderMaskMixin {
    @WrapOperation(method="isLookingAtMe", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
    private boolean oob$check(ItemStack stack, Item check, Operation<Boolean> next, Player wearer) {
        return next.call(stack,check) && !WearableRules.disabled(stack,WearableRules.Rule.MASK)
                || WearableRules.mask(wearer,(EnderMan)(Object)this);
    }
}

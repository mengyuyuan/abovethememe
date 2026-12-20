package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.abovethememe.core.conceptknife.WearableRules;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;

@Mixin(PiglinAi.class)
abstract class GoldApparelMixin {
    @WrapOperation(method="isWearingGold", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
    private static Item oob$metal(ItemStack stack, Operation<Item> next) {
        return WearableRules.disabled(stack,WearableRules.Rule.PIGLINS) ? Items.AIR : next.call(stack);
    }
}

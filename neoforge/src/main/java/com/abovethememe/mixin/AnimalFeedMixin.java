package com.abovethememe.mixin;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.FoodEffectTransfer;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Animal.class)
public abstract class AnimalFeedMixin {
    @WrapMethod(method = "usePlayerItem")
    private void abovethememe$accepted(Player feeder, InteractionHand hand, ItemStack stack, Operation<Void> original) {
        if (feeder.level().isClientSide || !StackData.hasTag(stack)) {
            original.call(feeder,hand,stack);
            return;
        }
        FoodEffectTransfer.acceptedFeed((Animal)(Object)this,feeder,stack,() -> original.call(feeder,hand,stack));
    }
}

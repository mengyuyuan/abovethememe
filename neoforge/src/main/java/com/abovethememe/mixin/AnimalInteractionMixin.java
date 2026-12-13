package com.abovethememe.mixin;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.FoodEffectTransfer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Mob.class)
public abstract class AnimalInteractionMixin {
    @WrapOperation(method = "interact", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Mob;mobInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult abovethememe$feed(Mob mob, Player feeder, InteractionHand hand, Operation<InteractionResult> original) {
        if (mob.level().isClientSide || !(mob instanceof Animal animal) || !StackData.hasTag(feeder.getItemInHand(hand)))
            return original.call(mob,feeder,hand);
        return FoodEffectTransfer.feed(animal,feeder,hand,() -> original.call(mob,feeder,hand));
    }
}

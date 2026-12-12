package com.abovethememe.mixin.client;

import com.abovethememe.core.conceptknife.FlightInheritance;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep vanilla's input, climbing and flight packet handling intact. */
@Mixin(LocalPlayer.class)
public abstract class FlightInputMixin {
    @WrapOperation(method="aiStep",at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean abovethememe$flightInput(ItemStack chest, LivingEntity pilot, Operation<Boolean> op) {
        return op.call(chest,pilot) || FlightInheritance.select(pilot)!=null;
    }
}

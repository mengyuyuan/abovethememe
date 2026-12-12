package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ArmorInheritance;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntity.class)
public abstract class ArmorWearMixin {
    @WrapOperation(method="canBeAffected",at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z"))
    private boolean abovethememe$armorEffect(IEventBus bus,Event event,Operation<Boolean> original) {
        return ArmorInheritance.event((LivingEntity)(Object)this,() -> original.call(bus,event));
    }

    @WrapMethod(method="getDamageAfterArmorAbsorb")
    private float abovethememe$wear(DamageSource source,float amount,Operation<Float> original) {
        return ArmorInheritance.absorb((LivingEntity)(Object)this,source,amount,() -> original.call(source,amount));
    }
}

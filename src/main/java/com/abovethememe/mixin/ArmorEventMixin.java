package com.abovethememe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.abovethememe.core.conceptknife.ArmorInheritance;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;

@Mixin(value=ForgeHooks.class,remap=false)
public abstract class ArmorEventMixin {
    @WrapOperation(method={"onLivingHurt","onLivingDamage","onLivingAttack","onPlayerAttack"},remap=false,
            at=@At(value="INVOKE",target="Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z"))
    private static boolean abovethememe$armorView(IEventBus bus, Event event, Operation<Boolean> original) {
        if (event instanceof LivingEvent living)
            return ArmorInheritance.event(living.getEntity(),() -> original.call(bus,event));
        return original.call(bus,event);
    }
}

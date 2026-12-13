package com.abovethememe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.abovethememe.core.conceptknife.ArmorInheritance;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;

@Mixin(value=CommonHooks.class,remap=false)
public abstract class ArmorEventMixin {
    @WrapOperation(method={"onEntityIncomingDamage","onLivingDamagePre","onLivingDamagePost","canMobEffectBeApplied(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"},
            at=@At(value="INVOKE",target="Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
    private static Event abovethememe$armorView(IEventBus bus,Event event,Operation<Event> original) {
        if (event instanceof LivingEvent living) {
            ArmorInheritance.event(living.getEntity(), () -> { original.call(bus,event); return true; });
            return event;
        }
        return original.call(bus,event);
    }
}

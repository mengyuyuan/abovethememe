package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.MountArmor;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class HorseAttributesMixin {
    // Use the same projection for the old and new stacks. Forge removes modifiers using
    // the previous slot snapshot and installs the new set using the current one.
    @WrapOperation(method="collectEquipmentChanges",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"))
    private void abovethememe$horseStats(ItemStack host,EquipmentSlot slot,
            java.util.function.BiConsumer<net.minecraft.core.Holder<Attribute>,AttributeModifier> action, Operation<Void> original) {
        if (slot!=EquipmentSlot.BODY || !((Object)this instanceof Horse horse) || !MountArmor.has(host)) {
            original.call(host,slot,action);
            return;
        }
        var armor=MountArmor.effective(host);
        if(!armor.isEmpty()) original.call(armor,slot,action);
        ConceptItemGrafting.buildGraftedOnlyAttributeMap(host,slot).forEach((a,m)->action.accept(com.abovethememe.port.Port.attribute(a),m));
        if (!horse.level().isClientSide && horse.getBodyArmorItem()==host && !armor.isEmpty()) MountArmor.commit(host,armor);
    }

    @WrapOperation(method="collectEquipmentChanges",at=@At(value="INVOKE",remap=false,
            target="Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
    private Event abovethememe$horseEvent(IEventBus bus,Event event,Operation<Event> original) {
        if (!((Object)this instanceof Horse horse) || !(event instanceof LivingEquipmentChangeEvent change)
                || change.getSlot()!=EquipmentSlot.BODY)
            return original.call(bus,event);
        var from=MountArmor.effective(change.getFrom());
        var to=MountArmor.effective(change.getTo());
        if (from==change.getFrom() && to==change.getTo()) return original.call(bus,event);
        var projected=new LivingEquipmentChangeEvent(horse,EquipmentSlot.BODY,from,to);
        if (to==change.getTo()) return original.call(bus,projected);
        Event result=original.call(bus,projected);
        if (!to.isEmpty() && to!=change.getTo()) MountArmor.commit(change.getTo(),to);
        return result;
    }
}

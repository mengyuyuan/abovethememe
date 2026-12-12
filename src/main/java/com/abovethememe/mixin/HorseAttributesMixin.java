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
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class HorseAttributesMixin {
    // Use the same projection for the old and new stacks. Forge removes modifiers using
    // the previous slot snapshot and installs the new set using the current one.
    @WrapOperation(method="collectEquipmentChanges",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;getAttributeModifiers(Lnet/minecraft/world/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;"))
    private Multimap<Attribute,AttributeModifier> abovethememe$horseStats(ItemStack host,EquipmentSlot slot,
                                                               Operation<Multimap<Attribute,AttributeModifier>> original) {
        if (slot!=EquipmentSlot.CHEST || !((Object)this instanceof Horse horse) || !MountArmor.has(host))
            return original.call(host,slot);
        var armor=MountArmor.effective(host);
        var extra=ConceptItemGrafting.buildGraftedOnlyAttributeMap(host,slot);
        if (armor.isEmpty()) return extra;
        var nativeStats=original.call(armor,slot);
        // Some native attributes lazily create data (Spore's "agent" compound).
        // Old modifiers are queried on a snapshot, never write its state to the live slot.
        if (!horse.level().isClientSide && horse.getArmor()==host) MountArmor.commit(host,armor);
        return extra.isEmpty() ? nativeStats : ImmutableMultimap.<Attribute,AttributeModifier>builder()
                .putAll(nativeStats).putAll(extra).build();
    }

    @WrapOperation(method="collectEquipmentChanges",at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z"))
    private boolean abovethememe$horseEvent(IEventBus bus,Event event,Operation<Boolean> original) {
        if (!((Object)this instanceof Horse horse) || !(event instanceof LivingEquipmentChangeEvent change)
                || change.getSlot()!=EquipmentSlot.CHEST)
            return original.call(bus,event);
        var from=MountArmor.effective(change.getFrom());
        var to=MountArmor.effective(change.getTo());
        if (from==change.getFrom() && to==change.getTo()) return original.call(bus,event);
        var projected=new LivingEquipmentChangeEvent(horse,EquipmentSlot.CHEST,from,to);
        if (to==change.getTo()) return original.call(bus,projected);
        try (var view=BorrowedEquipment.open(horse,BorrowedEquipment.index(horse,EquipmentSlot.CHEST),to)) {
            boolean result=original.call(bus,projected);
            if (!to.isEmpty()) MountArmor.commit(change.getTo(),view.result());
            return result;
        }
    }
}

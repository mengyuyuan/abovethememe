package com.abovethememe.fabric;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;

public final class ItemAttributeModifierEvent extends Bus.Event {
    private final ItemStack item;
    private final EquipmentSlot slot;
    private final Multimap<Attribute,AttributeModifier> original;
    private Multimap<Attribute,AttributeModifier> updated;
    public ItemAttributeModifierEvent(ItemStack stack,EquipmentSlot slot,Multimap<Attribute,AttributeModifier> values) {
        item=stack; this.slot=slot; original=values;
    }
    public ItemStack getItemStack() { return item; }
    public EquipmentSlot getSlotType() { return slot; }
    public Multimap<Attribute,AttributeModifier> getModifiers() { return updated==null?original:updated; }
    private Multimap<Attribute,AttributeModifier> change() {
        if (updated==null) updated=LinkedHashMultimap.create(original);
        return updated;
    }
    public void removeModifier(Attribute a,AttributeModifier m) { change().remove(a,m); }
    public void removeAttribute(Attribute a) { change().removeAll(a); }
    public void addModifier(Attribute a,AttributeModifier m) { change().put(a,m); }
}

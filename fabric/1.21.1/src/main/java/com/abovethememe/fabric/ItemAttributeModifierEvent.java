package com.abovethememe.fabric;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import java.util.ArrayList;
import java.util.List;

public final class ItemAttributeModifierEvent extends Bus.Event {
    private final ItemStack item;
    private final ItemAttributeModifiers original;
    private List<ItemAttributeModifiers.Entry> updated;
    public ItemAttributeModifierEvent(ItemStack stack,ItemAttributeModifiers values) {
        item=stack; original=values;
    }
    public ItemStack getItemStack() { return item; }
    public List<ItemAttributeModifiers.Entry> getModifiers() { return updated==null?original.modifiers():updated; }
    private List<ItemAttributeModifiers.Entry> change() {
        if (updated==null) updated=new ArrayList<>(original.modifiers());
        return updated;
    }
    public void removeModifier(Holder<Attribute> a,ResourceLocation id) {
        change().removeIf(e->e.attribute().equals(a) && e.modifier().id().equals(id));
    }
    public void addModifier(Holder<Attribute> a,AttributeModifier m,EquipmentSlotGroup group) {
        removeModifier(a,m.id());
        change().add(new ItemAttributeModifiers.Entry(a,m,group));
    }
    public ItemAttributeModifiers result() {
        return updated==null?original:new ItemAttributeModifiers(List.copyOf(updated),original.showInTooltip());
    }
}

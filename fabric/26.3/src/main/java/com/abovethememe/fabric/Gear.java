package com.abovethememe.fabric;

import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;

/** Resolve the stack first: an edited component may disagree with item defaults. */
public final class Gear {
    private Gear() {}

    public static EquipmentSlot slot(Item item) {
        if (item == null) return null;
        var gear=item.components().get(DataComponents.EQUIPPABLE);
        return gear == null ? null : gear.slot();
    }
    public static EquipmentSlot slot(ItemStack stack) {
        var gear=stack.get(DataComponents.EQUIPPABLE);
        return gear == null ? null : gear.slot();
    }
    public static boolean armor(ItemStack stack) {
        var slot=slot(stack);
        return slot != null && slot.getType()==EquipmentSlot.Type.HUMANOID_ARMOR
                && (stack.has(DataComponents.ATTRIBUTE_MODIFIERS) && !stack.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().isEmpty()
                    || stack.is(ItemTags.HEAD_ARMOR) || stack.is(ItemTags.CHEST_ARMOR)
                    || stack.is(ItemTags.LEG_ARMOR) || stack.is(ItemTags.FOOT_ARMOR));
    }
    public static boolean armor(Item item) { return item != null && armor(item.getDefaultInstance()); }
    public static Item armorItem(Item item) { return armor(item) ? item : null; }
    public static boolean tool(Item item) {
        return item.components().has(DataComponents.TOOL);
    }
    public static boolean tiered(ItemStack stack) { return stack.has(DataComponents.TOOL) || stack.has(DataComponents.WEAPON); }
    public static boolean tool(ItemStack stack, net.minecraft.tags.TagKey<Item> tag) {
        if (stack.is(tag)) return true;
        var t=stack.get(DataComponents.BLOCK_TRANSFORMER);
        if (t == null) return false;
        return (tag.equals(ItemTags.AXES) && t.is(net.minecraft.world.item.component.BlockTransformers.AXE))
                || (tag.equals(ItemTags.HOES) && t.is(net.minecraft.world.item.component.BlockTransformers.HOE))
                || (tag.equals(ItemTags.SHOVELS) && t.is(net.minecraft.world.item.component.BlockTransformers.SHOVEL));
    }
    public static Optional<HolderSet<BannerPattern>> patterns(Item item) {
        return Optional.ofNullable(item == null ? null : item.components().get(DataComponents.PROVIDES_BANNER_PATTERNS));
    }
    public static boolean pattern(Item item) { return patterns(item).filter(p -> p.size()>0).isPresent(); }
}

package com.abovethememe.port;

import com.google.common.collect.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** Registry-aware item codecs and the mod's private data on a stack. */
public final class StackData {
    public static CompoundTag blockEntityData(ItemStack stack) {
        var data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        return data == null ? getTagElement(stack,"BlockEntityTag") : data.copyTag();
    }
    /** Old gameplay code retains and edits nested compounds. Isolate them at the stack boundary. */
    public interface TagOwner {
        CompoundTag above$mutableData(boolean create);
        CompoundTag above$transferData();
    }

    public static CompoundTag getTag(ItemStack stack) {
        if (stack.isEmpty() || !stack.has(DataComponents.CUSTOM_DATA)) return null;
        return ((TagOwner)(Object)stack).above$mutableData(false);
    }
    public static boolean hasTag(ItemStack stack) { return stack.has(DataComponents.CUSTOM_DATA); }
    public static void setTag(ItemStack stack, CompoundTag nbt) {
        if (nbt == null || nbt.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    }
    public static CompoundTag getOrCreateTag(ItemStack stack) {
        if (stack.isEmpty()) return new CompoundTag();
        return ((TagOwner)(Object)stack).above$mutableData(true);
    }
    public static CompoundTag getOrCreateTagElement(ItemStack stack,String name) {
        if (name.equals("BlockEntityTag")) {
            var bet = blockEntityData(stack);
            if (bet == null) bet = new CompoundTag();
            addTagElement(stack,name,bet);
            return stack.get(DataComponents.BLOCK_ENTITY_DATA).getUnsafe();
        }
        var tag = getOrCreateTag(stack);
        if (!tag.contains(name,Tag.TAG_COMPOUND)) tag.put(name,new CompoundTag());
        return tag.getCompound(name);
    }
    public static CompoundTag getTagElement(ItemStack stack,String name) {
        var tag = getTag(stack);
        return tag == null || !tag.contains(name,10) ? null : tag.getCompound(name);
    }
    public static void removeTagKey(ItemStack stack,String name) {
        if (!hasTag(stack)) return;
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> tag.remove(name));
    }
    public static void addTagElement(ItemStack stack,String name,Tag data) {
        if ("BlockEntityTag".equals(name) && data instanceof CompoundTag tag) {
            tag=tag.copy();
            if(!tag.contains("id")) tag.putString("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            CustomData.set(DataComponents.BLOCK_ENTITY_DATA,stack,tag);
        }
        else CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> tag.put(name,data));
    }
    public static ItemStack setHoverName(ItemStack stack, Component name) {
        stack.set(DataComponents.CUSTOM_NAME,name); return stack;
    }
    public static boolean hasCustomHoverName(ItemStack stack) { return stack.has(DataComponents.CUSTOM_NAME); }
    public static void resetHoverName(ItemStack stack) { stack.remove(DataComponents.CUSTOM_NAME); }
    public static CompoundTag serializeNBT(ItemStack stack) {
        return (CompoundTag)stack.saveOptional(Port.registries());
    }
    public static CompoundTag save(ItemStack stack,CompoundTag target) { return target.merge(serializeNBT(stack)); }
    public static ItemStack load(CompoundTag tag) {
        if (tag.isEmpty()) return ItemStack.EMPTY;
        if (tag.contains("Count") && !tag.contains("count")) {
            tag = upgradeStack(tag);
        }
        return ItemStack.parseOptional(Port.registries(),tag);
    }
    public static void deserializeNBT(ItemStack stack, CompoundTag data) {
        var read = load(data);
        if (read.isEmpty()) { stack.setCount(0); return; }
        if (!stack.is(read.getItem())) throw new IllegalArgumentException("Item type changed");
        for (var type : List.copyOf(stack.getComponents().keySet())) if (!read.has(type)) stack.remove(type);
        stack.applyComponents(read.getComponents());
        stack.setCount(read.getCount());
    }
    public static void write(FriendlyByteBuf buf, ItemStack stack) {
        ItemStack.OPTIONAL_STREAM_CODEC.encode((RegistryFriendlyByteBuf)buf,stack);
    }
    public static ItemStack read(FriendlyByteBuf buf) {
        return ItemStack.OPTIONAL_STREAM_CODEC.decode((RegistryFriendlyByteBuf)buf);
    }
    public static boolean isEdible(ItemStack stack) { return !stack.isEmpty() && stack.getFoodProperties(null)!=null; }
    public static List<Component> getTooltipLines(ItemStack stack, Player player, TooltipFlag flag) {
        return stack.getTooltipLines(Item.TooltipContext.of(Port.registries()),player,flag);
    }
    public static Multimap<Attribute, AttributeModifier> getAttributeModifiers(ItemStack stack, EquipmentSlot slot) {
        Multimap<Attribute,AttributeModifier> result=ArrayListMultimap.create();
        stack.forEachModifier(slot,(attr,modifier) -> result.put(attr.value(),modifier));
        return result;
    }
    public static void enchant(ItemStack stack, ResourceKey<Enchantment> id,int level) {
        stack.enchant(Port.enchantments().getHolderOrThrow(id),level);
    }
    public static void enchant(ItemStack stack, Enchantment enchantment,int level) {
        stack.enchant(Port.enchantments().wrapAsHolder(enchantment),level);
    }
    public static Map<Enchantment,Integer> getAllEnchantments(ItemStack stack) {
        Map<Enchantment,Integer> values=new LinkedHashMap<>();
        for (var entry:stack.getAllEnchantments(Port.enchantments().asLookup()).entrySet())
            values.put(entry.getKey().value(),entry.getIntValue());
        return values;
    }
    public static int getEnchantmentLevel(ItemStack stack, Enchantment ench) {
        return stack.getEnchantmentLevel(Port.enchantments().wrapAsHolder(ench));
    }
    private static CompoundTag upgradeStack(CompoundTag legacy) {
        var upgraded = net.minecraft.util.datafix.DataFixers.getDataFixer().update(
                net.minecraft.util.datafix.fixes.References.ITEM_STACK,
                new com.mojang.serialization.Dynamic<Tag>(NbtOps.INSTANCE,legacy.copy()),3465,
                net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        return (CompoundTag)upgraded.getValue();
    }
    public static net.minecraft.nbt.ListTag stew(ItemStack stack) {
        var list=new net.minecraft.nbt.ListTag();
        var entries=stack.get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
        if (entries!=null) for (var entry:entries.effects()) {
            var effect=new CompoundTag();
            effect.putString("forge:effect_id", entry.effect().getRegisteredName());
            effect.putInt("EffectDuration",entry.duration());
            list.add(effect);
        }
        return list;
    }
    public static void stew(ItemStack stack,net.minecraft.nbt.ListTag list) {
        var result = new java.util.ArrayList<net.minecraft.world.item.component.SuspiciousStewEffects.Entry>();
        for(int i=0;i<list.size();i++) {
            var effect=list.getCompound(i);
            var id=net.minecraft.resources.ResourceLocation.tryParse(effect.getString("forge:effect_id"));
            if(id!=null) net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getHolder(id).ifPresent(holder ->
                    result.add(new net.minecraft.world.item.component.SuspiciousStewEffects.Entry(holder,effect.getInt("EffectDuration"))));
        }
        stack.set(DataComponents.SUSPICIOUS_STEW_EFFECTS,new net.minecraft.world.item.component.SuspiciousStewEffects(result));
    }
}

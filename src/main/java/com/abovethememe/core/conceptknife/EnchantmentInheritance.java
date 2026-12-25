package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Bridge into the original enchantment dispatchers. No virtual entry is ever written to live gear. */
public final class EnchantmentInheritance {
    private EnchantmentInheritance() {}

    public static int level(int nativeLevel, Enchantment enchantment, LivingEntity owner) {
        if (enchantment == null || owner == null) return nativeLevel;
        return Math.max(nativeLevel, EquipmentLoans.active(owner).getOrDefault(enchantment,0));
    }

    public static int onUse(int nativeLevel, Enchantment enchantment, ItemStack stack) {
        return level(nativeLevel,enchantment,AbilitySource.ownerOf(stack));
    }

    /** The physical list still dispatches once per actual item. Add a missing enchant only once,
     * or raise the strongest existing occurrence to the borrowed level. This matters especially
     * for reactive mod enchants, where sending a second callback can double a status duration. */
    public static Iterable<ItemStack> slots(LivingEntity owner, Iterable<ItemStack> physical) {
        var borrowed = EquipmentLoans.active(owner);
        if (borrowed.isEmpty()) return physical;
        var slots = new ArrayList<ItemStack>();
        var strongest = new LinkedHashMap<Enchantment,Integer>();
        var index = new LinkedHashMap<Enchantment,Integer>();
        for (ItemStack stack : physical) {
            if (!stack.isEmpty()) stack.getAllEnchantments().forEach((enchantment,level) -> {
                if (borrowed.containsKey(enchantment) && level > strongest.getOrDefault(enchantment,0)) {
                    strongest.put(enchantment,level);
                    index.put(enchantment,slots.size());
                }
            });
            slots.add(stack);
        }
        var pending = new LinkedHashMap<Integer,Map<Enchantment,Integer>>();
        borrowed.forEach((enchantment,level) -> {
            if (level > strongest.getOrDefault(enchantment,0)) {
                pending.computeIfAbsent(index.getOrDefault(enchantment,-1), k -> new LinkedHashMap<>())
                        .put(enchantment,level);
            }
        });
        pending.forEach((slot,added) -> {
            if (slot < 0) slots.add(overlay(new ItemStack(Items.PAPER),added));
            else slots.set(slot,overlay(slots.get(slot).copy(),added));
        });
        return slots;
    }

    /** Only the isolated calculation receives this view. Empty hands stay empty for drops. */
    public static ItemStack tool(LivingEntity owner, ItemStack real, boolean damage) {
        if (!damage && real.isEmpty()) return real;
        if (!damage) real = LivingAttributes.tool(owner,real);
        var borrowed = EquipmentLoans.active(owner);
        if (borrowed.isEmpty()) return real;
        var contents = real.isEmpty() ? Map.<Enchantment,Integer>of() : real.getAllEnchantments();
        var added = new LinkedHashMap<Enchantment,Integer>();
        borrowed.forEach((enchantment,level) -> {
            if (level > contents.getOrDefault(enchantment,0)) added.put(enchantment,level);
        });
        if (added.isEmpty()) return real;
        return overlay(real.isEmpty() ? new ItemStack(Items.PAPER) : real.copy(),added);
    }

    /** Overlay the hand's enchantments only on ephemeral speed/loot views. Never write
     * them into the persisted source when its own callbacks update durability. */
    static ItemStack combine(ItemStack source, ItemStack hand) {
        if (hand.isEmpty()) return source;
        var added = new LinkedHashMap<Enchantment,Integer>();
        var nativeLevels = source.getAllEnchantments();
        hand.getAllEnchantments().forEach((id,level) -> {
            if (level > nativeLevels.getOrDefault(id,0)) added.put(id,level);
        });
        return added.isEmpty() ? source : overlay(source.copy(),added);
    }

    private static ItemStack overlay(ItemStack copy, Map<Enchantment,Integer> added) {
        var rows = copy.getOrCreateTag().getList("Enchantments",Tag.TAG_COMPOUND);
        added.forEach((enchantment,level) -> {
            var key = ForgeRegistries.ENCHANTMENTS.getKey(enchantment);
            if (key == null) return;
            CompoundTag row = null;
            for (int i = 0; i < rows.size(); ++i) {
                var current = rows.getCompound(i);
                if (key.toString().equals(current.getString("id"))) row = current;
            }
            if (row == null) {
                row = new CompoundTag();
                row.putString("id",key.toString());
                rows.add(row);
            }
            row.putShort("lvl",(short) Math.min(255,level));
        });
        copy.getOrCreateTag().put("Enchantments",rows);
        return copy;
    }
}

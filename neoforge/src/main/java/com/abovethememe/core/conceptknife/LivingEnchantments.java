package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_ITEM_ENCH_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_ITEM_ENCH_LVL;

/** The owning entity retains one original paper per learned enchantment, independently
 * of gear or transient block effects. Save the complete sanitized paper, including any mod-specific entry data. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class LivingEnchantments {
    private static final String STORED = "abovethememe:living_enchantments";
    static final String PREFIX = "living_enchantment:";
    private static final int MAX = 64;

    private LivingEnchantments() {}

    private static ListTag sheets(LivingEntity entity) {
        return entity.getPersistentData().getList(STORED, Tag.TAG_COMPOUND);
    }

    private static boolean hasAny(LivingEntity entity) {
        return entity.getPersistentData().contains(STORED, Tag.TAG_LIST);
    }

    /** The caller consumes the source paper only after a successful installation. */
    @Nullable
    public static Component give(LivingEntity target, ItemStack paper, boolean returnable) {
        if (target.level().isClientSide || !target.isAlive() || !(paper.getItem() instanceof JsonTraitPaperItem))
            return null;
        CompoundTag tag = ItemEnchantments.sanitize(StackData.getTag(paper));
        Enchantment enchantment = ItemEnchantments.resolve(tag);
        if (enchantment == null) return null;
        ListTag list = sheets(target);
        if (list.size() >= MAX) return null;
        String id = tag.getString(TAG_ITEM_ENCH_ID);
        for (int i = 0; i < list.size(); ++i) {
            CompoundTag other = list.getCompound(i).getCompound("paper");
            if (id.equals(other.getString(TAG_ITEM_ENCH_ID)) || ItemEnchantments.resolve(other) == enchantment)
                return null;
        }
        Component name = net.minecraft.world.item.enchantment.Enchantment.getFullname(com.abovethememe.port.Port.enchantments().wrapAsHolder(enchantment), tag.getInt(TAG_ITEM_ENCH_LVL));
        CompoundTag sheet = new CompoundTag();
        sheet.putUUID("token", UUID.randomUUID());
        sheet.putBoolean("returnable", returnable);
        sheet.put("paper", tag);
        list.add(sheet);
        target.getPersistentData().put(STORED, list);
        return name;
    }

    public static Map<Enchantment, Integer> active(@Nullable LivingEntity target) {
        if (target == null || !hasAny(target)) return Map.of();
        ListTag list = sheets(target);
        Map<Enchantment, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(MAX, list.size()); ++i) {
            CompoundTag paper = list.getCompound(i).getCompound("paper");
            Enchantment enchantment = ItemEnchantments.resolve(paper);
            if (enchantment != null) result.merge(enchantment, Math.min(255, paper.getInt(TAG_ITEM_ENCH_LVL)), Math::max);
        }
        return Collections.unmodifiableMap(result);
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> entries(LivingEntity target) {
        if (!hasAny(target)) return List.of();
        ListTag list = sheets(target);
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX, list.size()); ++i) {
            CompoundTag sheet = list.getCompound(i);
            if (!sheet.hasUUID("token")) continue;
            CompoundTag paper = sheet.getCompound("paper");
            Enchantment enchantment = ItemEnchantments.resolve(paper);
            String id = paper.getString(TAG_ITEM_ENCH_ID);
            int level = paper.getInt(TAG_ITEM_ENCH_LVL);
            String label = enchantment != null ? net.minecraft.world.item.enchantment.Enchantment.getFullname(com.abovethememe.port.Port.enchantments().wrapAsHolder(enchantment), level).getString()
                    : id + " " + level + " 级（未加载）";
            String detail = sheet.getBoolean("returnable") ? "切下取回附魔原纸，保留等级。"
                    : "创造模式印记，切下只会清除。";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_SELF_BORROWED,
                    0, PREFIX + sheet.getUUID("token"), "[已赋予附魔] " + label, detail + " " + id, false));
        }
        return entries;
    }

    /** Remove the selected grant before handing out loot. A stale request cannot peel a newly
     * installed sheet, even if it has the same registry id, level and custom data. */
    static ItemStack take(LivingEntity target, String key) {
        if (target.level().isClientSide || !hasAny(target) || !target.isAlive()) return ItemStack.EMPTY;
        ListTag list = sheets(target);
        for (int i = 0; i < list.size(); ++i) {
            CompoundTag sheet = list.getCompound(i);
            if (!sheet.hasUUID("token") || !key.equals(PREFIX + sheet.getUUID("token"))) continue;
            ItemStack paper = ItemStack.EMPTY;
            if (sheet.getBoolean("returnable")) {
                CompoundTag tag = ItemEnchantments.sanitize(sheet.getCompound("paper"));
                if (tag.isEmpty()) return ItemStack.EMPTY;
                paper = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
                StackData.setTag(paper, tag);
            }
            list.remove(i);
            if (list.isEmpty()) target.getPersistentData().remove(STORED);
            return paper;
        }
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        var old = event.getOriginal();
        var next = event.getEntity();
        if (old == next || next.level().isClientSide || !hasAny(old)
                || old.getPersistentData() == next.getPersistentData()) return;
        // Replace any copy already made by Forge during respawn or return from the End.
        next.getPersistentData().put(STORED, sheets(old).copy());
        old.getPersistentData().remove(STORED);
    }
}

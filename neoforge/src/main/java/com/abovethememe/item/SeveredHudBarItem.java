package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Physicalized player HUD / Mode / Inventory item
 * (Hunger Bar, Air Bar, Experience Bar, Hotbar Pocket Slot, Player GameMode, 27-Slot Backpack, Full 9-Slot Hotbar).
 * Can be stitched back to self or offensively pasted onto players/mobs.
 */
public class SeveredHudBarItem extends Item {

    public static final String TYPE_HUNGER = "hunger";
    public static final String TYPE_AIR = "air";
    public static final String TYPE_XP = "xp";
    public static final String TYPE_HOTBAR_SLOT = "hotbar_slot";
    public static final String TYPE_GAMEMODE = "gamemode";
    public static final String TYPE_BACKPACK = "backpack";
    public static final String TYPE_HOTBAR_ALL = "hotbar_all";

    public static final String TAG_HUD_TYPE = "hud_type";
    public static final String TAG_SOURCE_NAME = "source_name";
    public static final String TAG_FOOD_LEVEL = "food_level";
    public static final String TAG_AIR_SUPPLY = "air_supply";
    public static final String TAG_XP_TOTAL = "xp_total";
    public static final String TAG_XP_TOTAL_LONG = "xp_total_long";
    public static final String TAG_XP_LEVEL = "xp_level";
    public static final String TAG_SLOT_INDEX = "slot_index";
    public static final String TAG_SLOT_ITEM = "slot_item";
    public static final String TAG_OWNER_UUID = "owner_uuid";
    public static final String TAG_GAMEMODE = "gamemode_id";
    public static final String TAG_PACKED_ITEMS = "packed_items";

    public SeveredHudBarItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());
    }

    public static ItemStack createHunger(String sourceName, int foodLevel) {
        ItemStack s = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HUD_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(s);
        tag.putString(TAG_HUD_TYPE, TYPE_HUNGER);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.putInt(TAG_FOOD_LEVEL, Math.max(0, Math.min(20, foodLevel)));
        return s;
    }

    public static ItemStack createAir(String sourceName, int airSupply) {
        ItemStack s = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HUD_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(s);
        tag.putString(TAG_HUD_TYPE, TYPE_AIR);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.putInt(TAG_AIR_SUPPLY, Math.max(0, Math.min(300, airSupply)));
        return s;
    }

    public static ItemStack createXp(String sourceName, int xpLevel, long xpTotal) {
        ItemStack s = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HUD_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(s);
        tag.putString(TAG_HUD_TYPE, TYPE_XP);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.putInt(TAG_XP_LEVEL, Math.max(0, xpLevel));
        long safeTotal = Math.max(0L, xpTotal);
        tag.putLong(TAG_XP_TOTAL_LONG, safeTotal);
        tag.putInt(TAG_XP_TOTAL, safeTotal > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) safeTotal);
        return s;
    }

    public static ItemStack createHotbarSlot(String sourceName, int slotIndex, ItemStack contained) {
        ItemStack s = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HUD_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(s);
        tag.putString(TAG_HUD_TYPE, TYPE_HOTBAR_SLOT);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.putInt(TAG_SLOT_INDEX, Math.max(0, Math.min(8, slotIndex)));
        if (contained != null && !contained.isEmpty()) {
            CompoundTag itemTag = StackData.save(contained, new CompoundTag());
            tag.put(TAG_SLOT_ITEM, itemTag);
        }
        return s;
    }

    public static ItemStack createGameMode(String sourceName, GameType mode) {
        ItemStack s = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HUD_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(s);
        tag.putString(TAG_HUD_TYPE, TYPE_GAMEMODE);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.putString(TAG_GAMEMODE, (mode == null ? GameType.SURVIVAL : mode).getName());
        return s;
    }

    public static ItemStack createBackpack(String sourceName, ListTag packedItems) {
        ItemStack s = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HUD_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(s);
        tag.putString(TAG_HUD_TYPE, TYPE_BACKPACK);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.put(TAG_PACKED_ITEMS, packedItems == null ? new ListTag() : packedItems);
        return s;
    }

    public static ItemStack createHotbarAll(String sourceName, ListTag packedItems) {
        ItemStack s = new ItemStack(com.abovethememe.registry.ModItems.SEVERED_HUD_BAR.get());
        CompoundTag tag = StackData.getOrCreateTag(s);
        tag.putString(TAG_HUD_TYPE, TYPE_HOTBAR_ALL);
        tag.putString(TAG_SOURCE_NAME, sourceName == null ? "" : sourceName);
        tag.put(TAG_PACKED_ITEMS, packedItems == null ? new ListTag() : packedItems);
        return s;
    }

    public static String getHudType(ItemStack stack) {
        return StackData.hasTag(stack) ? StackData.getTag(stack).getString(TAG_HUD_TYPE) : TYPE_HUNGER;
    }

    public static String formatGameModeChinese(String modeName) {
        if (modeName == null) return "生存模式";
        return switch (modeName.toLowerCase(Locale.ROOT)) {
            case "creative" -> "创造模式";
            case "adventure" -> "冒险模式";
            case "spectator" -> "旁观模式";
            default -> "生存模式";
        };
    }

    @Override
    public Component getName(ItemStack stack) {
        String type = getHudType(stack);
        CompoundTag tag = StackData.getTag(stack);
        String src = tag != null ? tag.getString(TAG_SOURCE_NAME) : "";
        String prefix = src.isEmpty() ? "" : (src + " 的 ");
        return switch (type) {
            case TYPE_AIR -> Component.literal(prefix + "实体化氧气条 (" + (tag != null ? tag.getInt(TAG_AIR_SUPPLY) : 300) + "/300)");
            case TYPE_XP -> Component.literal(prefix + "实体化经验条 (Lv." + (tag != null ? tag.getInt(TAG_XP_LEVEL) : 0) + ")");
            case TYPE_HOTBAR_SLOT -> {
                int slot = tag != null ? tag.getInt(TAG_SLOT_INDEX) + 1 : 9;
                ItemStack inside = tag != null && tag.contains(TAG_SLOT_ITEM) ? StackData.load(tag.getCompound(TAG_SLOT_ITEM)) : ItemStack.EMPTY;
                yield Component.literal(prefix + "实体化快捷栏格 #" + slot
                        + (inside.isEmpty() ? "" : (" [" + inside.getHoverName().getString() + "]")));
            }
            case TYPE_GAMEMODE -> {
                String mode = tag != null ? tag.getString(TAG_GAMEMODE) : "survival";
                yield Component.literal(prefix + "实体化【" + formatGameModeChinese(mode) + "】核心");
            }
            case TYPE_BACKPACK -> {
                int cnt = tag != null ? tag.getList(TAG_PACKED_ITEMS, Tag.TAG_COMPOUND).size() : 0;
                yield Component.literal(prefix + "实体化主背包 (27格 · 含 " + cnt + " 叠物品)");
            }
            case TYPE_HOTBAR_ALL -> {
                int cnt = tag != null ? tag.getList(TAG_PACKED_ITEMS, Tag.TAG_COMPOUND).size() : 0;
                yield Component.literal(prefix + "实体化整条物品栏 (9格 · 含 " + cnt + " 叠物品)");
            }
            default -> Component.literal(prefix + "实体化饥饿条 (" + (tag != null ? tag.getInt(TAG_FOOD_LEVEL) : 20) + "/20)");
        };
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        CompoundTag tag = StackData.getTag(stack);
        if (tag == null) {
            return 13;
        }
        float ratio = switch (getHudType(stack)) {
            case TYPE_AIR -> tag.getInt(TAG_AIR_SUPPLY) / 300.0f;
            case TYPE_XP -> Math.min(1.0f, Math.max(0.15f, tag.getInt(TAG_XP_LEVEL) / 30.0f));
            case TYPE_HOTBAR_SLOT -> tag.contains(TAG_SLOT_ITEM) ? 1.0f : 0.35f;
            case TYPE_GAMEMODE -> 1.0f;
            case TYPE_BACKPACK -> Math.max(0.2f, tag.getList(TAG_PACKED_ITEMS, Tag.TAG_COMPOUND).size() / 27.0f);
            case TYPE_HOTBAR_ALL -> Math.max(0.2f, tag.getList(TAG_PACKED_ITEMS, Tag.TAG_COMPOUND).size() / 9.0f);
            default -> tag.getInt(TAG_FOOD_LEVEL) / 20.0f;
        };
        return Math.max(1, Math.min(13, Math.round(13.0f * ratio)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return switch (getHudType(stack)) {
            case TYPE_AIR -> 0x44CCFF;
            case TYPE_XP -> 0x66FF44;
            case TYPE_HOTBAR_SLOT -> 0xCC77FF;
            case TYPE_GAMEMODE -> 0xFF55BB;
            case TYPE_BACKPACK -> 0xFFAA44;
            case TYPE_HOTBAR_ALL -> 0x9966FF;
            default -> 0xEE9933;
        };
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (HudConceptHandler.applyHudItemToSelf(sl, sp, stack)) {
            String type = getHudType(stack);
            boolean hasStoredPayload = TYPE_XP.equals(type) || TYPE_HOTBAR_SLOT.equals(type)
                    || TYPE_GAMEMODE.equals(type) || TYPE_BACKPACK.equals(type) || TYPE_HOTBAR_ALL.equals(type);
            if (!sp.isCreative() || hasStoredPayload) {
                stack.shrink(1);
            }
            return InteractionResultHolder.success(stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide || !(player.level() instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        if (HudConceptHandler.applyHudItemToTarget(sl, sp, target, stack)) {
            String type = getHudType(stack);
            boolean hasStoredPayload = TYPE_XP.equals(type) || TYPE_HOTBAR_SLOT.equals(type)
                    || TYPE_GAMEMODE.equals(type) || TYPE_BACKPACK.equals(type) || TYPE_HOTBAR_ALL.equals(type);
            if (!sp.isCreative() || hasStoredPayload) {
                stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
        sp.displayClientMessage(Component.literal("✦ 无法将该规则条贴给该目标！").withStyle(ChatFormatting.RED), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        String type = getHudType(stack);
        switch (type) {
            case TYPE_AIR -> {
                tooltip.add(Component.literal("✦ 右键：拼回自身氧气条").withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("✦ 对生物右键：将「旱地窒息状态」强贴给目标").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            case TYPE_XP -> {
                tooltip.add(Component.literal("✦ 右键：拼回自身经验条并返还储存的经验").withStyle(ChatFormatting.GREEN));
                tooltip.add(Component.literal("✦ 对生物右键：经验过载引爆造成巨额概念冲击").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            case TYPE_HOTBAR_SLOT -> {
                tooltip.add(Component.literal("✦ 右键：将切下的快捷栏格与格子内物品缝回快捷栏").withStyle(ChatFormatting.LIGHT_PURPLE));
                tooltip.add(Component.literal("✦ 也可直接收进箱子当做可携带的口袋格").withStyle(ChatFormatting.GRAY));
            }
            case TYPE_GAMEMODE -> {
                String mode = StackData.hasTag(stack) ? StackData.getTag(stack).getString(TAG_GAMEMODE) : "survival";
                tooltip.add(Component.literal("✦ 右键自己：强制切换并恢复【" + formatGameModeChinese(mode) + "】").withStyle(ChatFormatting.LIGHT_PURPLE));
                tooltip.add(Component.literal("✦ 对生物/玩家右键：把该游戏模式规律强贴给目标（创造飞免 / 旁观穿墙虚化 / 冒险禁拆）").withStyle(ChatFormatting.GOLD));
            }
            case TYPE_BACKPACK -> {
                tooltip.add(Component.literal("✦ 便携封存着整片 27 格主背包空间！").withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.literal("✦ 右键：拼回全部 27 格主背包并恢复其中所有物品").withStyle(ChatFormatting.AQUA));
            }
            case TYPE_HOTBAR_ALL -> {
                tooltip.add(Component.literal("✦ 便携封存着整条 9 格快捷物品栏！").withStyle(ChatFormatting.LIGHT_PURPLE));
                tooltip.add(Component.literal("✦ 持于手中右键：将整条快捷栏与其中物品缝回身体").withStyle(ChatFormatting.AQUA));
            }
            default -> {
                tooltip.add(Component.literal("✦ 右键：拼回自身饥饿条并恢复对应饱食度").withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.literal("✦ 对生物右键：贴上「极度饥饿溃蚀」（对玩家同步猛掉饱食度）").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
        tooltip.add(Component.literal("✦ 潜行对玩家右键：悄悄缝还给对方（无声无粒子，对方无察觉）").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("[" + AboveTheMemeMod.MOD_ID + " · HUD 概念裁切物]").withStyle(ChatFormatting.DARK_GRAY));
    }
}

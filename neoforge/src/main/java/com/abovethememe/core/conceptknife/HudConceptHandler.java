package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.SeveredHudBarItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.util.Locale;

/**
 * Handles #14 HUD Bar, Player GameMode, 27-Slot Backpack, and Full 9-Slot Hotbar physicalization & enforcement.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class HudConceptHandler {

    public static final String KEY_HUD_HUNGER = "hud:hunger";
    public static final String KEY_HUD_AIR = "hud:air";
    public static final String KEY_HUD_XP = "hud:xp";
    public static final String KEY_HUD_HOTBAR_SLOT = "hud:hotbar_slot";
    public static final String KEY_HUD_GAMEMODE = "hud:gamemode";
    public static final String KEY_HUD_BACKPACK = "hud:backpack";
    public static final String KEY_HUD_HOTBAR_ALL = "hud:hotbar_all";
    public static final String PREFIX_SLOT = "hud:slot:";
    public static final String[] SLOT_KEYS = {
            "hud:slot:0", "hud:slot:1", "hud:slot:2",
            "hud:slot:3", "hud:slot:4", "hud:slot:5",
            "hud:slot:6", "hud:slot:7", "hud:slot:8"
    };
    private static final String TAG_HUD_OFFENSE_CD = "abovethememe:hud_offense_cd";
    public static final String TAG_MOB_GAMEMODE = "abovethememe:mob_gamemode";
    public static final String TAG_MOB_GAMEMODE_UNTIL = "abovethememe:mob_gamemode_until";
    public static final String TAG_GAMEMODE_CORE_SPECTATOR = "abovethememe:gamemode_core_spectator";

    static final String CUT_CREATIVE = "abovethememe:cut_creative";
    private static final ThreadLocal<Boolean> INTERNAL_GAMEMODE_CHANGE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private HudConceptHandler() {
    }

    public static boolean isInternalGameModeChange() {
        return INTERNAL_GAMEMODE_CHANGE.get();
    }

    public static boolean isHungerSevered(LivingEntity entity) {
        return SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredKey(KEY_HUD_HUNGER)).orElse(false);
    }

    public static boolean isAirSevered(LivingEntity entity) {
        return SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredKey(KEY_HUD_AIR)).orElse(false);
    }

    public static boolean isXpSevered(LivingEntity entity) {
        return SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredKey(KEY_HUD_XP)).orElse(false);
    }

    public static boolean isGameModeSevered(LivingEntity entity) {
        return SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredKey(KEY_HUD_GAMEMODE)).orElse(false);
    }

    public static boolean isBackpackSevered(LivingEntity entity) {
        return SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredKey(KEY_HUD_BACKPACK)).orElse(false);
    }

    public static boolean isHotbarAllSevered(LivingEntity entity) {
        return SeveredCapabilityProvider.get(entity).map(c -> c.hasSeveredKey(KEY_HUD_HOTBAR_ALL)).orElse(false);
    }

    public static boolean isSlotSevered(ISeveredCapability cap, int slotIdx) {
        return cap != null && slotIdx >= 0 && slotIdx < 9
                && (cap.hasSeveredKey(KEY_HUD_HOTBAR_ALL) || cap.hasSeveredKey(SLOT_KEYS[slotIdx]));
    }

    public static boolean isInventorySlotSevered(@Nullable Player player, int invSlotIndex) {
        if (player == null) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null) {
            return false;
        }
        if (invSlotIndex >= 0 && invSlotIndex < 9) {
            return isSlotSevered(cap, invSlotIndex);
        }
        if (invSlotIndex >= 9 && invSlotIndex < 36) {
            return cap.hasSeveredKey(KEY_HUD_BACKPACK);
        }
        return false;
    }

    private static boolean isProtectedItem(ItemStack st) {
        return st.getItem() instanceof ConceptKnifeItem
                || st.getItem() instanceof AuthorBrushItem
                || st.getItem() instanceof SeveredHudBarItem
                || ConceptBladeAttachment.isAttached(st);
    }

    private static int countRemainingUnseveredSlots(ISeveredCapability cap) {
        if (cap != null && cap.hasSeveredKey(KEY_HUD_HOTBAR_ALL)) {
            return 0;
        }
        int remaining = 0;
        for (int s = 0; s < 9; s++) {
            if (!isSlotSevered(cap, s)) {
                remaining++;
            }
        }
        return remaining;
    }

    public static int findNextSeverableHotbarSlot(ServerPlayer sp, ISeveredCapability cap) {
        if (countRemainingUnseveredSlots(cap) <= 1) {
            return -1;
        }
        Inventory inv = sp.getInventory();
        for (int s = 8; s >= 0; s--) {
            if (!isSlotSevered(cap, s)) {
                ItemStack st = inv.getItem(s);
                if (!isProtectedItem(st)) {
                    return s;
                }
            }
        }
        return -1;
    }

    private static final int MAX_SAFE_XP_LEVEL = 100_000_000;
    private static final long MAX_SAFE_XP_TOTAL = (9L * MAX_SAFE_XP_LEVEL * MAX_SAFE_XP_LEVEL - 325L * MAX_SAFE_XP_LEVEL) / 2L + 2220L;

    public static long totalXpForLevel(int level) {
        long l = Math.max(0L, Math.min((long) MAX_SAFE_XP_LEVEL, (long) level));
        if (l <= 16L) return l * l + 6L * l;
        if (l <= 31L) return (5L * l * l - 81L * l) / 2L + 360L;
        return (9L * l * l - 325L * l) / 2L + 2220L;
    }

    public static int levelFromTotalXp(long xp) {
        if (xp <= 0L) return 0;
        long safeXp = Math.min(xp, MAX_SAFE_XP_TOTAL);
        long est;
        if (safeXp < 352L) est = (long) Math.floor(Math.sqrt(safeXp + 9.0)) - 3L;
        else if (safeXp < 1507L) est = (long) Math.floor((81.0 + Math.sqrt(40.0 * safeXp - 7839.0)) / 10.0);
        else est = (long) Math.floor((325.0 + Math.sqrt(Math.max(0.0, 72.0 * safeXp - 54215.0))) / 18.0);
        int lvl = (int) Math.max(0L, Math.min((long) MAX_SAFE_XP_LEVEL - 1L, est));
        while (lvl > 0 && totalXpForLevel(lvl) > safeXp) lvl--;
        while (lvl < MAX_SAFE_XP_LEVEL && totalXpForLevel(lvl + 1) <= safeXp) lvl++;
        return lvl;
    }

    public static long computeExactPlayerXpPointsLong(ServerPlayer sp) {
        long base = totalXpForLevel(sp.experienceLevel);
        long partial = Math.round(sp.experienceProgress * (double) Math.max(1, sp.getXpNeededForNextLevel()));
        if (partial < 0L) partial = 0L;
        return base > MAX_SAFE_XP_TOTAL - partial ? MAX_SAFE_XP_TOTAL : (base + partial);
    }

    public static int computeExactPlayerXpPoints(ServerPlayer sp) {
        long total = computeExactPlayerXpPointsLong(sp);
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    private static void unlockOwnerKeyIfDifferent(ServerLevel sl, ItemStack stack, String hudKey, java.util.UUID actorUuid) {
        unlockOwnerKey(sl, stack, hudKey, actorUuid, false);
    }

    private static void unlockOwnerKeyAlways(ServerLevel sl, ItemStack stack, String hudKey) {
        unlockOwnerKey(sl, stack, hudKey, null, true);
    }

    private static void unlockOwnerKey(ServerLevel sl, ItemStack stack, String hudKey,
                                       @Nullable java.util.UUID actorUuid, boolean forceUnlock) {
        CompoundTag tag = StackData.getTag(stack);
        if (tag == null || !tag.hasUUID(SeveredHudBarItem.TAG_OWNER_UUID)) {
            return;
        }
        java.util.UUID ownerId = tag.getUUID(SeveredHudBarItem.TAG_OWNER_UUID);
        if (!forceUnlock && ownerId.equals(actorUuid)) {
            return;
        }
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(ownerId);
        if (owner != null) {
            SeveredCapabilityProvider.get(owner).ifPresent(ocap -> {
                if (ocap.getSeveredKeys().remove(hudKey)) {
                    if (KEY_HUD_GAMEMODE.equals(hudKey)) forgetModeCut(owner);
                    ConceptKnifeDispatcher.syncAndPersist(owner, ocap);
                }
            });
        } else {
            WorldConceptSavedData.get(sl.getServer()).addPendingHudUnlock(ownerId, hudKey);
        }
    }

    public static ItemStack severHudTrait(ServerLevel sl, ServerPlayer sp, ISeveredCapability cap, String key) {
        if (KEY_HUD_HUNGER.equals(key)) {
            if (cap.hasSeveredKey(KEY_HUD_HUNGER)) return ItemStack.EMPTY;
            int food = sp.getFoodData().getFoodLevel();
            sp.getFoodData().setExhaustion(0.0f);
            cap.addSeveredKey(KEY_HUD_HUNGER);
            ConceptKnifeDispatcher.syncAndPersist(sp, cap);
            ConceptSight.tell(sp, Component.literal("✦ 已切下「饥饿条」！饱食度与自然回血彻底冻结。")
                    .withStyle(ChatFormatting.GOLD), true);
            ItemStack item = SeveredHudBarItem.createHunger(sp.getDisplayName().getString(), food);
            StackData.getOrCreateTag(item).putUUID(SeveredHudBarItem.TAG_OWNER_UUID, sp.getUUID());
            return item;
        }
        if (KEY_HUD_AIR.equals(key)) {
            if (cap.hasSeveredKey(KEY_HUD_AIR)) return ItemStack.EMPTY;
            int air = sp.getAirSupply();
            cap.addSeveredKey(KEY_HUD_AIR);
            sp.setAirSupply(sp.getMaxAirSupply());
            ConceptKnifeDispatcher.syncAndPersist(sp, cap);
            ConceptSight.tell(sp, Component.literal("✦ 已切下「氧气条」！水下不再产生窒息读条。")
                    .withStyle(ChatFormatting.AQUA), true);
            ItemStack item = SeveredHudBarItem.createAir(sp.getDisplayName().getString(), air);
            StackData.getOrCreateTag(item).putUUID(SeveredHudBarItem.TAG_OWNER_UUID, sp.getUUID());
            return item;
        }
        if (KEY_HUD_XP.equals(key)) {
            if (cap.hasSeveredKey(KEY_HUD_XP)) return ItemStack.EMPTY;
            int lvl = sp.experienceLevel;
            long total = computeExactPlayerXpPointsLong(sp);
            sp.setExperienceLevels(0);
            sp.setExperiencePoints(0);
            sp.totalExperience = 0;
            cap.addSeveredKey(KEY_HUD_XP);
            ConceptKnifeDispatcher.syncAndPersist(sp, cap);
            ConceptSight.tell(sp, Component.literal("✦ 已切下「经验条」（Lv." + lvl + "）封存进物品！")
                    .withStyle(ChatFormatting.GREEN), true);
            ItemStack item = SeveredHudBarItem.createXp(sp.getDisplayName().getString(), lvl, total);
            StackData.getOrCreateTag(item).putUUID(SeveredHudBarItem.TAG_OWNER_UUID, sp.getUUID());
            return item;
        }
        if (KEY_HUD_GAMEMODE.equals(key)) {
            if (cap.hasSeveredKey(KEY_HUD_GAMEMODE)) return ItemStack.EMPTY;
            GameType original = sp.gameMode.getGameModeForPlayer();
            cap.addSeveredKey(KEY_HUD_GAMEMODE);
            rememberModeCut(sp, original == GameType.CREATIVE)
                    .putString(PlayerTraitRespawn.CUT_MODE, original.getName());
            enforceModeCut(sp);
            ConceptKnifeDispatcher.syncAndPersist(sp, cap);
            ConceptSight.tell(sp, Component.literal("✦ 「" + SeveredHudBarItem.formatGameModeChinese(original.getName())
                            + (original == GameType.CREATIVE ? "」已切下，现为生存模式。" : "」已切下，现为冒险模式。"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            ItemStack item = SeveredHudBarItem.createGameMode(sp.getDisplayName().getString(), original);
            StackData.getOrCreateTag(item).putUUID(SeveredHudBarItem.TAG_OWNER_UUID, sp.getUUID());
            return item;
        }
        if (KEY_HUD_BACKPACK.equals(key)) {
            if (cap.hasSeveredKey(KEY_HUD_BACKPACK)) return ItemStack.EMPTY;
            ListTag packed = packInventoryRange(sl, sp, cap, 9, 36, 96 * 1024, false);
            cap.addSeveredKey(KEY_HUD_BACKPACK);
            ConceptKnifeDispatcher.syncAndPersist(sp, cap);
            ConceptSight.tell(sp, Component.literal("✦ 已整片切下「27格主背包」封存入随身空间！背包格位已物理锁死。")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            ItemStack item = SeveredHudBarItem.createBackpack(sp.getDisplayName().getString(), packed);
            StackData.getOrCreateTag(item).putUUID(SeveredHudBarItem.TAG_OWNER_UUID, sp.getUUID());
            return item;
        }
        if (KEY_HUD_HOTBAR_ALL.equals(key)) {
            if (cap.hasSeveredKey(KEY_HUD_HOTBAR_ALL)) return ItemStack.EMPTY;
            ListTag packed = packInventoryRange(sl, sp, cap, 0, 9, 64 * 1024, true);
            cap.addSeveredKey(KEY_HUD_HOTBAR_ALL);
            ConceptKnifeDispatcher.syncAndPersist(sp, cap);
            ConceptSight.tell(sp, Component.literal("✦ 已整条切下「9格快捷物品栏」！请从副手/背包右键缝回。")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            ItemStack item = SeveredHudBarItem.createHotbarAll(sp.getDisplayName().getString(), packed);
            StackData.getOrCreateTag(item).putUUID(SeveredHudBarItem.TAG_OWNER_UUID, sp.getUUID());
            return item;
        }
        if (KEY_HUD_HOTBAR_SLOT.equals(key) || key.startsWith(PREFIX_SLOT)) {
            if (countRemainingUnseveredSlots(cap) <= 1) return ItemStack.EMPTY;
            int slotIdx = -1;
            if (key.startsWith(PREFIX_SLOT)) {
                try {
                    slotIdx = Integer.parseInt(key.substring(PREFIX_SLOT.length()));
                } catch (NumberFormatException ignored) {
                }
            } else {
                slotIdx = findNextSeverableHotbarSlot(sp, cap);
            }
            if (slotIdx < 0 || slotIdx > 8 || isSlotSevered(cap, slotIdx)) return ItemStack.EMPTY;
            ItemStack inside = sp.getInventory().getItem(slotIdx);
            if (isProtectedItem(inside)) return ItemStack.EMPTY;
            if (!inside.isEmpty()) {
                try {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    NbtIo.writeCompressed(StackData.save(inside, new CompoundTag()), baos);
                    if (baos.size() > 32 * 1024) {
                        sp.displayClientMessage(Component.literal("✦ 该格内物品嵌套数据过大 (>32KB)，拒绝封入口袋格。")
                                .withStyle(ChatFormatting.RED), true);
                        return ItemStack.EMPTY;
                    }
                } catch (Exception ex) {
                    return ItemStack.EMPTY;
                }
            }
            ItemStack extracted = inside.isEmpty() ? ItemStack.EMPTY : inside.copy();
            sp.getInventory().setItem(slotIdx, ItemStack.EMPTY);
            cap.addSeveredKey(PREFIX_SLOT + slotIdx);
            ConceptKnifeDispatcher.syncAndPersist(sp, cap);
            ConceptSight.tell(sp, Component.literal("✦ 已切下快捷栏第 #" + (slotIdx + 1) + " 格做成便携口袋！")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            ItemStack item = SeveredHudBarItem.createHotbarSlot(sp.getDisplayName().getString(), slotIdx, extracted);
            StackData.getOrCreateTag(item).putUUID(SeveredHudBarItem.TAG_OWNER_UUID, sp.getUUID());
            return item;
        }
        return ItemStack.EMPTY;
    }

    private static ListTag packInventoryRange(ServerLevel sl, ServerPlayer sp, ISeveredCapability cap,
                                              int startSlot, int endSlot, int maxBytes, boolean isHotbar) {
        Inventory inv = sp.getInventory();
        ListTag packed = new ListTag();
        int runningBytes = 0;
        for (int s = startSlot; s < endSlot; s++) {
            ItemStack st = inv.getItem(s);
            if (st.isEmpty()) continue;
            if (isProtectedItem(st)) {
                inv.setItem(s, ItemStack.EMPTY);
                relocateOutOfSeveredRange(sl, sp, cap, st, isHotbar);
                continue;
            }
            CompoundTag itemTag = StackData.save(st, new CompoundTag());
            int estBytes = 0;
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                NbtIo.writeCompressed(itemTag, baos);
                estBytes = baos.size();
            } catch (Exception ignored) {
            }
            if (runningBytes + estBytes > maxBytes) {
                inv.setItem(s, ItemStack.EMPTY);
                sp.drop(st, false);
                continue;
            }
            runningBytes += estBytes;
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", s);
            entry.put("Item", itemTag);
            packed.add(entry);
            inv.setItem(s, ItemStack.EMPTY);
        }
        return packed;
    }

    private static void relocateOutOfSeveredRange(ServerLevel sl, ServerPlayer sp, ISeveredCapability cap,
                                                  ItemStack st, boolean avoidingHotbar) {
        Inventory inv = sp.getInventory();
        if (avoidingHotbar) {
            if (!cap.hasSeveredKey(KEY_HUD_BACKPACK)) {
                for (int dst = 9; dst < 36; dst++) {
                    if (inv.getItem(dst).isEmpty()) {
                        inv.setItem(dst, st);
                        return;
                    }
                }
            }
            if (sp.getOffhandItem().isEmpty()) {
                sp.setItemInHand(InteractionHand.OFF_HAND, st);
                return;
            }
        } else {
            if (!cap.hasSeveredKey(KEY_HUD_HOTBAR_ALL)) {
                for (int dst = 0; dst < 9; dst++) {
                    if (!isSlotSevered(cap, dst) && inv.getItem(dst).isEmpty()) {
                        inv.setItem(dst, st);
                        return;
                    }
                }
            }
        }
        ItemEntity drop = new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), st);
        drop.setPickUpDelay(10);
        sl.addFreshEntity(drop);
    }

    private static CompoundTag rememberModeCut(ServerPlayer sp, boolean creative) {
        var root = sp.getPersistentData();
        var saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        saved.putBoolean(CUT_CREATIVE, creative);
        root.put(Player.PERSISTED_NBT_TAG, saved);
        return saved;
    }

    public static void forgetModeCut(ServerPlayer sp) {
        var saved = sp.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        saved.remove(CUT_CREATIVE);
        saved.remove(PlayerTraitRespawn.CUT_MODE);
    }

    /** The card keeps the original mode. Only a cut from creative leaves normal survival gameplay. */
    public static void enforceModeCut(ServerPlayer sp) {
        var saved = sp.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        GameType current = sp.gameMode.getGameModeForPlayer();
        boolean creative = saved.getBoolean(CUT_CREATIVE);
        if (!saved.contains(CUT_CREATIVE)) {
            // Old cuts forced adventure. Vanilla can leave the previous mode unset,
            // so migrate an unidentified old cut to survival once, never to creative.
            var previous = sp.gameMode.getPreviousGameModeForPlayer();
            creative = current == GameType.CREATIVE || current == GameType.ADVENTURE
                    && (previous == null || previous == GameType.CREATIVE);
            rememberModeCut(sp, creative);
        }
        GameType fallback = creative ? GameType.SURVIVAL : GameType.ADVENTURE;
        if (current != fallback) {
            INTERNAL_GAMEMODE_CHANGE.set(Boolean.TRUE);
            try {
                sp.setGameMode(fallback);
            } finally {
                INTERNAL_GAMEMODE_CHANGE.set(Boolean.FALSE);
            }
        }
        // Vanilla already updated the abilities. Leave survival and other mods' bonuses alone.
        if (creative) return;

        boolean changed = false;
        if (sp.getAbilities().mayfly) { sp.getAbilities().mayfly = false; changed = true; }
        if (sp.getAbilities().flying) { sp.getAbilities().flying = false; changed = true; }
        if (sp.getAbilities().instabuild) { sp.getAbilities().instabuild = false; changed = true; }
        if (sp.getAbilities().invulnerable) { sp.getAbilities().invulnerable = false; changed = true; }
        if (sp.getAbilities().mayBuild) { sp.getAbilities().mayBuild = false; changed = true; }
        if (changed) {
            sp.onUpdateAbilities();
        }
    }

    public static boolean applyHudItemToSelf(ServerLevel sl, ServerPlayer sp, ItemStack stack) {
        return stitchHudItemToPlayer(sl, sp, stack, false);
    }

    public static boolean stitchHudItemToPlayer(ServerLevel sl, ServerPlayer sp, ItemStack stack, boolean stealth) {
        CompoundTag tag = StackData.getTag(stack);
        if (tag == null) return false;
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        if (cap == null) return false;

        String type = SeveredHudBarItem.getHudType(stack);
        switch (type) {
            case SeveredHudBarItem.TYPE_HUNGER -> {
                cap.getSeveredKeys().remove(KEY_HUD_HUNGER);
                unlockOwnerKeyIfDifferent(sl, stack, KEY_HUD_HUNGER, sp.getUUID());
                int food = tag.getInt(SeveredHudBarItem.TAG_FOOD_LEVEL);
                sp.getFoodData().setFoodLevel(Math.min(20, Math.max(sp.getFoodData().getFoodLevel(), food)));
                sp.getFoodData().setExhaustion(0.0f);
                if (!stealth) {
                    ConceptSight.tell(sp, Component.literal("✦ 已将「饥饿条」缝回身体！").withStyle(ChatFormatting.GOLD), true);
                }
            }
            case SeveredHudBarItem.TYPE_AIR -> {
                cap.getSeveredKeys().remove(KEY_HUD_AIR);
                unlockOwnerKeyIfDifferent(sl, stack, KEY_HUD_AIR, sp.getUUID());
                sp.setAirSupply(Math.max(100, tag.getInt(SeveredHudBarItem.TAG_AIR_SUPPLY)));
                if (!stealth) {
                    ConceptSight.tell(sp, Component.literal("✦ 已将「氧气条」缝回身体！").withStyle(ChatFormatting.AQUA), true);
                }
            }
            case SeveredHudBarItem.TYPE_XP -> {
                cap.getSeveredKeys().remove(KEY_HUD_XP);
                unlockOwnerKeyIfDifferent(sl, stack, KEY_HUD_XP, sp.getUUID());
                int lvl = tag.getInt(SeveredHudBarItem.TAG_XP_LEVEL);
                long total = tag.contains(SeveredHudBarItem.TAG_XP_TOTAL_LONG)
                        ? tag.getLong(SeveredHudBarItem.TAG_XP_TOTAL_LONG)
                        : Math.max(0L, tag.getInt(SeveredHudBarItem.TAG_XP_TOTAL));
                if (total > 0L) {
                    long cur = computeExactPlayerXpPointsLong(sp);
                    long clampedTotal = Math.min(total, MAX_SAFE_XP_TOTAL);
                    long combined = (cur > MAX_SAFE_XP_TOTAL - clampedTotal) ? MAX_SAFE_XP_TOTAL : (cur + clampedTotal);
                    int newLvl = levelFromTotalXp(combined);
                    int rem = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, combined - totalXpForLevel(newLvl)));
                    sp.setExperienceLevels(newLvl);
                    sp.setExperiencePoints(rem);
                    sp.totalExperience = combined > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) combined;
                }
                if (!stealth) {
                    ConceptSight.tell(sp, Component.literal("✦ 已将「经验条 (Lv." + lvl + ")」缝回身体！").withStyle(ChatFormatting.GREEN), true);
                }
            }
            case SeveredHudBarItem.TYPE_HOTBAR_SLOT -> {
                int slotIdx = Math.max(0, Math.min(8, tag.getInt(SeveredHudBarItem.TAG_SLOT_INDEX)));
                cap.getSeveredKeys().remove(SLOT_KEYS[slotIdx]);
                unlockOwnerKeyIfDifferent(sl, stack, SLOT_KEYS[slotIdx], sp.getUUID());
                if (tag.contains(SeveredHudBarItem.TAG_SLOT_ITEM)) {
                    ItemStack inside = StackData.load(tag.getCompound(SeveredHudBarItem.TAG_SLOT_ITEM));
                    if (!inside.isEmpty()) {
                        if (sp.getInventory().getItem(slotIdx).isEmpty()) {
                            sp.getInventory().setItem(slotIdx, inside);
                        } else if (!sp.getInventory().add(inside)) {
                            sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), inside));
                        }
                    }
                }
                if (!stealth) {
                    ConceptSight.tell(sp, Component.literal("✦ 已将快捷栏第 #" + (slotIdx + 1) + " 格与口袋物品缝回！")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
            }
            case SeveredHudBarItem.TYPE_GAMEMODE -> {
                String modeName = tag.getString(SeveredHudBarItem.TAG_GAMEMODE);
                GameType restored = GameType.byName(modeName, GameType.SURVIVAL);
                cap.getSeveredKeys().remove(KEY_HUD_GAMEMODE);
                forgetModeCut(sp);
                unlockOwnerKeyIfDifferent(sl, stack, KEY_HUD_GAMEMODE, sp.getUUID());
                INTERNAL_GAMEMODE_CHANGE.set(Boolean.TRUE);
                try {
                    sp.setGameMode(restored);
                } finally {
                    INTERNAL_GAMEMODE_CHANGE.set(Boolean.FALSE);
                }
                if (restored == GameType.SPECTATOR) {
                    sp.getPersistentData().putBoolean(TAG_GAMEMODE_CORE_SPECTATOR, true);
                } else {
                    sp.getPersistentData().remove(TAG_GAMEMODE_CORE_SPECTATOR);
                }
                if (!stealth) {
                    ConceptSight.tell(sp, Component.literal("✦ 已将【" + SeveredHudBarItem.formatGameModeChinese(restored.getName()) + "】缝回自身！")
                            .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
                }
            }
            case SeveredHudBarItem.TYPE_BACKPACK -> {
                cap.getSeveredKeys().remove(KEY_HUD_BACKPACK);
                unlockOwnerKeyIfDifferent(sl, stack, KEY_HUD_BACKPACK, sp.getUUID());
                unpackInventoryItems(sl, sp, tag.getList(SeveredHudBarItem.TAG_PACKED_ITEMS, Tag.TAG_COMPOUND));
                if (!stealth) {
                    ConceptSight.tell(sp, Component.literal("✦ 已将 27 格主背包与封存物品无缝拼回！")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
                }
            }
            case SeveredHudBarItem.TYPE_HOTBAR_ALL -> {
                cap.getSeveredKeys().remove(KEY_HUD_HOTBAR_ALL);
                for (String sk : SLOT_KEYS) cap.getSeveredKeys().remove(sk);
                unlockOwnerKeyIfDifferent(sl, stack, KEY_HUD_HOTBAR_ALL, sp.getUUID());
                unpackInventoryItems(sl, sp, tag.getList(SeveredHudBarItem.TAG_PACKED_ITEMS, Tag.TAG_COMPOUND));
                if (!stealth) {
                    ConceptSight.tell(sp, Component.literal("✦ 已将整条 9 格快捷物品栏缝回身体！")
                            .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
                }
            }
            default -> {
                return false;
            }
        }
        ConceptKnifeDispatcher.syncAndPersist(sp, cap);
        sp.inventoryMenu.broadcastChanges();
        if (!stealth) {
            ConceptSight.sound(sl, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.3f);
        }
        return true;
    }

    private static void unpackInventoryItems(ServerLevel sl, ServerPlayer sp, ListTag list) {
        Inventory inv = sp.getInventory();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            int slot = e.getInt("Slot");
            ItemStack item = StackData.load(e.getCompound("Item"));
            if (item.isEmpty()) continue;
            if (slot >= 0 && slot < 36 && inv.getItem(slot).isEmpty()) {
                inv.setItem(slot, item);
            } else if (!inv.add(item)) {
                sl.addFreshEntity(new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), item));
            }
        }
    }

    public static boolean applyHudItemToTarget(ServerLevel sl, ServerPlayer actor, LivingEntity target, ItemStack stack) {
        String type = SeveredHudBarItem.getHudType(stack);
        boolean canUnlockCoreSpectator = SeveredHudBarItem.TYPE_GAMEMODE.equals(type)
                && target instanceof ServerPlayer stp
                && stp.isSpectator()
                && (stp.getPersistentData().getBoolean(TAG_GAMEMODE_CORE_SPECTATOR)
                || SeveredCapabilityProvider.get(stp).map(c -> c.hasSeveredKey(KEY_HUD_GAMEMODE)).orElse(false));
        if (target instanceof ServerPlayer tp && (!tp.isSpectator() || canUnlockCoreSpectator)) {
            boolean isInventoryHud = SeveredHudBarItem.TYPE_BACKPACK.equals(type)
                    || SeveredHudBarItem.TYPE_HOTBAR_ALL.equals(type)
                    || SeveredHudBarItem.TYPE_HOTBAR_SLOT.equals(type);
            if (actor.isShiftKeyDown() || isInventoryHud) {
                if (stitchHudItemToPlayer(sl, tp, stack, true)) {
                    ConceptSight.tell(actor, Component.literal("✦ 已悄悄将「" + stack.getHoverName().getString()
                                    + "」缝还给「" + tp.getDisplayName().getString() + "」！（对方无察觉）")
                            .withStyle(ChatFormatting.AQUA), true);
                    return true;
                }
                return false;
            }
        }
        if (SeveredHudBarItem.TYPE_GAMEMODE.equals(type)) {
            if (!canUnlockCoreSpectator && !ConceptKnifeDispatcher.canConceptKnifeCut(actor, target)) {
                return false;
            }
            String modeName = StackData.hasTag(stack) ? StackData.getTag(stack).getString(SeveredHudBarItem.TAG_GAMEMODE) : "survival";
            if (target instanceof ServerPlayer tp) {
                unlockOwnerKeyAlways(sl, stack, KEY_HUD_GAMEMODE);
                GameType gt = GameType.byName(modeName, GameType.SURVIVAL);
                SeveredCapabilityProvider.get(tp).ifPresent(tcap -> {
                    tcap.getSeveredKeys().remove(KEY_HUD_GAMEMODE);
                    forgetModeCut(tp);
                    ConceptKnifeDispatcher.syncAndPersist(tp, tcap);
                });
                INTERNAL_GAMEMODE_CHANGE.set(Boolean.TRUE);
                try {
                    tp.setGameMode(gt);
                } finally {
                    INTERNAL_GAMEMODE_CHANGE.set(Boolean.FALSE);
                }
                if (gt == GameType.SPECTATOR) {
                    tp.getPersistentData().putBoolean(TAG_GAMEMODE_CORE_SPECTATOR, true);
                } else {
                    tp.getPersistentData().remove(TAG_GAMEMODE_CORE_SPECTATOR);
                }
            } else {
                CompoundTag pdata = target.getPersistentData();
                String low = modeName.toLowerCase(Locale.ROOT);
                if ("survival".equals(low)) {
                    clearMobGameMode(target);
                } else {
                    pdata.putString(TAG_MOB_GAMEMODE, low);
                    pdata.putLong(TAG_MOB_GAMEMODE_UNTIL, sl.getGameTime() + 600L);
                    applyImmediateMobGameMode(target, low);
                }
            }
            ConceptSight.particles(sl, ParticleTypes.ENCHANT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    22, 0.4, 0.5, 0.4, 0.12);
            ConceptSight.sound(sl, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.35f);
            ConceptSight.tell(actor, Component.literal("✦ 已将【" + SeveredHudBarItem.formatGameModeChinese(modeName)
                            + "】强行写入「" + target.getDisplayName().getString() + "」！").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        }

        if (!ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(target).orElse(null);
        if (cap == null) {
            return false;
        }
        String cdTag = TAG_HUD_OFFENSE_CD + "_" + type;
        long now = sl.getGameTime();
        if (!actor.isCreative() && now < actor.getPersistentData().getLong(cdTag)) {
            ConceptSight.tell(actor, Component.literal("✦ 该类型概念体液投掷冷却中，请稍候再试！").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        switch (type) {
            case SeveredHudBarItem.TYPE_HUNGER -> {
                unlockOwnerKeyAlways(sl, stack, KEY_HUD_HUNGER);
                cap.setStarvationDrainTicks(240);
                if (target instanceof ServerPlayer tp) {
                    tp.getFoodData().setFoodLevel(Math.max(0, tp.getFoodData().getFoodLevel() - 10));
                }
                ConceptSight.tell(actor, Component.literal("✦ 已对目标强贴「饥饿溃蚀」：目标进入持续饥饿掉血！")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            case SeveredHudBarItem.TYPE_AIR -> {
                unlockOwnerKeyAlways(sl, stack, KEY_HUD_AIR);
                cap.setDrySuffocateTicks(200);
                target.setAirSupply(0);
                ConceptSight.tell(actor, Component.literal("✦ 已对目标强贴「缺氧窒息状态」！")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            case SeveredHudBarItem.TYPE_XP -> {
                unlockOwnerKeyAlways(sl, stack, KEY_HUD_XP);
                CompoundTag tag = StackData.getTag(stack);
                int lvl = tag != null ? tag.getInt(SeveredHudBarItem.TAG_XP_LEVEL) : 0;
                float burstDmg = lvl <= 0 ? 2.0f : Math.max(8.0f, Math.min(80.0f, 8.0f + lvl * 1.5f));
                var xpSrc = sl.damageSources().indirectMagic(actor, actor);
                ModMechanicSeverHandler.executeConceptBypassHit(
                        target, xpSrc, burstDmg,
                        () -> target.hurt(xpSrc, burstDmg), true);
                ConceptSight.particles(sl, ParticleTypes.ENCHANT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                        28, 0.4, 0.5, 0.4, 0.15);
                ConceptSight.tell(actor, Component.literal("✦ 经验过载冲击对目标造成 " + String.format("%.1f", burstDmg) + " 点概念伤害！")
                        .withStyle(ChatFormatting.GREEN), true);
            }
            default -> {
                return false;
            }
        }
        if (!actor.isCreative()) {
            actor.getPersistentData().putLong(cdTag, now + 80L);
        }
        ConceptKnifeDispatcher.syncAndPersist(target, cap);
        ConceptSight.sound(sl, target.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.3f);
        return true;
    }

    private static void applyImmediateMobGameMode(LivingEntity target, String mode) {
        if ("spectator".equals(mode)) {
            target.noPhysics = true;
            target.setNoGravity(true);
            target.setInvisible(true);
            target.setInvulnerable(true);
            if (target instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        } else if ("creative".equals(mode)) {
            target.setNoGravity(true);
            target.setInvulnerable(true);
            target.setDeltaMovement(target.getDeltaMovement().x, 0.25, target.getDeltaMovement().z);
            target.hurtMarked = true;
        }
    }

    private static void clearMobGameMode(LivingEntity target) {
        CompoundTag pdata = target.getPersistentData();
        String prev = pdata.getString(TAG_MOB_GAMEMODE);
        pdata.remove(TAG_MOB_GAMEMODE);
        pdata.remove(TAG_MOB_GAMEMODE_UNTIL);
        if ("spectator".equals(prev) || "creative".equals(prev)) {
            target.noPhysics = false;
            target.setNoGravity(false);
            target.setInvisible(false);
            target.setInvulnerable(false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onXpPickup(PlayerXpEvent.PickupXp event) {
        if (!event.getEntity().level().isClientSide && isXpSevered(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItemPickup(ItemEntityPickupEvent.Pre event) {
        Player player = event.getPlayer();
        if (player.level().isClientSide) return;
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null || (!cap.hasSeveredKey(KEY_HUD_BACKPACK) && !cap.hasSeveredKey(KEY_HUD_HOTBAR_ALL)
                && countRemainingUnseveredSlots(cap) == 9)) {
            return;
        }
        ItemStack picking = event.getItemEntity().getItem();
        if (picking.isEmpty()) return;
        if (!canFitIntoUnseveredSlots(player, cap, picking)) {
            event.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
        }
    }

    private static boolean canFitIntoUnseveredSlots(Player player, ISeveredCapability cap, ItemStack picking) {
        Inventory inv = player.getInventory();
        for (int s = 0; s < 36; s++) {
            if (isInventorySlotSevered(player, s)) continue;
            ItemStack cur = inv.getItem(s);
            if (cur.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(cur, picking) && cur.getCount() < cur.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private static boolean blocksBuilding(Player player) {
        return player instanceof ServerPlayer sp && sp.gameMode.getGameModeForPlayer() == GameType.ADVENTURE
                && isGameModeSevered(sp);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onModeSeveredBreakBlock(BlockEvent.BreakEvent event) {
        if (!event.getLevel().isClientSide() && blocksBuilding(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onModeSeveredLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getLevel().isClientSide() && blocksBuilding(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onModeSeveredPlaceBlock(BlockEvent.EntityPlaceEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Player p && blocksBuilding(p)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingTickMobGameMode(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity living = Port.living(event);
        if (living.level().isClientSide || living instanceof Player || !(living.level() instanceof ServerLevel sl)) {
            return;
        }
        CompoundTag pdata = living.getPersistentData();
        String mobMode = pdata.getString(TAG_MOB_GAMEMODE);
        if (mobMode.isEmpty()) return;
        if (sl.getGameTime() >= pdata.getLong(TAG_MOB_GAMEMODE_UNTIL)) {
            clearMobGameMode(living);
            return;
        }
        if ("spectator".equals(mobMode)) {
            living.noPhysics = true;
            living.setNoGravity(true);
            living.setInvisible(true);
            living.setInvulnerable(true);
            if (living instanceof Mob m && m.getTarget() != null) {
                m.setTarget(null);
            }
        } else if ("creative".equals(mobMode)) {
            living.setNoGravity(true);
            living.setInvulnerable(true);
            if ((living.tickCount + living.getId()) % 10 == 0) {
                ConceptSight.particles(sl, ParticleTypes.END_ROD, living.getX(), living.getY() + living.getBbHeight() + 0.3, living.getZ(),
                        2, 0.2, 0.1, 0.2, 0.01);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurtMobGameMode(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) return;
        String victimMode = victim.getPersistentData().getString(TAG_MOB_GAMEMODE);
        if ("creative".equals(victimMode) || "spectator".equals(victimMode)) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity atk
                && "spectator".equals(atk.getPersistentData().getString(TAG_MOB_GAMEMODE))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangeTargetMobGameMode(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        if (!mob.level().isClientSide && "spectator".equals(mob.getPersistentData().getString(TAG_MOB_GAMEMODE))
                && event.getNewAboutToBeSetTarget() != null) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobGriefingMode(EntityMobGriefingEvent event) {
        if (event.getEntity() != null && !event.getEntity().level().isClientSide
                && "adventure".equals(event.getEntity().getPersistentData().getString(TAG_MOB_GAMEMODE))) {
            event.setCanGrief(false);
        }
    }

    @SubscribeEvent
    public static void onPlayerTickHud(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(sp).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) {
            return;
        }
        if (cap.hasSeveredKey(KEY_HUD_GAMEMODE)) {
            enforceModeCut(sp);
        }
        if (cap.hasSeveredKey(KEY_HUD_HUNGER)) {
            sp.getFoodData().setExhaustion(0.0f);
        }
        if (cap.hasSeveredKey(KEY_HUD_AIR)) {
            sp.setAirSupply(sp.getMaxAirSupply());
        }
        if (cap.hasSeveredKey(KEY_HUD_XP) && (sp.experienceLevel != 0 || sp.totalExperience != 0 || sp.experienceProgress != 0.0f)) {
            sp.setExperienceLevels(0);
            sp.setExperiencePoints(0);
            sp.totalExperience = 0;
        }
        // Eject items placed into any severed slot (hotbar slots 0..8 OR backpack slots 9..35)
        Inventory inv = sp.getInventory();
        for (int s = 0; s < 36; s++) {
            if (!isInventorySlotSevered(sp, s)) continue;
            ItemStack inSlot = inv.getItem(s);
            if (inSlot.isEmpty()) continue;
            ItemStack moved = inSlot.copy();
            inv.setItem(s, ItemStack.EMPTY);
            // Only move into unsevered slots!
            for (int dst = 0; dst < 36 && !moved.isEmpty(); dst++) {
                if (isInventorySlotSevered(sp, dst)) continue;
                ItemStack existing = inv.getItem(dst);
                if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, moved)
                        && existing.getCount() < existing.getMaxStackSize()) {
                    int take = Math.min(moved.getCount(), existing.getMaxStackSize() - existing.getCount());
                    existing.grow(take);
                    moved.shrink(take);
                }
            }
            for (int dst = 0; dst < 36 && !moved.isEmpty(); dst++) {
                if (isInventorySlotSevered(sp, dst)) continue;
                if (inv.getItem(dst).isEmpty()) {
                    inv.setItem(dst, moved);
                    moved = ItemStack.EMPTY;
                    break;
                }
            }
            if (!moved.isEmpty()) {
                ItemEntity dropped = sp.drop(moved, false);
                if (dropped != null) {
                    dropped.setPickUpDelay(40);
                }
            }
        }
    }
}

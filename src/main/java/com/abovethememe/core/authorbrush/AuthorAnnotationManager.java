package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Item Vermilion Footnotes ("物品朱批注脚"): stamps arbitrary items with Author's narrative notes
 * that confer real combat, movement, and ontological functional overrides:
 * - Combat: lightning, flame, lifesteal, pierce, heavy, swift, immortal
 * - Functional: edible (eat anything), infinite (never consumed), soulbound (fire/void-proof & auto-return),
 *   right-click story script, custom anomaly tag
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorAnnotationManager {

    public static final String TAG_AUTHOR_NOTE = "abovethememe:author_note";
    public static final String TAG_CUSTOM_ANOMALY = "abovethememe:custom_anomaly";

    public static final int FLAG_LIGHTNING = 1 << 0;
    public static final int FLAG_FLAME = 1 << 1;
    public static final int FLAG_LIFESTEAL = 1 << 2;
    public static final int FLAG_PIERCE = 1 << 3;
    public static final int FLAG_HEAVY = 1 << 4;
    public static final int FLAG_SWIFT = 1 << 5;
    public static final int FLAG_IMMORTAL = 1 << 6;

    // Extended ontological overrides
    public static final int FLAG_EDIBLE = 1 << 7;
    public static final int FLAG_INFINITE = 1 << 8;
    public static final int FLAG_SOULBOUND = 1 << 9;
    public static final int FLAG_SCRIPT_ITEM = 1 << 10;
    public static final int FLAG_CUSTOM_ANOMALY = 1 << 11;

    private record InfiniteUseSnap(net.minecraft.world.InteractionHand hand, int slot, ItemStack stack, int origCount, int totalMatching, long gameTime) {}

    public static final String TAG_SOULBOUND_VAULT = "abovethememe:soulbound_vault";
    private static final Map<UUID, Long> LIGHTNING_COOLDOWN_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SCRIPT_COOLDOWN_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, List<ItemStack>> SOULBOUND_RESPAWN_VAULT = new ConcurrentHashMap<>();
    private static final Map<UUID, InfiniteUseSnap> INFINITE_BLOCK_SNAPS = new ConcurrentHashMap<>();
    private static final Map<UUID, InfiniteUseSnap> PENDING_INFINITE_CONSUMABLES = new ConcurrentHashMap<>();
    private static final Map<UUID, InfiniteUseSnap> PENDING_INFINITE_ARROWS = new ConcurrentHashMap<>();

    private AuthorAnnotationManager() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        LIGHTNING_COOLDOWN_TICK.clear();
        SCRIPT_COOLDOWN_TICK.clear();
        SOULBOUND_RESPAWN_VAULT.clear();
        INFINITE_BLOCK_SNAPS.clear();
        PENDING_INFINITE_CONSUMABLES.clear();
        PENDING_INFINITE_ARROWS.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LIGHTNING_COOLDOWN_TICK.clear();
        SCRIPT_COOLDOWN_TICK.clear();
        SOULBOUND_RESPAWN_VAULT.clear();
        INFINITE_BLOCK_SNAPS.clear();
        PENDING_INFINITE_CONSUMABLES.clear();
        PENDING_INFINITE_ARROWS.clear();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            LIGHTNING_COOLDOWN_TICK.remove(sp.getUUID());
            SCRIPT_COOLDOWN_TICK.remove(sp.getUUID());
            INFINITE_BLOCK_SNAPS.remove(sp.getUUID());
            PENDING_INFINITE_CONSUMABLES.remove(sp.getUUID());
            PENDING_INFINITE_ARROWS.remove(sp.getUUID());
        }
    }

    public static int parseFlags(String noteText) {
        if (noteText == null || noteText.isBlank()) {
            return 0;
        }
        int flags = 0;
        if (noteText.contains("引雷") || noteText.contains("雷霆") || noteText.contains("天雷") || noteText.contains("闪电")) {
            flags |= FLAG_LIGHTNING;
        }
        if (noteText.contains("烈焰") || noteText.contains("焚烧") || noteText.contains("炎") || noteText.contains("火")) {
            flags |= FLAG_FLAME;
        }
        if (noteText.contains("吸血") || noteText.contains("噬魂") || noteText.contains("饮血") || noteText.contains("汲取")) {
            flags |= FLAG_LIFESTEAL;
        }
        if (noteText.contains("破甲") || noteText.contains("锋锐") || noteText.contains("断铁") || noteText.contains("穿甲")) {
            flags |= FLAG_PIERCE;
        }
        if (noteText.contains("沉重") || noteText.contains("击退") || noteText.contains("崩山") || noteText.contains("巨力")) {
            flags |= FLAG_HEAVY;
        }
        if (noteText.contains("轻盈") || noteText.contains("疾行") || noteText.contains("逐风") || noteText.contains("迅捷")) {
            flags |= FLAG_SWIFT;
        }
        if (noteText.contains("不朽") || noteText.contains("不毁") || noteText.contains("永恒") || noteText.contains("永存")) {
            flags |= FLAG_IMMORTAL;
        }
        if (noteText.contains("可食用") || noteText.contains("能吃") || noteText.contains("美味") || noteText.contains("吞食")) {
            flags |= FLAG_EDIBLE;
        }
        if (noteText.contains("永不消耗") || noteText.contains("无限") || noteText.contains("不耗")) {
            flags |= FLAG_INFINITE;
        }
        if (noteText.contains("归位") || noteText.contains("防毁") || noteText.contains("绑定") || noteText.contains("不丢")) {
            flags |= FLAG_SOULBOUND;
        }
        if (noteText.contains("右键剧本") || noteText.contains("触发剧本") || noteText.contains("言出")) {
            flags |= FLAG_SCRIPT_ITEM;
        }
        return flags;
    }

    public static List<String> describeFlags(int flags) {
        List<String> list = new ArrayList<>();
        if ((flags & FLAG_LIGHTNING) != 0) list.add("引雷");
        if ((flags & FLAG_FLAME) != 0) list.add("烈焰");
        if ((flags & FLAG_LIFESTEAL) != 0) list.add("吸血");
        if ((flags & FLAG_PIERCE) != 0) list.add("破甲");
        if ((flags & FLAG_HEAVY) != 0) list.add("沉重击退");
        if ((flags & FLAG_SWIFT) != 0) list.add("轻盈疾行");
        if ((flags & FLAG_IMMORTAL) != 0) list.add("不朽");
        if ((flags & FLAG_EDIBLE) != 0) list.add("万物可食");
        if ((flags & FLAG_INFINITE) != 0) list.add("永不消耗");
        if ((flags & FLAG_SOULBOUND) != 0) list.add("归位防毁");
        if ((flags & FLAG_SCRIPT_ITEM) != 0) list.add("右键剧本");
        if ((flags & FLAG_CUSTOM_ANOMALY) != 0) list.add("在案收容物");
        return list;
    }

    public static int applyAnnotation(ItemStack stack, String noteText) {
        return applyExtendedAnnotation(stack, noteText, null, null);
    }

    public static int applyExtendedAnnotation(ItemStack stack, String noteText,
                                              @Nullable String scriptText, @Nullable UUID ownerUuid) {
        if (stack == null || stack.isEmpty() || noteText == null) {
            return 0;
        }
        String trimmed = noteText.trim();
        String trimmedScript = scriptText == null ? "" : scriptText.trim();
        if (trimmed.isEmpty() && trimmedScript.isEmpty()) {
            if (stack.hasTag()) {
                stack.getTag().remove(TAG_AUTHOR_NOTE);
            }
            return 0;
        }
        int flags = parseFlags(trimmed);
        if (!trimmedScript.isEmpty()) {
            flags |= FLAG_SCRIPT_ITEM;
        }
        CompoundTag root = stack.getOrCreateTag();
        CompoundTag note = new CompoundTag();
        note.putString("text", trimmed.isEmpty() ? "右键剧本" : trimmed);
        note.putInt("flags", flags);
        if (!trimmedScript.isEmpty()) {
            note.putString("script", trimmedScript);
        }
        if (ownerUuid != null) {
            note.putUUID("owner", ownerUuid);
        }
        root.put(TAG_AUTHOR_NOTE, note);
        if ((flags & FLAG_IMMORTAL) != 0) {
            root.putBoolean("Unbreakable", true);
            stack.setDamageValue(0);
        }
        return flags;
    }

    public static boolean hasAnnotation(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && stack.getTag().contains(TAG_AUTHOR_NOTE, Tag.TAG_COMPOUND);
    }

    public static String getAnnotationText(@Nullable ItemStack stack) {
        if (!hasAnnotation(stack)) return "";
        return stack.getTag().getCompound(TAG_AUTHOR_NOTE).getString("text");
    }

    public static String getBoundScript(@Nullable ItemStack stack) {
        if (!hasAnnotation(stack)) return "";
        return stack.getTag().getCompound(TAG_AUTHOR_NOTE).getString("script");
    }

    @Nullable
    public static UUID getOwnerUuid(@Nullable ItemStack stack) {
        if (!hasAnnotation(stack)) return null;
        CompoundTag n = stack.getTag().getCompound(TAG_AUTHOR_NOTE);
        return n.hasUUID("owner") ? n.getUUID("owner") : null;
    }

    public static int getAnnotationFlags(@Nullable ItemStack stack) {
        if (!hasAnnotation(stack)) return 0;
        return stack.getTag().getCompound(TAG_AUTHOR_NOTE).getInt("flags");
    }

    public static boolean isEdibleOverride(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()
                || stack.getItem() instanceof com.abovethememe.item.AuthorBrushItem
                || stack.getItem() instanceof com.abovethememe.item.ConceptKnifeItem) {
            return false;
        }
        return (getAnnotationFlags(stack) & FLAG_EDIBLE) != 0;
    }

    public static boolean isInfinite(@Nullable ItemStack stack) {
        return (getAnnotationFlags(stack) & FLAG_INFINITE) != 0;
    }

    public static boolean isSoulbound(@Nullable ItemStack stack) {
        return (getAnnotationFlags(stack) & FLAG_SOULBOUND) != 0;
    }

    public static boolean hasBoundScript(@Nullable ItemStack stack) {
        return (getAnnotationFlags(stack) & FLAG_SCRIPT_ITEM) != 0 && !getBoundScript(stack).isBlank();
    }

    public static ItemStack finishEatingAnnotatedItem(Level level, LivingEntity entity, ItemStack stack) {
        if (!level.isClientSide && entity instanceof Player player) {
            FoodData fd = player.getFoodData();
            fd.eat(6, 0.8f);
            player.heal(2.0f);
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.6f, 1.0f);
            String script = getBoundScript(stack);
            if (!script.isBlank() && player instanceof ServerPlayer sp) {
                StoryDirectorScheduler.enqueueStory(sp, script);
            }
            if (!player.getAbilities().instabuild && !isInfinite(stack)) {
                stack.shrink(1);
            }
        }
        return stack;
    }

    public static int getEquippedFlags(LivingEntity entity) {
        int flags = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            flags |= getAnnotationFlags(entity.getItemBySlot(slot));
        }
        return flags;
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!hasBoundScript(stack) || isEdibleOverride(stack)) {
            return;
        }
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
            return;
        }
        long now = sp.serverLevel().getGameTime();
        Long last = SCRIPT_COOLDOWN_TICK.get(sp.getUUID());
        if (last != null && (now - last) < 30L) {
            return;
        }
        SCRIPT_COOLDOWN_TICK.put(sp.getUUID(), now);
        StoryDirectorScheduler.enqueueStory(sp, getBoundScript(stack));
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.85f, 1.15f);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static boolean isInfiniteVanillaConsumable(ItemStack stack) {
        if (stack.isEmpty() || !isInfinite(stack) || stack.getItem() instanceof net.minecraft.world.item.BlockItem) {
            return false;
        }
        net.minecraft.world.item.Item item = stack.getItem();
        return item.isEdible()
                || item instanceof net.minecraft.world.item.PotionItem
                || item instanceof net.minecraft.world.item.EnderpearlItem
                || item instanceof net.minecraft.world.item.SnowballItem
                || item instanceof net.minecraft.world.item.EggItem
                || item instanceof net.minecraft.world.item.BoneMealItem
                || item instanceof net.minecraft.world.item.SpawnEggItem
                || item instanceof net.minecraft.world.item.ExperienceBottleItem
                || item instanceof net.minecraft.world.item.FireworkRocketItem
                || item instanceof net.minecraft.world.item.ArrowItem
                || item instanceof net.minecraft.world.item.MilkBucketItem
                || item instanceof net.minecraft.world.item.BowlFoodItem
                || (item instanceof net.minecraft.world.item.BucketItem bucket
                        && bucket.getFluid() != net.minecraft.world.level.material.Fluids.EMPTY);
    }

    private static int countMatchingInPlayer(ServerPlayer sp, ItemStack template) {
        if (sp == null || template.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (ItemStack st : sp.getInventory().items) {
            if (ItemStack.isSameItemSameTags(st, template)) total += st.getCount();
        }
        for (ItemStack st : sp.getInventory().offhand) {
            if (ItemStack.isSameItemSameTags(st, template)) total += st.getCount();
        }
        for (ItemStack st : sp.getInventory().armor) {
            if (ItemStack.isSameItemSameTags(st, template)) total += st.getCount();
        }
        if (sp.containerMenu != null) {
            ItemStack carried = sp.containerMenu.getCarried();
            if (ItemStack.isSameItemSameTags(carried, template)) total += carried.getCount();
        }
        return total;
    }

    private static int resolveHandSlot(ServerPlayer sp, net.minecraft.world.InteractionHand hand) {
        return hand == net.minecraft.world.InteractionHand.OFF_HAND ? -106 : sp.getInventory().selected;
    }

    private static ItemStack getSlotItem(ServerPlayer sp, int slot) {
        if (slot == -106) {
            return sp.getOffhandItem();
        }
        if (slot >= 0 && slot < sp.getInventory().items.size()) {
            return sp.getInventory().getItem(slot);
        }
        return ItemStack.EMPTY;
    }

    private static void setSlotItem(ServerPlayer sp, int slot, ItemStack stack) {
        if (slot == -106) {
            sp.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack);
        } else if (slot >= 0 && slot < sp.getInventory().items.size()) {
            sp.getInventory().setItem(slot, stack);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockInfiniteSnapshot(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer sp) || sp.getAbilities().instabuild) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        long now = sp.serverLevel().getGameTime();
        int slot = resolveHandSlot(sp, event.getHand());
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem) {
            INFINITE_BLOCK_SNAPS.put(sp.getUUID(), new InfiniteUseSnap(
                    event.getHand(), slot, stack.copy(), stack.getCount(), countMatchingInPlayer(sp, stack), now));
        } else if (isInfiniteVanillaConsumable(stack)) {
            PENDING_INFINITE_CONSUMABLES.put(sp.getUUID(), new InfiniteUseSnap(
                    event.getHand(), slot, stack.copy(), stack.getCount(), countMatchingInPlayer(sp, stack), now));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractInfiniteSnapshot(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer sp) || sp.getAbilities().instabuild) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (isInfiniteVanillaConsumable(stack)) {
            PENDING_INFINITE_CONSUMABLES.put(sp.getUUID(), new InfiniteUseSnap(
                    event.getHand(), resolveHandSlot(sp, event.getHand()), stack.copy(), stack.getCount(),
                    countMatchingInPlayer(sp, stack), sp.serverLevel().getGameTime()));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItemInfiniteSnapshot(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer sp) || sp.getAbilities().instabuild) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (isInfiniteVanillaConsumable(stack)) {
            PENDING_INFINITE_CONSUMABLES.put(sp.getUUID(), new InfiniteUseSnap(
                    event.getHand(), resolveHandSlot(sp, event.getHand()), stack.copy(), stack.getCount(),
                    countMatchingInPlayer(sp, stack), sp.serverLevel().getGameTime()));
        }
    }

    @SubscribeEvent
    public static void onItemTossClearPendingInfinite(net.minecraftforge.event.entity.item.ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        ItemStack tossed = event.getEntity().getItem();
        if (tossed.isEmpty()) {
            return;
        }
        InfiniteUseSnap cons = PENDING_INFINITE_CONSUMABLES.get(sp.getUUID());
        if (cons != null && ItemStack.isSameItemSameTags(cons.stack(), tossed)) {
            PENDING_INFINITE_CONSUMABLES.remove(sp.getUUID());
        }
        InfiniteUseSnap blk = INFINITE_BLOCK_SNAPS.get(sp.getUUID());
        if (blk != null && ItemStack.isSameItemSameTags(blk.stack(), tossed)) {
            INFINITE_BLOCK_SNAPS.remove(sp.getUUID());
        }
        InfiniteUseSnap arrow = PENDING_INFINITE_ARROWS.get(sp.getUUID());
        if (arrow != null && ItemStack.isSameItemSameTags(arrow.stack(), tossed)) {
            PENDING_INFINITE_ARROWS.remove(sp.getUUID());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingUseItemFinishInfinite(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide || sp.getAbilities().instabuild) {
            return;
        }
        ItemStack stack = event.getItem();
        if (isInfiniteVanillaConsumable(stack)) {
            event.setResultStack(stack.copy());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onArrowLooseInfiniteSnapshot(ArrowLooseEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide || sp.getAbilities().instabuild) {
            return;
        }
        ItemStack ammo = sp.getProjectile(event.getBow());
        if (!ammo.isEmpty() && isInfinite(ammo)) {
            int slotIdx = -1;
            if (ItemStack.isSameItemSameTags(sp.getOffhandItem(), ammo)) {
                slotIdx = 40;
            } else {
                for (int i = 0; i < sp.getInventory().items.size(); i++) {
                    if (sp.getInventory().items.get(i) == ammo) {
                        slotIdx = i;
                        break;
                    }
                }
            }
            if (slotIdx >= 0) {
                PENDING_INFINITE_ARROWS.put(sp.getUUID(), new InfiniteUseSnap(
                        net.minecraft.world.InteractionHand.MAIN_HAND, slotIdx, ammo.copy(),
                        ammo.getCount(), countMatchingInPlayer(sp, ammo), sp.serverLevel().getGameTime()));
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTickRestoreInfinite(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide
                || !(event.player instanceof ServerPlayer sp) || sp.getAbilities().instabuild) {
            return;
        }
        long now = sp.serverLevel().getGameTime();
        InfiniteUseSnap cons = PENDING_INFINITE_CONSUMABLES.remove(sp.getUUID());
        if (cons != null && Math.abs(now - cons.gameTime()) <= 2L
                && (cons.slot() == -106 || (cons.slot() >= 0 && cons.slot() < sp.getInventory().items.size()))) {
            int countMatching = countMatchingInPlayer(sp, cons.stack());
            int missing = cons.totalMatching() - countMatching;
            if (missing > 0) {
                ItemStack cur = getSlotItem(sp, cons.slot());
                if (cur.isEmpty() || cur.is(net.minecraft.world.item.Items.GLASS_BOTTLE)
                        || cur.is(net.minecraft.world.item.Items.BOWL)
                        || (cur.is(net.minecraft.world.item.Items.BUCKET)
                                && (cons.stack().getItem() instanceof net.minecraft.world.item.MilkBucketItem
                                        || cons.stack().getItem() instanceof net.minecraft.world.item.BucketItem))) {
                    ItemStack restored = cons.stack().copy();
                    restored.setCount(Math.min(cons.origCount(), missing));
                    setSlotItem(sp, cons.slot(), restored);
                } else if (ItemStack.isSameItemSameTags(cur, cons.stack()) && cur.getCount() < cons.origCount()) {
                    cur.setCount(Math.min(cons.origCount(), cur.getCount() + missing));
                }
            }
        }
        InfiniteUseSnap arrow = PENDING_INFINITE_ARROWS.remove(sp.getUUID());
        if (arrow != null && Math.abs(now - arrow.gameTime()) <= 2L && arrow.slot() >= 0) {
            ItemStack cur = arrow.slot() == 40 ? sp.getOffhandItem() : sp.getInventory().getItem(arrow.slot());
            if (cur.isEmpty()) {
                if (arrow.slot() == 40) {
                    sp.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, arrow.stack().copy());
                } else {
                    sp.getInventory().setItem(arrow.slot(), arrow.stack().copy());
                }
            } else if (ItemStack.isSameItemSameTags(cur, arrow.stack()) && cur.getCount() < arrow.origCount()) {
                cur.setCount(arrow.origCount());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBlockPlaceInfinite(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer sp) || sp.getAbilities().instabuild) {
            return;
        }
        net.minecraft.world.level.block.Block placedBlock = event.getPlacedBlock().getBlock();
        InfiniteUseSnap snap = INFINITE_BLOCK_SNAPS.remove(sp.getUUID());
        if (snap != null && Math.abs(sp.serverLevel().getGameTime() - snap.gameTime()) <= 2L
                && snap.stack().getItem() instanceof net.minecraft.world.item.BlockItem bi
                && (bi.getBlock() == placedBlock || placedBlock.asItem() == bi)) {
            if (!isInfinite(snap.stack())) {
                return;
            }
            ItemStack curHand = getSlotItem(sp, snap.slot());
            if (curHand.isEmpty() || (curHand.is(net.minecraft.world.item.Items.BUCKET)
                    && snap.stack().getItem() instanceof net.minecraft.world.item.SolidBucketItem)) {
                setSlotItem(sp, snap.slot(), snap.stack().copy());
            } else if (ItemStack.isSameItemSameTags(curHand, snap.stack()) && curHand.getCount() < snap.origCount()) {
                curHand.setCount(snap.origCount());
            }
            return;
        }
        ItemStack main = sp.getMainHandItem();
        ItemStack off = sp.getOffhandItem();
        boolean mainMatchesPlaced = main.getItem() instanceof net.minecraft.world.item.BlockItem mbi
                && (mbi.getBlock() == placedBlock || placedBlock.asItem() == mbi);
        if (mainMatchesPlaced) {
            if (isInfinite(main) && main.getCount() < main.getMaxStackSize()) {
                main.grow(1);
            }
        } else if (isInfinite(off) && off.getItem() instanceof net.minecraft.world.item.BlockItem obi
                && (obi.getBlock() == placedBlock || placedBlock.asItem() == obi)) {
            if (off.getCount() < off.getMaxStackSize()) off.grow(1);
        }
    }

    public static void rescueSoulboundFromVoid(ServerLevel sl, ItemEntity ie) {
        if (ie == null || !ie.isAlive() || !isSoulbound(ie.getItem())) {
            return;
        }
        UUID owner = getOwnerUuid(ie.getItem());
        if (owner != null && sl.getServer() != null) {
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(owner);
            if (sp != null && sp.isAlive()) {
                ItemStack copy = ie.getItem().copy();
                int before = copy.getCount();
                sp.getInventory().add(copy);
                if (copy.isEmpty()) {
                    ie.discard();
                    return;
                } else if (copy.getCount() < before) {
                    ie.setItem(copy);
                }
            }
        }
        net.minecraft.core.BlockPos bp = ie.blockPosition();
        int surfY = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ());
        double destX = ie.getX();
        double destZ = ie.getZ();
        double destY;
        if (surfY > sl.getMinBuildHeight() + 1) {
            destY = surfY + 0.75;
        } else {
            net.minecraft.core.BlockPos spawn = sl.getSharedSpawnPos();
            destX = spawn.getX() + 0.5;
            destZ = spawn.getZ() + 0.5;
            int spawnSurf = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
            destY = Math.max(sl.getMinBuildHeight() + 64, spawnSurf + 0.75);
        }
        ie.setDeltaMovement(Vec3.ZERO);
        ie.teleportTo(destX, destY, destZ);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDropsSoulbound(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        List<ItemStack> keep = new ArrayList<>();
        boolean savedBrush = false;
        boolean savedKnife = false;
        Iterator<ItemEntity> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemEntity ie = it.next();
            ItemStack dropStack = ie.getItem();
            if (isSoulbound(dropStack)) {
                if (dropStack.getItem() instanceof com.abovethememe.item.AuthorBrushItem) {
                    savedBrush = true;
                }
                // A soulbound knife without its identity still returns through the vault,
                // but must not authorize a death cut or a second fallback knife.
                if (com.abovethememe.core.conceptknife.ConceptBladeAttachment.isConceptBlade(dropStack)) {
                    savedKnife = true;
                }
                keep.add(dropStack.copy());
                it.remove();
            }
        }
        if (!keep.isEmpty()) {
            SOULBOUND_RESPAWN_VAULT.computeIfAbsent(sp.getUUID(), k -> new ArrayList<>()).addAll(keep);
            ListTag vaultTag = sp.getPersistentData().contains(TAG_SOULBOUND_VAULT, Tag.TAG_LIST)
                    ? sp.getPersistentData().getList(TAG_SOULBOUND_VAULT, Tag.TAG_COMPOUND)
                    : new ListTag();
            for (ItemStack st : keep) {
                vaultTag.add(st.save(new CompoundTag()));
            }
            sp.getPersistentData().put(TAG_SOULBOUND_VAULT, vaultTag);
            if (savedBrush) {
                sp.getPersistentData().putBoolean(AuthorBrushEvents.TAG_KEEP_BRUSH_ON_RESPAWN, true);
                com.abovethememe.network.ModNetwork.sendToPlayer(sp,
                        com.abovethememe.network.AuthorBrushSyncPacket.forDeathBrushState(true));
            }
            if (savedKnife) {
                sp.getPersistentData().putBoolean(
                        com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.TAG_KEEP_KNIFE_ON_RESPAWN, true);
                com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.sendDeathKnifeStatus(sp, true);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerCloneSoulbound(PlayerEvent.Clone event) {
        if (event.isWasDeath() && event.getOriginal().getPersistentData().contains(TAG_SOULBOUND_VAULT, Tag.TAG_LIST)) {
            event.getEntity().getPersistentData().put(
                    TAG_SOULBOUND_VAULT,
                    event.getOriginal().getPersistentData().getList(TAG_SOULBOUND_VAULT, Tag.TAG_COMPOUND).copy());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedInSoulbound(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide && sp.isAlive() && !sp.isDeadOrDying()) {
            restoreSoulboundVault(sp);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerRespawnSoulbound(PlayerEvent.PlayerRespawnEvent event) {
        if (AuthorBrushEvents.isDeferRespawnBrushRestore()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        restoreSoulboundVault(sp);
    }

    public static void restoreSoulboundVault(ServerPlayer sp) {
        List<ItemStack> kept = SOULBOUND_RESPAWN_VAULT.remove(sp.getUUID());
        if ((kept == null || kept.isEmpty()) && sp.getPersistentData().contains(TAG_SOULBOUND_VAULT, Tag.TAG_LIST)) {
            ListTag vaultTag = sp.getPersistentData().getList(TAG_SOULBOUND_VAULT, Tag.TAG_COMPOUND);
            kept = new ArrayList<>();
            for (int i = 0; i < vaultTag.size(); i++) {
                ItemStack loaded = ItemStack.of(vaultTag.getCompound(i));
                if (!loaded.isEmpty()) {
                    kept.add(loaded);
                }
            }
        }
        sp.getPersistentData().remove(TAG_SOULBOUND_VAULT);
        if (kept != null && !kept.isEmpty()) {
            for (ItemStack st : kept) {
                if (!sp.getInventory().add(st)) {
                    sp.drop(st, false);
                }
            }
            if (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)) {
                sp.displayClientMessage(Component.literal("✦ [朱批归位] 已自动取回 " + kept.size() + " 件防毁绑定物品！")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || (entity.tickCount + entity.getId()) % 20 != 0) {
            return;
        }
        int flags = getEquippedFlags(entity);
        if ((flags & FLAG_SWIFT) != 0) {
            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 45, 1, true, false, false));
        }
        if ((flags & FLAG_IMMORTAL) != 0) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack s = entity.getItemBySlot(slot);
                if ((getAnnotationFlags(s) & FLAG_IMMORTAL) != 0 && s.isDamageableItem() && s.getDamageValue() > 0) {
                    s.setDamageValue(0);
                }
            }
        }
        // Soulbound ground recovery: pull dropped soulbound items back to owner on same ServerPlayer
        if (entity instanceof ServerPlayer sp && sp.tickCount % 60 == 0 && sp.level() instanceof ServerLevel sl) {
            for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, sp.getBoundingBox().inflate(24.0))) {
                if (ie.isAlive() && isSoulbound(ie.getItem()) && ie.getAge() >= 40) {
                    UUID owner = getOwnerUuid(ie.getItem());
                    if (owner == null || owner.equals(sp.getUUID())) {
                        ItemStack copy = ie.getItem().copy();
                        int before = copy.getCount();
                        sp.getInventory().add(copy);
                        if (copy.isEmpty()) {
                            ie.discard();
                        } else if (copy.getCount() < before) {
                            ie.setItem(copy);
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) {
            return;
        }
        Entity src = event.getSource().getEntity();
        if (!(src instanceof LivingEntity attacker)) {
            return;
        }
        int flags = getAnnotationFlags(attacker.getMainHandItem()) | getAnnotationFlags(attacker.getOffhandItem());
        if (flags == 0) {
            return;
        }
        if ((flags & FLAG_PIERCE) != 0) {
            double scaled = (double) event.getAmount() * 1.30 + 2.0;
            if (Double.isFinite(scaled)) {
                event.setAmount((float) Math.min(Float.MAX_VALUE, Math.max(0.0, scaled)));
            }
        }
        if ((flags & FLAG_FLAME) != 0) {
            victim.setSecondsOnFire(6);
            sl.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 0.8, victim.getZ(), 10, 0.3, 0.3, 0.3, 0.04);
        }
        if ((flags & FLAG_LIFESTEAL) != 0) {
            float heal = Math.max(1.0f, event.getAmount() * 0.25f);
            attacker.heal(heal);
            sl.sendParticles(ParticleTypes.CRIMSON_SPORE, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 8, 0.2, 0.3, 0.2, 0.02);
        }
        if ((flags & FLAG_HEAVY) != 0) {
            Vec3 push = victim.position().subtract(attacker.position());
            Vec3 horiz = new Vec3(push.x, 0.0, push.z);
            if (horiz.lengthSqr() > 1e-4) {
                horiz = horiz.normalize().scale(1.4);
                victim.setDeltaMovement(victim.getDeltaMovement().add(horiz.x, 0.45, horiz.z));
                victim.hurtMarked = true;
            }
        }
        if ((flags & FLAG_LIGHTNING) != 0) {
            long now = sl.getGameTime();
            Long last = LIGHTNING_COOLDOWN_TICK.get(attacker.getUUID());
            if (last == null || (now - last) >= 60L) {
                LIGHTNING_COOLDOWN_TICK.put(attacker.getUUID(), now);
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                if (bolt != null) {
                    bolt.moveTo(victim.getX(), victim.getY(), victim.getZ());
                    if (attacker instanceof ServerPlayer sp) {
                        bolt.setCause(sp);
                    }
                    sl.addFreshEntity(bolt);
                }
            }
        }
    }
}

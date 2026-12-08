package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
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

    private static final Map<UUID, Long> LIGHTNING_COOLDOWN_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SCRIPT_COOLDOWN_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, List<ItemStack>> SOULBOUND_RESPAWN_VAULT = new ConcurrentHashMap<>();

    private AuthorAnnotationManager() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        LIGHTNING_COOLDOWN_TICK.clear();
        SCRIPT_COOLDOWN_TICK.clear();
        SOULBOUND_RESPAWN_VAULT.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LIGHTNING_COOLDOWN_TICK.clear();
        SCRIPT_COOLDOWN_TICK.clear();
        SOULBOUND_RESPAWN_VAULT.clear();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            LIGHTNING_COOLDOWN_TICK.remove(sp.getUUID());
            SCRIPT_COOLDOWN_TICK.remove(sp.getUUID());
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

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBlockPlaceInfinite(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer sp) || sp.getAbilities().instabuild) {
            return;
        }
        net.minecraft.world.level.block.Block placedBlock = event.getPlacedBlock().getBlock();
        ItemStack main = sp.getMainHandItem();
        ItemStack off = sp.getOffhandItem();
        if (isInfinite(main) && main.getItem() instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() == placedBlock) {
            if (main.getCount() < main.getMaxStackSize()) main.grow(1);
        } else if (isInfinite(off) && off.getItem() instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() == placedBlock) {
            if (off.getCount() < off.getMaxStackSize()) off.grow(1);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDropsSoulbound(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        List<ItemStack> keep = new ArrayList<>();
        Iterator<ItemEntity> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemEntity ie = it.next();
            if (isSoulbound(ie.getItem())) {
                keep.add(ie.getItem().copy());
                it.remove();
            }
        }
        if (!keep.isEmpty()) {
            SOULBOUND_RESPAWN_VAULT.computeIfAbsent(sp.getUUID(), k -> new ArrayList<>()).addAll(keep);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawnSoulbound(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide) {
            return;
        }
        List<ItemStack> kept = SOULBOUND_RESPAWN_VAULT.remove(sp.getUUID());
        if (kept != null && !kept.isEmpty()) {
            for (ItemStack st : kept) {
                if (!sp.getInventory().add(st)) {
                    sp.drop(st, false);
                }
            }
            sp.displayClientMessage(Component.literal("✦ [朱批归位] 已自动取回 " + kept.size() + " 件防毁绑定物品！")
                    .withStyle(ChatFormatting.GOLD), true);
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
                        if (sp.getInventory().add(copy)) {
                            ie.discard();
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
            event.setAmount(event.getAmount() * 1.30f + 2.0f);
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

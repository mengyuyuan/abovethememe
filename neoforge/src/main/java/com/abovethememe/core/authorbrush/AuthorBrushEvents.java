package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.AuthorBrushNetworkHelper;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.StorySubtitlePacket;
import com.abovethememe.network.WorldCodexNetworkHelper;
import com.abovethememe.registry.ModItems;
import com.abovethememe.util.EntityUtils;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles Author's Brush world interactions:
 * - Written Book resonance acquisition ("修改现实" / "重写日志" / "作者之笔")
 * - Left-click sweep cataloging ([ENTITY]/[ITEM]/[ENV]) + projectile ink-redaction
 * - Trait Paper -> Reality Zone transcription
 * - Death retention of Author's Brush for DeathScreen revision
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorBrushEvents {
    @SubscribeEvent
    public static void sendNearbyWriting(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer writer) BrushTraces.update(writer);
    }


    public static final String TAG_KEEP_BRUSH_ON_RESPAWN = "abovethememe:keep_author_brush_respawn";
    public static final String TAG_SAVED_BRUSH_NBT = "abovethememe:saved_author_brush_nbt";
    public static final String TAG_SAVED_BRUSH_LIST = "abovethememe:saved_author_brushes_nbt";
    private static final Map<UUID, Long> SWEEP_COOLDOWN_TICK = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> DEFER_RESPAWN_BRUSH_RESTORE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static void setDeferRespawnBrushRestore(boolean defer) {
        DEFER_RESPAWN_BRUSH_RESTORE.set(defer);
    }

    public static boolean isDeferRespawnBrushRestore() {
        return Boolean.TRUE.equals(DEFER_RESPAWN_BRUSH_RESTORE.get());
    }

    private AuthorBrushEvents() {
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        SWEEP_COOLDOWN_TICK.clear();
    }

    @SubscribeEvent
    public static void onRightClickWrittenBook(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !(player.level() instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return;
        }
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!stack.is(Items.WRITTEN_BOOK)) {
            return;
        }
        if (isRealityResonanceBook(stack)) {
            if (!RealityLogRewriter.hasPermission(sl.getServer(), sp)) {
                return;
            }
            stack.shrink(1);
            ItemStack brush = new ItemStack(ModItems.AUTHOR_BRUSH.get());
            if (!sp.getInventory().add(brush)) {
                sp.drop(brush, false);
            }
            sl.sendParticles(ParticleTypes.SQUID_INK, sp.getX(), sp.getY() + 1.0, sp.getZ(), 32, 0.5, 0.6, 0.5, 0.08);
            sl.playSound(null, sp.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1.0f, 0.85f);
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.acquired_from_book")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    public static boolean isRealityResonanceBook(ItemStack stack) {
        if (stack == null || !stack.is(Items.WRITTEN_BOOK)) return false;
        var book = stack.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        if (book != null) {
            if (containsResonanceKeyword(book.title().raw())) return true;
            for (var page : book.pages()) if (containsResonanceKeyword(page.raw().getString())) return true;
        }
        if (!StackData.hasTag(stack)) return false;
        CompoundTag tag = StackData.getTag(stack);
        String title = tag.getString("title");
        if (containsResonanceKeyword(title)) {
            return true;
        }
        if (tag.contains("pages", Tag.TAG_LIST)) {
            ListTag pages = tag.getList("pages", Tag.TAG_STRING);
            for (int i = 0; i < pages.size(); i++) {
                if (containsResonanceKeyword(pages.getString(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsResonanceKeyword(String s) {
        if (s == null || s.isEmpty()) return false;
        String low = s.toLowerCase(Locale.ROOT);
        return s.contains("修改现实") || s.contains("重写日志") || s.contains("作者之笔")
                || low.contains("rewrite reality") || low.contains("oob_reality");
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide && p instanceof ServerPlayer sp
                && p.getMainHandItem().getItem() instanceof AuthorBrushItem
                && !com.abovethememe.core.conceptknife.ConceptBladeAttachment.isAttached(p.getMainHandItem())) {
            handleBrushSweep(sp, null);
        }
    }

    public static void handleBrushSweep(ServerPlayer player, @Nullable Entity directTarget) {
        if (!(player.level() instanceof ServerLevel sl) || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()
                || WorldConceptHandler.isActionFrozen(player)
                || !RealityLogRewriter.hasPermission(sl.getServer(), player)) {
            return;
        }
        if (!(player instanceof FakePlayer)) {
            long now = sl.getGameTime();
            Long prev = SWEEP_COOLDOWN_TICK.get(player.getUUID());
            if (prev != null && now >= prev && (now - prev) < 10L) {
                return;
            }
            SWEEP_COOLDOWN_TICK.put(player.getUUID(), now);
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();

        // 1. Erase hostile projectiles in forward ink cone
        AABB coneBox = player.getBoundingBox().expandTowards(look.scale(6.0)).inflate(1.8);
        int erasedProj = 0;
        for (Projectile proj : sl.getEntitiesOfClass(Projectile.class, coneBox)) {
            if (!proj.isAlive() || proj.getOwner() == player) continue;
            Vec3 toP = proj.position().subtract(eye);
            if (toP.lengthSqr() <= 36.0 && toP.normalize().dot(look) > 0.35) {
                sl.sendParticles(ParticleTypes.SQUID_INK, proj.getX(), proj.getY(), proj.getZ(), 10, 0.2, 0.2, 0.2, 0.04);
                proj.discard();
                erasedProj++;
            }
        }
        if (erasedProj > 0) {
            sl.playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.8f, 0.9f);
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.ink_erased_proj", erasedProj)
                    .withStyle(ChatFormatting.GRAY), true);
        }

        // Send 3D ink brush stroke VFX to nearby players
        Vec3 fxPos = eye.add(look.scale(2.2));
        StorySubtitlePacket stroke = new StorySubtitlePacket("", 0, fxPos.x, fxPos.y, fxPos.z,
                (float) look.x, (float) look.y, (float) look.z, true);
        for (ServerPlayer sp : sl.players()) {
            if (!(sp instanceof FakePlayer) && sp.distanceToSqr(player) <= 32.0 * 32.0) {
                ModNetwork.sendToPlayer(sp, stroke);
            }
        }

        // 2. Catalog direct target or aimed entity/item into RealityLogLedger
        LivingEntity living = directTarget != null ? EntityUtils.unwrapLiving(directTarget)
                : AuthorBrushItem.findAimedLiving(sl, player, 18.0);
        if (living != null) {
            RealityLogEntry entry = RealityLogLedger.catalogEntity(sl, living, player);
            sl.sendParticles(ParticleTypes.SQUID_INK, living.getX(), living.getY() + living.getBbHeight() * 0.6, living.getZ(),
                    10, 0.25, 0.35, 0.25, 0.03);
            if (BrushImprint.study(player, living)) return;
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.cataloged",
                    entry.formattedId(), living.getName().getString()).withStyle(ChatFormatting.GOLD), true);
            return;
        }

        // Check aimed ground ItemEntity
        Vec3 end = eye.add(look.scale(8.0));
        for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().expandTowards(look.scale(8.0)).inflate(0.8))) {
            if (ie.isAlive() && ie.getBoundingBox().inflate(0.45).clip(eye, end).isPresent()) {
                RealityLogLedger.catalogGroundItem(player, ie);
                sl.sendParticles(ParticleTypes.SQUID_INK, ie.getX(), ie.getY() + 0.3, ie.getZ(), 8, 0.2, 0.2, 0.2, 0.03);
                return;
            }
        }
    }

    public static boolean tryTranscribeTraitPaperToZone(ServerPlayer player, ItemStack paperStack) {
        if (paperStack == null || !(paperStack.getItem() instanceof JsonTraitPaperItem) || !StackData.hasTag(paperStack)) {
            return false;
        }
        String keyId = StackData.getTag(paperStack).getString(JsonTraitPaperItem.TAG_KEY_ID);
        int bit = StackData.getTag(paperStack).getInt(JsonTraitPaperItem.TAG_TRAIT_BIT);
        String zoneRule = null;
        String label = keyId;
        if ((bit & ISeveredCapability.TRAIT_PHYSICS) != 0 || keyId.contains("gravity")) {
            zoneRule = "LOW_GRAVITY";
            label = "抄写失重法则区";
        } else if (keyId.contains("fire")) {
            zoneRule = "NO_FIRE";
            label = "抄写禁火法则区";
        } else if (keyId.contains("blast") || keyId.contains("explosion")) {
            zoneRule = "NO_EXPLOSION";
            label = "抄写禁爆法则区";
        } else if (keyId.contains("peace") || keyId.contains("ai_goals")) {
            zoneRule = "PEACEFUL";
            label = "抄写和平无敌意区";
        } else if (keyId.contains("speed") || keyId.contains("haste")) {
            zoneRule = "HASTE";
            label = "抄写疾行加速区";
        }
        if (zoneRule == null) {
            return false;
        }
        var zone = RealityZoneManager.createZone(player.serverLevel(), player, zoneRule, label);
        if (zone.radius() > 0) AuthorInk.mark(player, AuthorInk.Kind.ZONE, -1, (int) zone.radius(),
                net.minecraft.core.BlockPos.containing(zone.x(), zone.y(), zone.z()));
        player.serverLevel().sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY() + 1.0, player.getZ(),
                22, 0.8, 0.5, 0.8, 0.05);
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.paper_transcribed", label)
                .withStyle(ChatFormatting.GOLD), true);
        AuthorBrushNetworkHelper.sendSync(player, 0, -1);
        return true;
    }

    public static boolean canRewriteDeath(ServerPlayer player) {
        if (!player.isDeadOrDying()) return AuthorBrushItem.hasAuthorBrushInInventory(player);
        return player.getInventory().countItem(ModItems.AUTHOR_BRUSH.get()) > 0
                || ConceptKnifeDispatcher.hasRetainedDeathItem(player, stack -> stack.getItem() instanceof AuthorBrushItem);
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void syncKeptBrushAfterDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && EntityConceptRulesHandler.keepsInventoryOnDeath(player)) {
            boolean available = canRewriteDeath(player);
            player.getPersistentData().putBoolean(TAG_KEEP_BRUSH_ON_RESPAWN, available);
            ModNetwork.sendToPlayer(player, com.abovethememe.network.AuthorBrushSyncPacket.forDeathBrushState(available));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ListTag brushList = player.getPersistentData().contains(TAG_SAVED_BRUSH_LIST, Tag.TAG_LIST)
                    ? player.getPersistentData().getList(TAG_SAVED_BRUSH_LIST, Tag.TAG_COMPOUND)
                    : new ListTag();
            boolean savedBrush = false;
            Iterator<ItemEntity> it = event.getDrops().iterator();
            while (it.hasNext()) {
                ItemStack st = it.next().getItem();
                if (st.getItem() instanceof AuthorBrushItem) {
                    CompoundTag saved = StackData.save(st, new CompoundTag());
                    if (!savedBrush && !player.getPersistentData().contains(TAG_SAVED_BRUSH_NBT, Tag.TAG_COMPOUND)) {
                        player.getPersistentData().put(TAG_SAVED_BRUSH_NBT, saved.copy());
                    }
                    brushList.add(saved);
                    savedBrush = true;
                    it.remove();
                    player.getPersistentData().putBoolean(TAG_KEEP_BRUSH_ON_RESPAWN, true);
                }
            }
            if (savedBrush) {
                player.getPersistentData().put(TAG_SAVED_BRUSH_LIST, brushList);
                ModNetwork.sendToPlayer(player, com.abovethememe.network.AuthorBrushSyncPacket.forDeathBrushState(true));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
            return;
        }
        Player player = event.getEntity();
        ItemStack brush = player.getItemInHand(event.getHand());
        if (!(brush.getItem() instanceof AuthorBrushItem)
                || com.abovethememe.core.conceptknife.ConceptBladeAttachment.isAttached(brush)) {
            return;
        }
        LivingEntity living = EntityUtils.unwrapLiving(event.getTarget());
        if (event.getLevel().isClientSide) {
            if (!player.isShiftKeyDown() || (living != null && living != player && living.isAlive())) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
            return;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        if (!sp.isShiftKeyDown()) {
            boolean castOk = BrushImprint.paperMode(sp, event.getHand())
                    ? BrushImprint.replay(sp, true)
                    : AuthorCalligraphyManager.startCalligraphyCast(
                    sp, event.getHand(), AuthorCalligraphySpell.getSelected(brush), living);
            event.setCancellationResult(castOk ? InteractionResult.CONSUME : InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }
        if (living == null || living == sp || !living.isAlive()) {
            return;
        }
        if (!RealityLogRewriter.hasPermission(sp.serverLevel().getServer(), sp)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }
        RealityLogLedger.catalogEntity(sp.serverLevel(), living, sp);
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.15f);
        WorldCodexNetworkHelper.openCodex(sp, 1, living, null);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (!sp.isShiftKeyDown() || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
            return;
        }
        ItemStack brush = sp.getItemInHand(event.getHand());
        if (!(brush.getItem() instanceof AuthorBrushItem)
                || com.abovethememe.core.conceptknife.ConceptBladeAttachment.isAttached(brush)) {
            return;
        }
        InteractionHand other = event.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (!sp.getItemInHand(other).isEmpty() && !(sp.getItemInHand(other).getItem() instanceof AuthorBrushItem)) {
            return;
        }
        if (AuthorBrushItem.findAimedLiving(sp.serverLevel(), sp, 12.0) != null) {
            return;
        }
        if (!RealityLogRewriter.hasPermission(sp.serverLevel().getServer(), sp)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.85f, 1.08f);
        WorldCodexNetworkHelper.openCodex(sp, 2, null, event.getPos());
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            // The full sync carries this status too. Refresh old saves before cloning.
            if (sp.isDeadOrDying()) sp.getPersistentData().putBoolean(TAG_KEEP_BRUSH_ON_RESPAWN, canRewriteDeath(sp));
            AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
            AuthorBrushNetworkHelper.sendFeatureSync(sp, -1, null, null);
            WorldCodexNetworkHelper.sendCodex(sp, 0, null, null, false, "");
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide) {
            AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
            AuthorBrushNetworkHelper.sendFeatureSync(sp, -1, null, null);
            WorldCodexNetworkHelper.sendCodex(sp, 0, null, null, false, "");
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            SWEEP_COOLDOWN_TICK.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.getEntity().level().isClientSide) BrushImprint.copyOnClone(event.getOriginal(), event.getEntity());
        if (event.isWasDeath()) {
            CompoundTag oldPd = event.getOriginal().getPersistentData();
            CompoundTag newPd = event.getEntity().getPersistentData();
            if (oldPd.getBoolean(TAG_KEEP_BRUSH_ON_RESPAWN)) {
                newPd.putBoolean(TAG_KEEP_BRUSH_ON_RESPAWN, true);
            }
            if (oldPd.contains(TAG_SAVED_BRUSH_NBT, Tag.TAG_COMPOUND)) {
                newPd.put(TAG_SAVED_BRUSH_NBT, oldPd.getCompound(TAG_SAVED_BRUSH_NBT).copy());
            }
            if (oldPd.contains(TAG_SAVED_BRUSH_LIST, Tag.TAG_LIST)) {
                newPd.put(TAG_SAVED_BRUSH_LIST, oldPd.getList(TAG_SAVED_BRUSH_LIST, Tag.TAG_COMPOUND).copy());
            }
        }
    }

    public static void restoreSavedBrushes(ServerPlayer sp, CompoundTag sourcePd) {
        boolean restoredAny = false;
        if (sourcePd.contains(TAG_SAVED_BRUSH_LIST, Tag.TAG_LIST)) {
            ListTag list = sourcePd.getList(TAG_SAVED_BRUSH_LIST, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                ItemStack st = StackData.load(list.getCompound(i));
                if (!st.isEmpty() && st.getItem() instanceof AuthorBrushItem) {
                    ConceptBladeAttachment.returnKeptItem(sp, st);
                    restoredAny = true;
                }
            }
        }
        if (!restoredAny && sourcePd.contains(TAG_SAVED_BRUSH_NBT, Tag.TAG_COMPOUND)) {
            ItemStack st = StackData.load(sourcePd.getCompound(TAG_SAVED_BRUSH_NBT));
            if (!st.isEmpty() && st.getItem() instanceof AuthorBrushItem) {
                ConceptBladeAttachment.returnKeptItem(sp, st);
                restoredAny = true;
            }
        }
        // A soulbound brush or a full inventory snapshot has its own restore path.
        // A UI flag alone must never create a second brush.
        sourcePd.remove(TAG_KEEP_BRUSH_ON_RESPAWN);
        sourcePd.remove(TAG_SAVED_BRUSH_NBT);
        sourcePd.remove(TAG_SAVED_BRUSH_LIST);
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (isDeferRespawnBrushRestore()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer sp) {
            CompoundTag pd = sp.getPersistentData();
            if (pd.getBoolean(TAG_KEEP_BRUSH_ON_RESPAWN)
                    || pd.contains(TAG_SAVED_BRUSH_LIST, Tag.TAG_LIST)
                    || pd.contains(TAG_SAVED_BRUSH_NBT, Tag.TAG_COMPOUND)) {
                restoreSavedBrushes(sp, pd);
            }
            ModNetwork.sendToPlayer(sp, com.abovethememe.network.AuthorBrushSyncPacket.forDeathBrushState(false));
        }
    }
}

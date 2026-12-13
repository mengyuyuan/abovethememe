package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.BlockAnnotation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * System 3 (Blocks):
 * - INDESTRUCTIBLE: setting-level protection against explosions, mobs, bosses, and non-Author breaking
 * - SCRIPT_TRIGGER: executes a Chinese story script when stepped on or right-clicked
 * - INFINITE_CONTAINER: snapshots container contents and automatically replenishes depleted slots
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorBlockAnnotationManager {

    public static final String MODE_INDESTRUCTIBLE = "INDESTRUCTIBLE";
    public static final String MODE_SCRIPT_TRIGGER = "SCRIPT_TRIGGER";
    public static final String MODE_INFINITE_CONTAINER = "INFINITE_CONTAINER";

    private static final Map<String, Long> TRIGGER_COOLDOWN_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_WALK_BLOCK_POS = new ConcurrentHashMap<>();
    private static volatile boolean maybeHasAnnotations = true;
    @Nullable
    private static volatile java.util.function.Predicate<BlockPos> clientIndestructibleCheck;

    private AuthorBlockAnnotationManager() {
    }

    public static void setClientIndestructiblePredicate(@Nullable java.util.function.Predicate<BlockPos> pred) {
        clientIndestructibleCheck = pred;
    }

    public static void notifyAnnotationsChanged(boolean hasAny) {
        maybeHasAnnotations = hasAny;
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        TRIGGER_COOLDOWN_TICK.clear();
        LAST_WALK_BLOCK_POS.clear();
        maybeHasAnnotations = !AuthorManuscriptWorldData.get(event.getServer()).getBlockAnnotations().isEmpty();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TRIGGER_COOLDOWN_TICK.clear();
        LAST_WALK_BLOCK_POS.clear();
        maybeHasAnnotations = false;
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            LAST_WALK_BLOCK_POS.remove(event.getEntity().getUUID());
        }
    }

    public static boolean isIndestructible(@Nullable BlockGetter getter, @Nullable BlockPos pos) {
        if (pos == null || !(getter instanceof Level level)) {
            return false;
        }
        if (level.isClientSide) {
            var pred = clientIndestructibleCheck;
            return pred != null && pred.test(pos);
        }
        if (!maybeHasAnnotations || level.getServer() == null) {
            return false;
        }
        BlockAnnotation ann = AuthorManuscriptWorldData.get(level.getServer())
                .getBlockAnnotation(level.dimension().location().toString(), pos);
        return ann != null && MODE_INDESTRUCTIBLE.equals(ann.mode());
    }

    public static BlockAnnotation annotateBlock(ServerLevel level, BlockPos pos, String mode,
                                                String scriptOrLabel, @Nullable ServerPlayer actor) {
        String dim = level.dimension().location().toString();
        String normMode = mode == null ? MODE_INDESTRUCTIBLE : mode.trim().toUpperCase();
        ListTag template = null;
        if (MODE_INFINITE_CONTAINER.equals(normMode)) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container cont) {
                template = new ListTag();
                for (int i = 0; i < cont.getContainerSize(); i++) {
                    ItemStack st = cont.getItem(i);
                    if (!st.isEmpty()) {
                        CompoundTag entry = new CompoundTag();
                        entry.putInt("Slot", i);
                        StackData.save(st, entry);
                        template.add(entry);
                    }
                }
            } else if (be != null) {
                IItemHandler handler = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).orElse(null);
                if (handler != null) {
                    template = new ListTag();
                    for (int i = 0; i < handler.getSlots(); i++) {
                        ItemStack st = handler.getStackInSlot(i);
                        if (!st.isEmpty()) {
                            CompoundTag entry = new CompoundTag();
                            entry.putInt("Slot", i);
                            StackData.save(st, entry);
                            template.add(entry);
                        }
                    }
                }
            }
        }
        String cleanLabel = (scriptOrLabel == null || scriptOrLabel.isBlank())
                ? defaultLabelForMode(normMode)
                : scriptOrLabel.trim();
        BlockAnnotation ann = new BlockAnnotation(
                dim,
                pos.immutable(),
                normMode,
                cleanLabel,
                actor != null ? actor.getUUID() : null,
                template
        );
        AuthorManuscriptWorldData.get(level.getServer()).putBlockAnnotation(ann);
        level.sendParticles(ParticleTypes.SQUID_INK, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                16, 0.35, 0.35, 0.35, 0.03);
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.1f);
        return ann;
    }

    private static String defaultLabelForMode(String mode) {
        return switch (mode) {
            case MODE_INFINITE_CONTAINER -> "永续补货容器";
            case MODE_SCRIPT_TRIGGER -> "我身上的伤势完全痊愈";
            default -> "设定级不可破坏";
        };
    }

    public static void handleWalkOnBlock(Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || !(level instanceof ServerLevel sl) || !(entity instanceof ServerPlayer sp)) {
            return;
        }
        if (AuthorManuscriptWorldData.get(sl.getServer()).getBlockAnnotations().isEmpty()) {
            return;
        }
        BlockAnnotation ann = AuthorManuscriptWorldData.get(sl.getServer())
                .getBlockAnnotation(sl.dimension().location().toString(), pos);
        if (ann != null && MODE_SCRIPT_TRIGGER.equals(ann.mode())) {
            triggerBlockScript(sl, pos, ann, sp);
        }
    }

    private static void triggerBlockScript(ServerLevel sl, BlockPos pos, BlockAnnotation ann, ServerPlayer actor) {
        String key = sl.dimension().location() + "|" + pos.asLong();
        long now = sl.getGameTime();
        Long last = TRIGGER_COOLDOWN_TICK.get(key);
        if (last != null && (now - last) < 60L) {
            return;
        }
        TRIGGER_COOLDOWN_TICK.put(key, now);
        StoryDirectorScheduler.enqueueStory(actor, ann.scriptOrLabel());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack held = sp.getItemInHand(event.getHand());
        if (held.getItem() instanceof AuthorBrushItem
                || com.abovethememe.core.conceptknife.ConceptBladeAttachment.isConceptBlade(held)) {
            return;
        }
        if (AuthorManuscriptWorldData.get(sl.getServer()).getBlockAnnotations().isEmpty()) {
            return;
        }
        BlockAnnotation ann = AuthorManuscriptWorldData.get(sl.getServer())
                .getBlockAnnotation(sl.dimension().location().toString(), event.getPos());
        if (ann != null && MODE_SCRIPT_TRIGGER.equals(ann.mode())) {
            triggerBlockScript(sl, event.getPos(), ann, sp);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player p = event.getEntity();
        if (p == null || p.level() == null) {
            return;
        }
        if (p.getMainHandItem().getItem() instanceof AuthorBrushItem) {
            return;
        }
        BlockPos pos = event.getPosition().orElse(null);
        if (pos != null && isIndestructible(p.level(), pos)) {
            event.setNewSpeed(0.0f);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        String dim = sl.dimension().location().toString();
        AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(sl.getServer());
        if (data.getBlockAnnotations().isEmpty()) {
            return;
        }
        BlockAnnotation ann = data.getBlockAnnotation(dim, event.getPos());
        if (ann == null) {
            return;
        }
        Player p = event.getPlayer();
        boolean authorOverride = p != null && p.getMainHandItem().getItem() instanceof AuthorBrushItem;
        if (MODE_INDESTRUCTIBLE.equals(ann.mode()) && !authorOverride) {
            event.setCanceled(true);
            if (p != null && com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(p)) {
                p.displayClientMessage(Component.literal("⚠ [作者批注] 此方块已被写入「设定级不可破坏」！")
                        .withStyle(ChatFormatting.RED), true);
            }
            return;
        }
        if (authorOverride || !MODE_INDESTRUCTIBLE.equals(ann.mode())) {
            data.removeBlockAnnotation(dim, event.getPos());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(sl.getServer());
        if (data.getBlockAnnotations().isEmpty()) {
            return;
        }
        String dim = sl.dimension().location().toString();
        event.getAffectedBlocks().removeIf(bp -> {
            BlockAnnotation ann = data.getBlockAnnotation(dim, bp);
            return ann != null && MODE_INDESTRUCTIBLE.equals(ann.mode());
        });
    }

    @SubscribeEvent
    public static void onPlayerTickWalkTrigger(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide
                || !(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        BlockPos feet = sp.blockPosition();
        long packedFeet = feet.asLong();
        Long prev = LAST_WALK_BLOCK_POS.put(sp.getUUID(), packedFeet);
        boolean posChanged = prev == null || prev != packedFeet;
        if (!posChanged && (sp.tickCount % 4 != 0)) {
            return;
        }
        AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(sp.server);
        if (data.getBlockAnnotations().isEmpty()) {
            return;
        }
        String dim = sp.serverLevel().dimension().location().toString();
        BlockPos below = feet.below();
        BlockAnnotation ann = data.getBlockAnnotation(dim, feet);
        BlockPos hitPos = feet;
        if (ann == null) {
            ann = data.getBlockAnnotation(dim, below);
            hitPos = below;
        }
        if (ann != null && MODE_SCRIPT_TRIGGER.equals(ann.mode())) {
            handleWalkOnBlock(sp.serverLevel(), hitPos, sp);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        if (sl.getGameTime() % 40L != 0L) {
            return;
        }
        AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(sl.getServer());
        if (data.getBlockAnnotations().isEmpty()) {
            return;
        }
        String dim = sl.dimension().location().toString();
        for (BlockAnnotation ann : new ArrayList<>(data.getBlockAnnotations().values())) {
            if (!dim.equals(ann.dim()) || !MODE_INFINITE_CONTAINER.equals(ann.mode())
                    || ann.containerTemplate() == null || !sl.isLoaded(ann.pos())) {
                continue;
            }
            BlockEntity be = sl.getBlockEntity(ann.pos());
            if (be instanceof Container cont) {
                ListTag tpl = ann.containerTemplate();
                boolean changed = false;
                for (int i = 0; i < tpl.size(); i++) {
                    CompoundTag entry = tpl.getCompound(i);
                    int slot = entry.getInt("Slot");
                    if (slot >= 0 && slot < cont.getContainerSize() && cont.getItem(slot).isEmpty()) {
                        ItemStack restored = StackData.load(entry);
                        if (!restored.isEmpty()) {
                            cont.setItem(slot, restored);
                            changed = true;
                        }
                    }
                }
                if (changed) {
                    cont.setChanged();
                }
            } else if (be != null) {
                IItemHandler handler = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).orElse(null);
                if (handler != null) {
                    ListTag tpl = ann.containerTemplate();
                    boolean changed = false;
                    for (int i = 0; i < tpl.size(); i++) {
                        CompoundTag entry = tpl.getCompound(i);
                        int slot = entry.getInt("Slot");
                        if (slot >= 0 && slot < handler.getSlots() && handler.getStackInSlot(slot).isEmpty()) {
                            ItemStack restored = StackData.load(entry);
                            if (!restored.isEmpty()) {
                                if (handler instanceof IItemHandlerModifiable modHandler) {
                                    modHandler.setStackInSlot(slot, restored);
                                    changed = true;
                                } else {
                                    ItemStack rem = handler.insertItem(slot, restored, false);
                                    if (rem.getCount() < restored.getCount()) {
                                        changed = true;
                                    }
                                }
                            }
                        }
                    }
                    if (changed) {
                        be.setChanged();
                    }
                }
            }
        }
    }
}

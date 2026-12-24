package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.mixin.BrewingStandProgressMixin;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/**
 * A closed portable menu has one authoritative inventory: the UI tag already on the host.
 * No second inventory survives the callback. Moving, severing or saving the host therefore
 * cannot reattach an older cached machine or mix the inventories of identical hosts.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class PortableMachineTicker {
    private static final String STAMP = "abovethememe:machine_tick";
    private static final int BATCH = 5;
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();
    private static final Map<ServerLevel, Holders> LEVELS = new IdentityHashMap<>();
    // A menu or an inventory change replaces the saved tag, invalidating this identity-only backoff.
    private static final Cache<CompoundTag, Long> RESTING = CacheBuilder.newBuilder().weakKeys().maximumSize(2048).build();

    private PortableMachineTicker() {}

    private static final class Holders {
        final Set<LivingEntity> living = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<ItemEntity> drops = Collections.newSetFromMap(new IdentityHashMap<>());
    }

    static void restore(BlockEntity machine, CompoundTag saved) {
        if (machine instanceof BrewingStandBlockEntity stand && saved.getInt("BrewTime") > 0
                && !stand.getItem(3).isEmpty()) {
            ((BrewingStandProgressMixin) stand).abovethememe$restoreIngredient(stand.getItem(3).getItem());
        }
    }

    private static boolean isLocal(@Nullable CompoundTag tag) {
        return tag != null && tag.getBoolean(TAG_UI_HAS_BE) && !tag.getBoolean(TAG_UI_REMOTE_LINK)
                && KIND_BLOCK_UI.equals(tag.getString(TAG_PAPER_KIND));
    }

    /** Account for a partial batch before a menu takes over. Its own ticker advances the current tick. */
    static void beforeOpen(ServerLevel level, LivingEntity holder, CompoundTag paper) {
        if (isLocal(paper) && paper.contains(STAMP, Tag.TAG_LONG))
            advance(level, holder.blockPosition(), paper, level.getGameTime() - 1, true);
    }

    static void markTick(ServerLevel level, CompoundTag paper) {
        if (isLocal(paper) && producer(paper.getCompound(TAG_UI_BE_NBT))) paper.putLong(STAMP, level.getGameTime());
    }

    private static boolean tagged(ItemStack stack) {
        return stack.getCount() == 1 && StackData.hasTag(stack)
                && StackData.getTag(stack).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS, Tag.TAG_LIST);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void observe(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var holder = Port.living(event);
        if (!(holder.level() instanceof ServerLevel level) || !holder.isAlive() || holder.isSpectator()) return;
        if (!(holder instanceof Player) && !holder.getPersistentData().contains(TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)) {
            boolean found = false;
            for (EquipmentSlot slot : SLOTS) {
                if (tagged(holder.getItemBySlot(slot))) { found = true; break; }
            }
            if (!found) return;
        }
        LEVELS.computeIfAbsent(level, unused -> new Holders()).living.add(holder);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity drop
                && tagged(drop.getItem()) && isLocal(ConceptItemGrafting.getGraftedBlockUiPaperTag(drop.getItem()))) {
            LEVELS.computeIfAbsent(level, unused -> new Holders()).drops.add(drop);
        }
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var holders = LEVELS.get(level);
        if (holders == null) return;
        if (event.getEntity() instanceof ItemEntity item) holders.drops.remove(item);
        if (event.getEntity() instanceof LivingEntity entity) holders.living.remove(entity);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        LEVELS.keySet().removeIf(level -> level.getServer() == event.getServer());
        RESTING.invalidateAll();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (LEVELS.isEmpty()) return;
        // Only entities observed by Forge this tick and already registered drops. No level entity search.
        for (var level : event.getServer().getAllLevels()) {
            Holders holders = LEVELS.get(level);
            if (holders == null) continue;
            var living = List.copyOf(holders.living);
            holders.living.clear();
            for (var holder : living) {
                if (!valid(level, holder) || holder.isSpectator()) continue;
                var data = holder.getPersistentData();
                if (data.contains(TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)) {
                    var paper = data.getCompound(TAG_PLAYER_GRAFTED_UI);
                    if (!BlockUiGraftManager.isPortableOpen(holder))
                        advance(level,holder.blockPosition(),paper,level.getGameTime(),false);
                    if ((level.getGameTime() + holder.getId()) % 40 == 0 && !holder.isInvisible()) {
                        var display = BlockAmbience.carriedMachine(paper);
                        if (display != null) BlockAmbience.pulse(level,holder.position(),display,holder);
                    }
                }
                if (holder instanceof Player player) {
                    // Includes hands, armour and offhand exactly once.
                    var inventory = player.getInventory();
                    boolean changed = false;
                    for (int i = 0; i < inventory.getContainerSize(); i++) {
                        changed |= carried(level, holder, inventory.getItem(i));
                    }
                    if (changed) inventory.setChanged();
                } else {
                    for (var slot : SLOTS) carried(level, holder, holder.getItemBySlot(slot));
                }
            }
            for (var item : List.copyOf(holders.drops)) {
                if (item.isRemoved() || item.level() != level || item.getItem().isEmpty()) {
                    holders.drops.remove(item);
                    continue;
                }
                if (valid(level, item) && level.isPositionEntityTicking(item.blockPosition())
                        && carried(level, item, item.getItem())) {
                    // SynchedEntityData compares by reference for a mutable item.
                    item.setItem(item.getItem().copy());
                }
            }
        }
    }

    private static boolean valid(ServerLevel level, Entity holder) {
        return holder.level() == level && holder.isAlive() && !holder.isRemoved() && level.isLoaded(holder.blockPosition());
    }

    private static boolean carried(ServerLevel level, Entity holder, ItemStack stack) {
        if (!tagged(stack)) return false;
        var tag = ConceptItemGrafting.getGraftedBlockUiPaperTag(stack);
        if (!isLocal(tag) || BlockUiGraftManager.isPortableOpen(stack)) return false;
        var previous = tag.getCompound(TAG_UI_BE_NBT);
        var state = tag.get(TAG_UI_STATE_NBT);
        if (!advance(level, holder.blockPosition(), tag, level.getGameTime(), false)) return false;
        PaperCargo.advanced(level,stack,tag);
        // A dropped item already stores exact server progress. Avoid rebroadcasting its entire
        // inventory to every observer just because a timer changed. Pickup gets the current tag.
        if (!(holder instanceof ItemEntity) || state != tag.get(TAG_UI_STATE_NBT)) return true;
        var updated = tag.getCompound(TAG_UI_BE_NBT);
        return !Objects.equals(previous.get("Items"), updated.get("Items"))
                || !Objects.equals(previous.get("Inventory"), updated.get("Inventory"));
    }

    private static boolean due(CompoundTag saved, int elapsed) {
        if (elapsed >= BATCH) return true;
        // Don't postpone a vanilla output, fuel transition or completed brew until the next batch.
        int burn = saved.getInt("BurnTime");
        int brew = saved.getInt("BrewTime");
        int remaining = saved.getInt("CookTimeTotal") - saved.getInt("CookTime");
        return burn > 0 && burn <= elapsed || brew > 0 && brew <= elapsed || remaining > 0 && remaining <= elapsed;
    }

    private static boolean producer(CompoundTag data) {
        if (data.contains("BrewTime", Tag.TAG_ANY_NUMERIC) || data.contains("CookTime", Tag.TAG_ANY_NUMERIC))
            return data.getInt("BrewTime") > 0 || data.getInt("CookTime") > 0 || data.getInt("BurnTime") > 0
                    || !data.getList("Items", Tag.TAG_COMPOUND).isEmpty();
        // Self-contained mod processors such as Avaritia collectors have their own inventory
        // format and progress counter. Never tick arbitrary storage, hoppers or remote links.
        return (data.contains("progress", Tag.TAG_ANY_NUMERIC) || data.contains("Progress", Tag.TAG_ANY_NUMERIC))
                && (data.contains("Items", Tag.TAG_LIST) || data.contains("Inventory", Tag.TAG_COMPOUND));
    }

    private static boolean advance(ServerLevel level, BlockPos pos, CompoundTag paper, long now, boolean opening) {
        if (!isLocal(paper) || !level.isLoaded(pos)) return false;
        var saved = paper.getCompound(TAG_UI_BE_NBT);
        if (!producer(saved)) return false;
        var retry = RESTING.getIfPresent(saved);
        if (!opening && retry != null && retry > now && retry - now <= 20) return false;
        long elapsed = paper.contains(STAMP, Tag.TAG_LONG) ? now - paper.getLong(STAMP) : BATCH + 1;
        if (elapsed == 0 || opening && (elapsed < 1 || elapsed > BATCH)) return false;
        // A reload, long time in storage or dimension change never yields offline production.
        boolean first = elapsed < 1 || elapsed > BATCH;
        if (!opening && !first && !due(saved, (int) elapsed)) return false;
        RESTING.put(saved, now + 20);
        try {
            var id = ResourceLocation.tryParse(paper.getString(TAG_BLOCK_SOURCE_ID));
            if (id == null || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id)) return false;
            var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            if (block == null) return false;
            var stateTag = paper.getCompound(TAG_UI_STATE_NBT);
            var state = stateTag.isEmpty() ? block.defaultBlockState()
                    : NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), stateTag);
            if (state.getBlock() != block || !state.hasBlockEntity()) return false;
            var machine = VirtualMachineScope.create(level, pos, state, saved);
            if (machine == null) return false;
            try {
                if (!(machine instanceof AbstractFurnaceBlockEntity) && !(machine instanceof BrewingStandBlockEntity)
                        && (!(machine instanceof MenuProvider) || "minecraft".equals(id.getNamespace()))) return false;
                int steps = first ? 1 : (int) elapsed;
                var next = VirtualMachineScope.call(level, pos, state, machine,
                        () -> run(level, pos, machine, steps, saved.getInt("BurnTime") > 0));
                if (next == null || machine.isRemoved() || paper.get(TAG_UI_BE_NBT) != saved) return false;
                var actual = machine.getBlockState();
                if (actual.getBlock() != block) return false;
                boolean changed = !next.equals(saved) || actual != state;
                if (changed) {
                    paper.put(TAG_UI_BE_NBT, next);
                    if (actual != state) paper.put(TAG_UI_STATE_NBT, NbtUtils.writeBlockState(actual));
                }
                if (changed) paper.putLong(STAMP, now);
                return changed;
            } finally {
                Port.invalidateCaps(machine);
            }
        } catch (RuntimeException | LinkageError unavailable) {
            AboveTheMemeMod.LOGGER.debug("Cannot advance carried machine {}: {}",
                    paper.getString(TAG_BLOCK_SOURCE_ID), unavailable.toString());
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static CompoundTag run(ServerLevel level, BlockPos pos, BlockEntity machine, int steps, boolean lit) {
        BlockEntityType<BlockEntity> type = (BlockEntityType<BlockEntity>) machine.getType();
        if (machine instanceof AbstractFurnaceBlockEntity && machine.getBlockState().hasProperty(BlockStateProperties.LIT)) {
            // A furnace carried out of an open menu may have an older block-state snapshot.
            var state = machine.getBlockState();
            machine.setBlockState(state.setValue(BlockStateProperties.LIT, lit));
        }
        for (int i = 0; i < steps; i++) {
            BlockState state = machine.getBlockState();
            BlockEntityTicker<BlockEntity> ticker = state.getTicker(level, type);
            if (ticker == null || machine.isRemoved()) return null;
            ticker.tick(level, pos, state, machine);
        }
        return Port.saveWithId(machine);
    }
}

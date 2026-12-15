package com.abovethememe.core.aimu;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Only the sensation travels. A borrowed response never initiates a physical tattoo's social behavior. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AimuCuts implements RuleLayer {
    private static final String INVERT = "invert";
    private static final String PAPER = "abovethememe:aimu_ticket";
    private static final String HAND = "abovethememe:aimu_hand";
    private static final String HINT = "受伤仍扣血，换来心跳加速。可贴回空心贴、转给生物、单件手持物或落脚处。";
    private static final Map<MinecraftServer, Ledger> BOOKS = new WeakHashMap<>();

    private record Site(ResourceLocation block, UUID owner) {
        boolean matches(BlockState state) {
            return block.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        }
    }

    /** A successful transfer consumes its old credential, even across dimensions and server restarts. */
    private static final class Ledger extends SavedData {
        final Set<UUID> papers = new HashSet<>();
        final Set<UUID> hands = new HashSet<>();
        final Set<UUID> bodies = new HashSet<>();
        final Map<ResourceLocation, Map<BlockPos, Site>> floors = new HashMap<>();

        private static void readIds(CompoundTag tag, String key, Set<UUID> ids) {
            for (var entry : tag.getList(key, Tag.TAG_INT_ARRAY)) {
                if (((net.minecraft.nbt.IntArrayTag)entry).size() == 4) ids.add(NbtUtils.loadUUID(entry));
            }
        }

        private static ListTag writeIds(Set<UUID> ids) {
            ListTag list = new ListTag();
            for (UUID id : ids) list.add(NbtUtils.createUUID(id));
            return list;
        }

        static Ledger load(CompoundTag tag) {
            var book = new Ledger();
            readIds(tag, "Papers", book.papers);
            readIds(tag, "Hands", book.hands);
            readIds(tag, "Bodies", book.bodies);
            for (var entry : tag.getList("Sites", Tag.TAG_COMPOUND)) {
                CompoundTag row = (CompoundTag)entry;
                var dim = ResourceLocation.tryParse(row.getString("Dim"));
                var block = ResourceLocation.tryParse(row.getString("Block"));
                if (dim == null || block == null || !row.hasUUID("Owner") || !row.contains("At", Tag.TAG_LONG)) continue;
                book.floors.computeIfAbsent(dim, ignored -> new HashMap<>())
                        .put(BlockPos.of(row.getLong("At")), new Site(block, row.getUUID("Owner")));
            }
            return book;
        }

        @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            tag.put("Papers", writeIds(papers));
            tag.put("Hands", writeIds(hands));
            tag.put("Bodies", writeIds(bodies));
            var entries = new ListTag();
            floors.forEach((dim, sites) -> sites.forEach((pos, site) -> {
                CompoundTag row = new CompoundTag();
                row.putString("Dim", dim.toString());
                row.putLong("At", pos.asLong());
                row.putString("Block", site.block().toString());
                row.putUUID("Owner", site.owner());
                entries.add(row);
            }));
            tag.put("Sites", entries);
            return tag;
        }

        boolean holds(ItemStack stack) {
            CompoundTag tag = StackData.getTag(stack);
            return stack.getCount() == 1 && tag != null && tag.hasUUID(HAND) && hands.contains(tag.getUUID(HAND));
        }
    }

    private static Ledger book(MinecraftServer server) {
        return BOOKS.computeIfAbsent(server, s -> s.overworld().getDataStorage()
                .computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(Ledger::new, (tag, provider) -> Ledger.load(tag)), "abovethememe_aimu_cuts"));
    }

    @SubscribeEvent public static void start(ServerStartedEvent e) { book(e.getServer()); }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { BOOKS.remove(e.getServer()); }

    private static void release(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        var data = BOOKS.get(level.getServer());
        if (data != null && data.bodies.remove(entity.getUUID())) data.setDirty();
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e) {
        if (e.getEntity() instanceof LivingEntity host && !(host instanceof Player)
                && (host.getRemovalReason() == Entity.RemovalReason.KILLED
                || host.getRemovalReason() == Entity.RemovalReason.DISCARDED)) release(host);
    }

    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone e) {
        if (e.isWasDeath()) release(e.getOriginal());
    }

    public static boolean anchored(ServerLevel level, BlockPos pos) {
        var data=BOOKS.get(level.getServer());
        if (data==null || data.floors.isEmpty()) return false;
        var sites=data.floors.get(level.dimension().location());
        return sites!=null && sites.containsKey(pos);
    }

    public static void moveFloor(ServerLevel level, BlockPos from, BlockPos to) {
        if (!anchored(level,from)) return;
        var data=BOOKS.get(level.getServer());
        var sites=data.floors.get(level.dimension().location());
        sites.put(to.immutable(),sites.remove(from));
        data.setDirty();
    }

    /** Called after committed block changes, including silent command edits. No chunk or save loads. */
    public static void replaced(ServerLevel level, BlockPos pos, BlockState state) {
        var data = BOOKS.get(level.getServer());
        if (data == null || data.floors.isEmpty()) return;
        var sites = data.floors.get(level.dimension().location());
        if (sites == null) return;
        var site = sites.get(pos);
        if (site != null && !site.matches(state)) {
            sites.remove(pos);
            if (sites.isEmpty()) data.floors.remove(level.dimension().location());
            data.setDirty();
        }
    }

    /** Called during ordinary mob ticks. No persistent entity tag is allocated by a lookup. */
    public static boolean grants(LivingEntity host) {
        if (!(host.level() instanceof ServerLevel level) || host.isSpectator() || !host.isAlive()) return false;
        var data = BOOKS.get(level.getServer());
        if (data == null) return false;
        if (data.bodies.contains(host.getUUID())) return true;
        if (!data.hands.isEmpty() && (data.holds(host.getMainHandItem()) || data.holds(host.getOffhandItem()))) return true;
        if (data.floors.isEmpty() || !host.onGround() || host.isPassenger()) return false;
        var sites = data.floors.get(level.dimension().location());
        if (sites == null) return false;
        BlockPos at = host.getOnPos();
        var site = sites.get(at);
        return site != null && level.hasChunkAt(at) && site.matches(level.getBlockState(at));
    }

    private static boolean accessible(Focus f, LivingEntity host) {
        var actor = f.actor();
        if (host.level() != f.level() || !ConceptKnifeDispatcher.canConceptKnifeCut(actor, host)) return false;
        if (host == actor) return true;
        if (host.distanceToSqr(actor) > 100 || !actor.hasLineOfSight(host)
                || !f.level().mayInteract(actor, host.blockPosition())) return false;
        return !(host instanceof OwnableEntity pet) || pet.getOwnerUUID() == null || actor.getUUID().equals(pet.getOwnerUUID());
    }

    private static boolean editable(Focus f) {
        return f.block() && f.actor().mayBuild() && f.pos().distToCenterSqr(f.actor().position()) <= 100
                && f.level().hasChunkAt(f.pos()) && f.level().getWorldBorder().isWithinBounds(f.pos())
                && f.level().mayInteract(f.actor(), f.pos());
    }

    private static boolean removable(Focus f, Ledger data) {
        if (!editable(f)) return false;
        var sites = data.floors.get(f.level().dimension().location());
        if (sites == null) return false;
        var site = sites.get(f.pos());
        return site != null && (site.owner().equals(f.actor().getUUID()) || f.actor().hasPermissions(2))
                && site.matches(f.level().getBlockState(f.pos()));
    }

    private static boolean intact(ItemStack item) {
        return item.is(ModItems.AIMU_TATTOO.get()) && item.getCount() == 1 && !AimuTattoo.blank(item);
    }

    @Override public String prefix() { return "aimu:"; }

    @Override public void list(Focus f, List<TraitEntry> rows) {
        var data = book(f.level().getServer());
        boolean nativeInk = false;
        if (f.item()) {
            nativeInk = intact(f.stack());
            if (!nativeInk && !data.holds(f.stack())) return;
        } else if (f.target() instanceof LivingEntity host && accessible(f, host)) {
            nativeInk = intact(AimuTattoo.worn(host));
            if (!nativeInk && !data.bodies.contains(host.getUUID())) return;
        } else if (!removable(f, data)) return;
        row(rows, INVERT, nativeInk ? "[爱慕] 痛觉反转" : "[爱慕] 取回痛觉反转",
                nativeInk ? "切下后留下空心贴，停止主动邀打。" + HINT : HINT);
    }

    @Override public ItemStack cut(Focus f, String key) {
        if (!INVERT.equals(key)) return ItemStack.EMPTY;
        var data = book(f.level().getServer());
        if (f.item()) {
            var item = f.stack();
            if (intact(item)) StackData.getOrCreateTag(item).putBoolean(AimuTattoo.BLANK, true);
            else if (data.holds(item)) {
                data.hands.remove(StackData.getTag(item).getUUID(HAND));
                StackData.removeTagKey(item, HAND);
            } else return ItemStack.EMPTY;
        } else if (f.target() instanceof LivingEntity host && accessible(f, host)) {
            var patch = AimuTattoo.worn(host).copy();
            if (intact(patch)) {
                StackData.getOrCreateTag(patch).putBoolean(AimuTattoo.BLANK, true);
                AimuTattoo.replace(host, patch);
            } else if (data.bodies.remove(host.getUUID())) AimuTattoo.refresh(host);
            else return ItemStack.EMPTY;
        } else if (removable(f, data)) {
            var dim = f.level().dimension().location();
            var sites = data.floors.get(dim);
            sites.remove(f.pos());
            if (sites.isEmpty()) data.floors.remove(dim);
        } else return ItemStack.EMPTY;

        var paper = paper(INVERT, "爱慕 · 痛觉反转", HINT);
        UUID ticket = UUID.randomUUID();
        data.papers.add(ticket);
        StackData.getOrCreateTag(paper).putUUID(PAPER, ticket);
        data.setDirty();
        return paper;
    }

    @Override public boolean apply(Focus f, ItemStack paper, String key) {
        if (!INVERT.equals(key) || paper.getCount() != 1 || !StackData.hasTag(paper) || !StackData.getTag(paper).hasUUID(PAPER)) return false;
        var data = book(f.level().getServer());
        UUID ticket = StackData.getTag(paper).getUUID(PAPER);
        if (!data.papers.contains(ticket)) return false;
        if (f.item()) {
            var item = f.stack();
            if (item.getCount() != 1 || item == paper) return false;
            if (item.is(ModItems.AIMU_TATTOO.get())) {
                if (!AimuTattoo.blank(item)) return false;
                StackData.removeTagKey(item, AimuTattoo.BLANK);
            } else {
                if (OobFrameConcept.isNativeOobItem(item) || ConceptBladeAttachment.isConceptBlade(item)
                        || !ConceptKnifeDispatcher.isDissectableItemStack(item) || data.holds(item)) return false;
                UUID id = UUID.randomUUID();
                StackData.getOrCreateTag(item).putUUID(HAND, id);
                data.hands.add(id);
            }
        } else if (f.target() instanceof LivingEntity host && accessible(f, host)) {
            var patch = AimuTattoo.worn(host).copy();
            if (data.bodies.contains(host.getUUID()) || intact(patch)) return false;
            if (!patch.isEmpty()) {
                StackData.removeTagKey(patch, AimuTattoo.BLANK);
                AimuTattoo.replace(host, patch);
            } else {
                data.bodies.add(host.getUUID());
                AimuTattoo.refresh(host);
            }
        } else if (editable(f)) {
            var state = f.level().getBlockState(f.pos());
            if (state.isAir() || state.getCollisionShape(f.level(), f.pos()).isEmpty()) return false;
            var sites = data.floors.computeIfAbsent(f.level().dimension().location(), ignored -> new HashMap<>());
            var site = new Site(BuiltInRegistries.BLOCK.getKey(state.getBlock()), f.actor().getUUID());
            if (sites.putIfAbsent(f.pos().immutable(), site) != null) return false;
        } else return false;
        data.papers.remove(ticket);
        data.setDirty();
        return true;
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        if (!StackData.hasTag(stack)) return;
        if (stack.is(ModItems.AIMU_TATTOO.get()) && AimuTattoo.blank(stack) && ConceptSight.canSee(event.getEntity()))
            event.getToolTip().add(Component.translatable("tooltip.abovethememe.aimu.hollow").withStyle(ChatFormatting.GRAY));
        if (StackData.getTag(stack).hasUUID(HAND) && ConceptSight.canSee(event.getEntity()))
            event.getToolTip().add(Component.translatable("tooltip.abovethememe.aimu.borrowed").withStyle(ChatFormatting.GOLD));
    }
}

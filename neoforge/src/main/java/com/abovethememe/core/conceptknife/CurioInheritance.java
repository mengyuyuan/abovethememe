package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.network.BorrowedCuriosPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.AboveTheMemeMod;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.*;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;

/**
 * Each wearer gets a view of the exact papers currently within reach.
 * The original Curios inventory is never resized to store proxy items.
 * The view lives across ticks so capability fields and event-side wear survive.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class CurioInheritance {
    private static final String CAPS = "source_item_caps";
    private static final Map<LivingEntity,CurioInheritance> ACTIVE = new IdentityHashMap<>();
    private final Map<Item,Binding> worn = new LinkedHashMap<>();
    private final Set<Item> seen = new HashSet<>();
    private List<Object> projected = List.of();
    private BorrowedCuriosPacket sent;
    private final LivingEntity owner;
    private final ServerLevel level;
    private boolean updating;

    private CurioInheritance(LivingEntity owner, ServerLevel level) {
        this.owner = owner;
        this.level = level;
    }

    public static boolean severed(ItemStack stack) {
        return ItemMechanicInspector.isSpecialSevered(stack);
    }

    /** Also called from capability lookups: do not trigger a new inventory lookup here. */
    public static List<Object> results(LivingEntity owner) {
        if (owner==null || owner.level()==null) return List.of();
        if (owner.level().isClientSide)
            return com.abovethememe.client.render.BorrowedCurioLayers.results(owner);
        if (!(owner.level() instanceof ServerLevel world) || !world.getServer().isSameThread()) return List.of();
        var active = ACTIVE.get(owner);
        return active==null ? List.of() : active.projected;
    }

    private void project() {
        projected = worn.values().stream().map(b->b.result).toList();
    }

    private final class Binding {
        final Item item;
        final CompoundTag state;
        final boolean learned;
        final boolean block;
        final int generation = CurioApiBridge.generation();
        final int index;
        final String tagKey;
        final Map<Attribute,List<AttributeModifier>> attributes = new HashMap<>();
        final Multimap<String,AttributeModifier> slots = LinkedHashMultimap.create();
        Object result;
        ItemStack stack;
        CompoundTag previousTag, previousCaps;
        boolean equipped;
        boolean refresh;

        Binding(Item item, CompoundTag state, Object anchor, boolean learned, int index) {
            this.item = item;
            this.state = state;
            this.learned = learned;
            this.block = anchor instanceof BlockPos;
            this.index = index;
            tagKey = learned ? "itemNbt" : TAG_SOURCE_ITEM_NBT;
            load();
            result = CurioApiBridge.choose(owner,stack,index);
        }

        private void load() {
            CompoundTag entry = new CompoundTag();
            entry.putString("itemId",String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)));
            if (state.contains(tagKey)) entry.put("itemNbt",state.getCompound(tagKey));
            if (state.contains(CAPS)) entry.put(CAPS,state.getCompound(CAPS));
            stack = PlayerUniversalTraitHandler.createProxyFromEntry(entry);
            previousTag = StackData.hasTag(stack) ? StackData.getTag(stack).copy() : null;
            previousCaps = ConceptItemGrafting.extractProxyCaps(stack);
        }

        private static boolean different(CompoundTag before, CompoundTag after) {
            return before==null || before.isEmpty() ? after!=null && !after.isEmpty() : !before.equals(after);
        }

        /** If another wearer paid a cost on the same platform, see their updated state. */
        void reconcile() {
            if (!different(previousTag,state.getCompound(tagKey)) && !different(previousCaps,state.getCompound(CAPS))) return;
            String id = CurioApiBridge.identifier(result);
            load();
            result = CurioApiBridge.create(owner,id,index,stack);
            refresh = true;
            project();
        }

        // Keep changes made via findFirstCurio(...).stack(), not just changes made in curioTick.
        boolean store() {
            if (ItemPowerActivation.spent(state)) return false;
            if (stack.isEmpty() || !stack.is(item) || stack.isDamageableItem() && stack.getDamageValue()>=stack.getMaxDamage()) {
                state.putBoolean(ItemPowerActivation.SPENT,true);
            } else {
                CompoundTag caps = ConceptItemGrafting.extractProxyCaps(stack);
                if (!different(previousTag,StackData.getTag(stack)) && !different(previousCaps,caps)) return false;
                var entry = new CompoundTag();
                if (state.contains(tagKey)) entry.put("itemNbt",state.getCompound(tagKey));
                if (state.contains(CAPS)) entry.put(CAPS,state.getCompound(CAPS));
                PlayerUniversalTraitHandler.persistEntryItemPowerNbt(entry,stack,previousTag,previousCaps);
                if (learned) {
                    if (!ItemPowerActivation.portable(entry.getCompound("itemNbt")) ||
                            !ItemPowerActivation.portable(entry.getCompound(CAPS))) state.putBoolean(ItemPowerActivation.SPENT,true);
                    else for (String key : new String[]{"itemNbt",CAPS}) {
                        if (entry.contains(key)) state.put(key,entry.getCompound(key).copy());
                        else state.remove(key);
                    }
                } else ItemPowerActivation.save(null,state,entry);
                previousTag = StackData.hasTag(stack) ? StackData.getTag(stack).copy() : null;
                previousCaps = caps;
                refresh = true;
            }
            if (block) BlockSeverSavedData.get(level).setDirty();
            return true;
        }

        // Only remove modifiers owned by this session. Matching by UUID alone can remove
        // an unrelated piece of equipment which replaced a modifier in the same tick.
        private void clearAttributes() {
            attributes.forEach((type,entries)->{
                var target = owner.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(type));
                if (target!=null) for (var value : entries)
                    if (Port.getModifier(target, value.id())==value) Port.removeModifier(target, value);
            });
            attributes.clear();
        }

        private void updateModifiers() {
            var next = CurioApiBridge.modifiers(result);
            clearAttributes();
            Multimap<String,AttributeModifier> additions = LinkedHashMultimap.create();
            for (var entry : next.entries()) {
                var type = entry.getKey();
                var value = entry.getValue();
                var slot = CurioApiBridge.slotAttribute(type);
                if (slot!=null) { additions.put(slot,value); continue; }
                var target = owner.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(type));
                if (target==null || Port.getModifier(target, value.id())!=null) continue;
                target.addTransientModifier(value);
                attributes.computeIfAbsent(type,key->new ArrayList<>()).add(value);
            }
            if (!equivalent(slots,additions)) {
                CurioApiBridge.changeSlots(owner,slots,false);
                slots.clear();
                slots.putAll(additions);
                if (!CurioApiBridge.changeSlots(owner,slots,true)) slots.clear();
            }
            refresh = false;
        }

        private boolean equivalent(Multimap<String,AttributeModifier> left, Multimap<String,AttributeModifier> right) {
            if (left.size()!=right.size()) return false;
            for (var pair : left.entries()) {
                var prior = pair.getValue();
                if (right.get(pair.getKey()).stream().noneMatch(value->prior.id().equals(value.id())
                        && prior.amount()==value.amount() && prior.operation()==value.operation())) return false;
            }
            return true;
        }

        boolean advance() {
            if (equipped) {
                store();
                if (ItemPowerActivation.spent(state)) return false;
                reconcile();
            }
            if (!equipped || refresh) updateModifiers();
            if (!equipped) {
                equipped = true;
                CurioApiBridge.equipped(result,true);
            }
            return CurioApiBridge.tick(result);
        }

        void release() {
            clearAttributes();
            try {
                CurioApiBridge.changeSlots(owner,slots,false);
            } catch (RuntimeException | LinkageError error) { CurioApiBridge.warn(item,"removeSlots",error); }
            slots.clear();
            try {
                if (equipped) CurioApiBridge.equipped(result,false);
                store();
            } catch (RuntimeException | LinkageError error) { CurioApiBridge.warn(item,"unequip",error); }
            equipped = false;
        }
    }

    private void drop(Item source) {
        var binding = worn.remove(source);
        if (binding==null) return;
        project();
        binding.release();
    }

    private int nextIndex() {
        int index = 1024;
        for (;;) {
            boolean free = true;
            for (var binding : worn.values()) if (binding.index==index) { free=false; break; }
            if (free) return index;
            ++index;
        }
    }

    boolean use(Item item, CompoundTag state, Object anchor, boolean learned) {
        if (seen.contains(item) || !ItemPowerActivation.portable(state.getCompound(learned ? "itemNbt" : TAG_SOURCE_ITEM_NBT))
                || !ItemPowerActivation.portable(state.getCompound(CAPS))) return false;
        if (!ItemPowerActivation.enterCallback(state)) return false;
        try {
            if (CurioQueries.physical(owner,item)) {
                seen.add(item);
                drop(item);
                return false;
            }
            var binding = worn.get(item);
            if (binding!=null && (binding.state!=state || binding.generation!=CurioApiBridge.generation())) {
                drop(item);
                binding = null;
            }
            if (binding==null) {
                binding = new Binding(item,state,anchor,learned,nextIndex());
                if (binding.result==null) return false;
                worn.put(item,binding);
                project();
            }
            seen.add(item);
            boolean ok = binding.advance();
            boolean changed = binding.store();
            if (!ok || ItemPowerActivation.spent(state)) drop(item);
            return changed;
        } catch (RuntimeException | LinkageError error) {
            CurioApiBridge.warn(item,"wear",error);
            drop(item);
            return false;
        } finally { ItemPowerActivation.leaveCallback(); }
    }

    private void update(boolean blocks, Iterable<ItemStack> accessories) {
        if (updating) return;
        updating = true;
        seen.clear();
        try {
            var visit = BorrowedItemCallbacks.Session.accessories(level,owner,this);
            InheritanceEngine.equipment(visit,InheritanceEngine.HELD_FIRST,accessories);
            if (!visit.stopped()) visit.learned();
            InheritanceEngine.surroundings(visit,blocks);
        } finally {
            for (var item : List.copyOf(worn.keySet())) if (!seen.contains(item)) drop(item);
            updating = false;
        }
    }

    private void sync() {
        if (owner instanceof FakePlayer || (projected.isEmpty() && sent==null)) return;
        var snapshot = new BorrowedCuriosPacket(owner,projected);
        if (snapshot.matches(sent)) return;
        sent = projected.isEmpty() ? null : snapshot;
        ModNetwork.sendToTracking(owner,snapshot);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var entity = Port.living(event);
        if (!(entity.level() instanceof ServerLevel level) || !CurioApiBridge.available()) return;
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            release(entity,true);
            return;
        }
        boolean blocks = hasAnyGraftInLevel(level,GRAFT_ABILITY) &&
                (hasGraftFlag(level,entity.blockPosition(),GRAFT_ABILITY)
                || hasGraftFlag(level,BlockPos.containing(entity.getX(),entity.getY()-.04,entity.getZ()),GRAFT_ABILITY));
        var wear = ACTIVE.get(entity);
        Iterable<ItemStack> accessories = CurioQueries.equipped(entity);
        if (wear==null) {
            if (!blocks && !entity.isPassenger() && !entity.getPersistentData().contains(TAG_PLAYER_ITEM_POWERS)
                    && !accessories.iterator().hasNext()) {
                boolean gear = false;
                for (var slot : InheritanceEngine.HELD_FIRST) if (InheritanceEngine.tagged(entity.getItemBySlot(slot))) {gear=true;break;}
                if (!gear) return;
            }
            wear = new CurioInheritance(entity,level);
            ACTIVE.put(entity,wear);
        }
        wear.update(blocks,accessories);
        if (ACTIVE.get(entity)!=wear) return;
        wear.sync();
        if (wear.worn.isEmpty()) ACTIVE.remove(entity);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void afterEvents(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        for (var wear : List.copyOf(ACTIVE.values())) {
            for (var binding : List.copyOf(wear.worn.values())) {
                try {
                    if (!binding.store()) continue;
                    if (ItemPowerActivation.spent(binding.state)) wear.drop(binding.item);
                } catch (RuntimeException | LinkageError error) {
                    CurioApiBridge.warn(binding.item,"persist",error);
                }
            }
        }
    }

    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var wear = ACTIVE.get(event.getTarget());
        if (wear!=null && wear.sent!=null) ModNetwork.sendToPlayer(player,wear.sent);
    }

    /** Flush an event's last change before moving the paper, even if extraction
     * and the source's final durability loss happened within the same tick. */
    static void detach(CompoundTag paper) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server==null || !server.isSameThread() || ACTIVE.isEmpty() || paper.isEmpty()
                || ItemPowerActivation.inUse(paper)) return;
        for (var wear : List.copyOf(ACTIVE.values())) {
            for (var binding : List.copyOf(wear.worn.values())) {
                if (binding.state!=paper) continue;
                wear.drop(binding.item);
                wear.sync();
                if (!wear.updating && wear.worn.isEmpty()) ACTIVE.remove(wear.owner);
                break;
            }
        }
    }

    private static void release(LivingEntity entity,boolean notify) {
        var wear = ACTIVE.get(entity);
        if (wear==null) return;
        for (var item : List.copyOf(wear.worn.keySet())) wear.drop(item);
        ACTIVE.remove(entity);
        if (notify) wear.sync();
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide) release(event.getEntity(),true);
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof LivingEntity entity) release(entity,false);
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { ACTIVE.clear(); }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.BorrowedItemsPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.*;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** An item callback is run on its actual wearer. The mutable source stays on its
 * paper: changing wearer does not refill it or create another extractable copy. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BorrowedItemCallbacks {
    private BorrowedItemCallbacks() {}
    private enum Hook { TICK, LEFT, HIT, SWING, TOOL, USE_ON, FLIGHT, CURIO, RULE }
    private static final String CAPS = "source_item_caps";
    private static final Map<ServerPlayer,List<ItemStack>> SENT = new WeakHashMap<>();
    private static final Map<Player,List<ItemStack>> LOCAL = new WeakHashMap<>();
    private static final Set<String> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<Boolean> CALLING = new ThreadLocal<>();

    private static boolean handles(Hook hook, LivingEntity owner, Item item) {
        return item != null && switch (hook) {
            case TICK -> owner instanceof Player ? ItemCallbacks.inventory(item) || ItemCallbacks.armor(item)
                    : ItemCallbacks.vanillaInventory(item);
            case LEFT -> ItemCallbacks.leftClick(item);
            case HIT -> ItemCallbacks.hit(item);
            case SWING -> ItemCallbacks.swing(item);
            case TOOL -> ItemCallbacks.tool(item);
            case USE_ON -> ItemPowerActivation.blockAction(item);
            case FLIGHT -> ItemCallbacks.flight(item);
            case CURIO -> CurioApiBridge.supports(item);
            case RULE -> false;
        };
    }

    private static void report(Item item, Hook hook, Throwable error) {
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item) + "/" + hook;
        if (REPORTED.add(key)) AboveTheMemeMod.LOGGER.warn("Borrowed item callback failed for {}",key,error);
    }

    static final class Session {
        final ServerLevel level;
        final LivingEntity owner;
        final Hook hook;
        final Entity target;
        Set<Item> visited;
        List<ItemStack> visuals;
        boolean cancelled;
        BorrowedMining tool;
        BorrowedInteraction interaction;
        FlightInheritance flight;
        CurioInheritance curios;
        java.util.function.Predicate<Item> supports;
        java.util.function.Predicate<ItemStack> rule;
        ToolRatings.Part wearable;

        static Session rule(ServerLevel level,LivingEntity owner,java.util.function.Predicate<Item> supports,
                            java.util.function.Predicate<ItemStack> test) {
            var visit = new Session(level,owner,Hook.RULE,null);
            visit.supports = supports;
            visit.rule = test;
            return visit;
        }

        static Session accessories(ServerLevel level, LivingEntity owner, CurioInheritance curios) {
            var visit = new Session(level,owner,Hook.CURIO,null);
            visit.curios = curios;
            return visit;
        }

        static Session wings(ServerLevel level, LivingEntity owner, FlightInheritance flight) {
            var visit = new Session(level,owner,Hook.FLIGHT,null);
            visit.flight = flight;
            return visit;
        }

        Session(ServerLevel level, LivingEntity owner, Hook hook, @Nullable Entity target) {
            this.level = level;
            this.owner = owner;
            this.hook = hook;
            this.target = target;
        }

        boolean stopped() {
            return cancelled || !owner.isAlive() || owner.isRemoved() || owner.level()!=level;
        }

        private void remember(ItemStack stack) {
            if (hook!=Hook.TICK || !(owner instanceof ServerPlayer) || owner instanceof FakePlayer) return;
            if (visuals==null) visuals = new ArrayList<>();
            visuals.add(stack);
        }

        // Permanent grant first, then feet, support block and vehicle. Process each
        // source ID once per event, irrespective of how many such sheets are in reach.
        boolean use(CompoundTag state, Object anchor, boolean learned) {
            if (ItemPowerActivation.spent(state) || ItemPowerActivation.inUse(state)) return false;
            if (state.getString(TAG_KEY_ID).startsWith(PlacementPower.KEY)) {
                // Only the deliberate secondary use may spend a placement. No equipment ticks or G casts.
                if (interaction==null) return false;
                cancelled = interaction.place(state,learned)!=InteractionResult.PASS;
                return ItemPowerActivation.spent(state);
            }
            String name = state.getString(learned ? "itemId" : TAG_SOURCE_ITEM_ID);
            var source = ItemPowerActivation.resolve(name);
            if (tool != null && !tool.accepts(state) || flight != null && !flight.accepts(state)) return false;
            boolean cooling = source != null && owner instanceof Player user && user.getCooldowns().isOnCooldown(source);
            if (interaction != null && (cooling || level.getGameTime() < state.getLong(ItemPowerActivation.READY))) return false;
            boolean invoke = rule==null ? handles(hook,owner,source) : source!=null && supports.test(source);
            boolean input = hook==Hook.TICK && owner instanceof ServerPlayer && !(owner instanceof FakePlayer)
                    && (ItemCallbacks.leftClick(source) || ItemCallbacks.swing(source) || ItemCallbacks.tool(source)
                    || ItemPowerActivation.blockAction(source) || WearableRules.supports(source));
            if (!invoke && !input) return false;
            if (curios != null) return curios.use(source,state,anchor,learned);
            // A stripped copy cannot claim the source ID ahead of a working copy.
            if (wearable!=null && wearable.missing(state,learned)) return false;
            if (hook==Hook.HIT && ToolRatings.Part.HIT.missing(state,learned)) return false;
            if (flight == null) {
                if (rule==null && ConceptItemGrafting.hasHeldSource(owner,source,hook==Hook.HIT)) return false;
                if (visited == null) visited = new HashSet<>();
                if (!visited.add(source)) return false;
            }
            var entry = InheritanceEngine.sourceEntry(state,learned);
            CompoundTag before = entry.contains("itemNbt") ? entry.getCompound("itemNbt") : null;
            CompoundTag caps = entry.contains(CAPS) ? entry.getCompound(CAPS) : null;
            if (!ItemPowerActivation.portable(before) || !ItemPowerActivation.portable(caps)) return false;
            if (flight != null && flight.probing()) {
                try {
                    cancelled = flight.offer(state,PlayerUniversalTraitHandler.createProxyFromEntry(entry));
                } catch (RuntimeException | LinkageError incompatible) {
                    report(source,hook,incompatible);
                }
                return false;
            }
            if (tool != null && tool.probing()) {
                try {
                    tool.consider(state,PlayerUniversalTraitHandler.createProxyFromEntry(entry));
                } catch (RuntimeException | LinkageError incompatible) {
                    report(source,hook,incompatible);
                }
                return false;
            }
            if (!ItemPowerActivation.enterCallback(state)) return false;
            try {
                boolean held = HeldItemPower.channels(level,anchor,state);
                ItemStack stack = held ? HeldItemPower.channelItem(level,anchor,state)
                        : PlayerUniversalTraitHandler.createProxyFromEntry(entry);
                if (stack.isEmpty() || !stack.is(source)) return false;
                if (!invoke) { remember(stack); return false; }
                int slot = flight != null ? BorrowedEquipment.index(owner,net.minecraft.world.entity.EquipmentSlot.CHEST)
                        : owner instanceof Player p ? p.getInventory().selected : 0;
                ItemStack result = stack;
                try {
                    if (hook == Hook.TICK) {
                        result = ItemGraftTick.run(level,owner,stack,slot,true);
                    } else if (rule!=null) {
                        cancelled = rule.test(stack);
                    } else try (var equipment = BorrowedEquipment.open(owner,slot,stack)) {
                        switch (hook) {
                            case LEFT -> cancelled = UseEmissions.borrowedLeft(stack,(Player)owner,target);
                            case HIT -> ToolWorkHooks.wholeHit(stack,(LivingEntity)target,owner);
                            case SWING -> cancelled = ToolWorkHooks.borrowedSwing(stack,owner,InteractionHand.MAIN_HAND);
                            case TOOL -> cancelled = tool.invoke(stack);
                            case USE_ON -> cancelled = interaction.invoke(stack,equipment);
                            case FLIGHT -> {
                                cancelled = true;
                                flight.advance(stack);
                            }
                            default -> throw new AssertionError(hook);
                        }
                        result = equipment.result();
                    }
                } catch (RuntimeException | LinkageError incompatible) {
                    report(source,hook,incompatible);
                }
                if (result == null || result.isEmpty() || !result.is(source)
                        || result.isDamageableItem() && result.getDamageValue() >= result.getMaxDamage()) {
                    state.putBoolean(ItemPowerActivation.SPENT,true);
                    return true;
                }
                if (held && result != stack) StackData.deserializeNBT(stack, StackData.serializeNBT(result));
                PlayerUniversalTraitHandler.persistEntryItemPowerNbt(entry,result,before,caps);
                if (!cooling && owner instanceof Player p && p.getCooldowns().isOnCooldown(source))
                    ItemPowerActivation.rememberCooldown(p,source,entry);
                boolean changed = !Objects.equals(before,entry.get("itemNbt"))
                        || !Objects.equals(caps,entry.get(CAPS))
                        || entry.getLong(ItemPowerActivation.READY)>state.getLong(ItemPowerActivation.READY);
                if (changed) ItemPowerActivation.save(owner instanceof ServerPlayer p ? p : null,state,entry);
                if (!ItemPowerActivation.spent(state)) remember(result);
                return changed;
            } catch (RuntimeException | LinkageError incompatible) {
                report(source,hook,incompatible);
                return false;
            } finally {
                ItemPowerActivation.leaveCallback();
            }
        }

        void learned() {
            var data = owner.getPersistentData();
            if (!data.contains(TAG_PLAYER_ITEM_POWERS,Tag.TAG_LIST)) return;
            var stored = data.getList(TAG_PLAYER_ITEM_POWERS,Tag.TAG_COMPOUND);
            for (int i=0; i<Math.min(8,stored.size()) && !stopped(); ++i) {
                var entry = stored.getCompound(i);
                use(entry,owner,true);
                if (ItemPowerActivation.spent(entry) && i<stored.size() && stored.getCompound(i)==entry) {
                    ItemPowerActivation.removePower(owner,entry.getString("itemId"));
                    --i;
                }
            }
        }
    }

    static boolean tool(Player player, BorrowedMining request) {
        return dispatch(player,Hook.TOOL,null,request,null);
    }

    public static InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (context.getHand()!=InteractionHand.MAIN_HAND || player==null
                || player.isUsingItem() || player.isSpectator() || !player.mayBuild()
                || !context.getLevel().mayInteract(player,context.getClickedPos())) return InteractionResult.PASS;
        var work=ToolWork.borrowed(context);
        if (work!=InteractionResult.PASS || !player.isShiftKeyDown()) return work;
        var request = new BorrowedInteraction(player,context);
        dispatch(player,Hook.USE_ON,null,null,request);
        return request.result;
    }

    private static boolean dispatch(LivingEntity wearer, Hook hook, @Nullable Entity target) {
        return dispatch(wearer,hook,target,null,null);
    }

    private static boolean dispatch(LivingEntity wearer, Hook hook, @Nullable Entity target,
                                    @Nullable BorrowedMining tool, @Nullable BorrowedInteraction use) {
        if (CALLING.get()!=null || !wearer.isAlive() || wearer.isRemoved() || wearer.isSpectator()
                || ConceptItemGrafting.isInItemPowerProxy()) return false;
        if (!(wearer.level() instanceof ServerLevel level)) {
            if (tool == null && use == null) return local(wearer,hook,target);
            if (!wearer.level().isClientSide || !(wearer instanceof Player p)) return false;
            var tools = LOCAL.get(p);
            if (tools == null) return false;
            CALLING.set(Boolean.TRUE);
            try {
                for (var stack : tools) {
                    if (stack.isEmpty() || !handles(hook,p,stack.getItem())
                            || ConceptItemGrafting.hasHeldSource(p,stack.getItem())) continue;
                    try {
                        if (tool != null) tool.consider(null,stack.copy());
                        else {
                            var copy = stack.copy();
                            try (var view = BorrowedEquipment.open(p,p.getInventory().selected,copy)) {
                                if (use.invoke(copy,view)) return true;
                            }
                        }
                    } catch (RuntimeException | LinkageError unavailable) {
                        report(stack.getItem(),hook,unavailable);
                    }
                }
            } finally { CALLING.remove(); }
            return false;
        }
        if (!level.getServer().isSameThread()) return false;
        boolean learned = wearer.getPersistentData().contains(TAG_PLAYER_ITEM_POWERS,Tag.TAG_LIST);
        boolean blocks = hasAnyGraftInLevel(level,GRAFT_ABILITY);
        boolean rider = wearer.isPassenger();
        if (!learned && !blocks && !rider) {
            if (hook==Hook.TICK && wearer instanceof ServerPlayer p) sync(p,null);
            return false;
        }
        CALLING.set(Boolean.TRUE);
        try {
            var event = new Session(level,wearer,hook,target);
            event.tool = tool;
            event.interaction = use;
            if (learned) event.learned();
            InheritanceEngine.surroundings(event,blocks);
            if (hook==Hook.TICK && wearer instanceof ServerPlayer p) sync(p,event.visuals);
            return event.cancelled;
        } finally {
            CALLING.remove();
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        if (CALLING.get()!=null) return;
        dispatch(Port.living(event),Hook.TICK,null);
        ConceptItemGrafting.tickNonPlayerGear(event);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void attack(AttackEntityEvent event) {
        if (event.getTarget()!=event.getEntity() && dispatch(event.getEntity(),Hook.LEFT,event.getTarget()))
            event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void hurt(LivingDamageEvent.Pre event) {
        if (CALLING.get()!=null) return;
        if (event.getNewDamage()>0 && event.getSource().getEntity() instanceof LivingEntity attacker
                && event.getSource().getDirectEntity()==attacker && attacker!=event.getEntity()
                && (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)
                    || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK)
                    || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO))) {
            MiningGrants.hit(attacker,event.getEntity());
            dispatch(attacker,Hook.HIT,event.getEntity());
        }
        // Only now may the held source spend its last durability. The direct grant was skipped above.
        ConceptItemGrafting.hitWithNonPlayerGear(event);
    }

    public static boolean swing(LivingEntity owner, InteractionHand hand) {
        return hand==InteractionHand.MAIN_HAND && dispatch(owner,Hook.SWING,null);
    }

    // Local callbacks handle the source mod's own client particles/animation.
    // Only the controlling player receives a view, never an authority to grant an item.
    private static void sync(ServerPlayer player, @Nullable List<ItemStack> stacks) {
        if (player instanceof FakePlayer || player.connection == null) return;
        stacks=MiningGrants.sync(player,stacks);
        var prev = SENT.get(player);
        if (stacks == null || stacks.isEmpty()) {
            if (prev == null) return;
            SENT.remove(player);
            ModNetwork.sendToPlayer(player,new BorrowedItemsPacket(player.getId(),player.level().dimension().location(),List.of()));
            return;
        }
        if (prev != null && prev.size()==stacks.size()) {
            boolean compare = player.tickCount % 10 == 0;
            boolean same = true;
            for (int i=0; i<prev.size(); ++i) {
                if (!stacks.get(i).is(prev.get(i).getItem()) || (compare || MiningGrants.on(stacks.get(i))!=null)
                        && !ItemStack.matches(prev.get(i),stacks.get(i))) {
                    same=false;
                    break;
                }
            }
            if (same) return;
        }
        var copy = stacks.stream().map(ItemStack::copy).toList();
        SENT.put(player,copy);
        ModNetwork.sendToPlayer(player,new BorrowedItemsPacket(player.getId(),player.level().dimension().location(),copy));
    }

    static List<ItemStack> preview(Player player) { return LOCAL.getOrDefault(player,List.of()); }

    public static void receive(Player player, List<ItemStack> items) {
        if (!player.level().isClientSide) return;
        if (items.isEmpty()) LOCAL.remove(player);
        else LOCAL.put(player,items);
    }

    private static boolean local(LivingEntity owner, Hook hook, Entity target) {
        if (!(owner instanceof Player player) || !owner.level().isClientSide) return false;
        var items = LOCAL.get(player);
        if (items == null) return false;
        CALLING.set(Boolean.TRUE);
        try {
            for (var item : items) {
                var source = item.getItem();
                if (item.isEmpty() || !handles(hook,player,source)
                        || ConceptItemGrafting.hasHeldSource(player,source)) continue;
                int slot = player.getInventory().selected;
                try {
                    if (hook == Hook.TICK) ItemGraftTick.run(player.level(),player,item,slot,true);
                    else try (var view = BorrowedEquipment.open(player,slot,item)) {
                        if (hook==Hook.SWING && ToolWorkHooks.borrowedSwing(item,player,InteractionHand.MAIN_HAND)) return true;
                        if (hook==Hook.LEFT && UseEmissions.borrowedLeft(item,player,target)) return true;
                    }
                } catch (RuntimeException | LinkageError incompatible) {
                    report(source,hook,incompatible);
                }
            }
            return false;
        } finally { CALLING.remove(); }
    }

    @SubscribeEvent public static void left(EntityLeaveLevelEvent e) {
        if (e.getLevel() instanceof ServerLevel level && e.getEntity() instanceof LivingEntity actor
                && actor.getRemovalReason()!=null && actor.getRemovalReason().shouldDestroy())
            PulseRuns.removed(level,actor);
        if (e.getEntity() instanceof ServerPlayer player) SENT.remove(player);
        else if (e.getLevel().isClientSide && e.getEntity() instanceof Player player) LOCAL.remove(player);
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;


import net.neoforged.neoforge.items.IItemHandler;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** Curios' query side. SlotResult.stack() is the live borrowed stack so event
 * handlers can update it. Never put these results in the extractable inventory. */
public final class CurioQueries {
    private CurioQueries() {}

    private static final String API = "top.theillusivec4.curios.api.";
    private static final class Access {
        final net.neoforged.neoforge.capabilities.EntityCapability<?,?> inventory = (net.neoforged.neoforge.capabilities.EntityCapability<?,?>) Class.forName(API+"CuriosCapability").getField("INVENTORY").get(null);
        final Method equipped = Class.forName(API+"type.capability.ICuriosItemHandler").getMethod("getEquippedCurios");
        final Method capability = Class.forName(API+"CuriosApi").getMethod("getCurio",ItemStack.class);
        final Class<?> curio = Class.forName(API+"type.capability.ICurio");
        final Class<?> slot = Class.forName(API+"SlotContext");
        final Method stack = curio.getMethod("getStack");
        final Method snow = curio.getMethod("canWalkOnPowderedSnow",slot);
        final Method piglins = curio.getMethod("makesPiglinsNeutral",slot);
        final Method mask = curio.getMethod("isEnderMask",slot,EnderMan.class);
        final Method fortune = curio.getMethod("getFortuneLevel",slot,LootContext.class);
        final Method looting = curio.getMethod("getLootingLevel",slot,DamageSource.class,LivingEntity.class,int.class);
        Access() throws ReflectiveOperationException {}
    }

    private static Access load() {
        try {
            return CurioApiBridge.available() ? new Access() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            AboveTheMemeMod.LOGGER.warn("Cannot bind Curios queries",failure);
            return null;
        }
    }

    private static final Access ACCESS = load();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<Set<Object>> ACTIVE =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    private static void warn(Method method, Throwable failure) {
        if (failure instanceof InvocationTargetException wrapped && wrapped.getCause()!=null) {
            failure = wrapped.getCause();
            if (failure instanceof Error fatal && !(fatal instanceof LinkageError)) throw fatal;
        }
        if (WARNED.add(method.getName())) AboveTheMemeMod.LOGGER.warn("Curios query failed in {}",method,failure);
    }

    private static List<Object> borrowed(LivingEntity owner) {
        if (ACCESS==null || owner==null || owner.level()==null) return List.of();
        return CurioInheritance.results(owner);
    }

    // Called from the capability provider itself. Only read the result cache here.
    public static boolean expose(LivingEntity owner, net.neoforged.neoforge.capabilities.EntityCapability<?,?> requested) {
        return ACCESS!=null && requested==ACCESS.inventory && !borrowed(owner).isEmpty();
    }

    public static boolean inactive(java.util.Optional<?> capability) {
        if (ACCESS==null || !capability.isPresent()) return false;
        var active = ACTIVE.get();
        if (!active.add(capability)) return false;
        try {
            Object curio = capability.orElse(null);
            return curio!=null && CurioInheritance.severed((ItemStack)ACCESS.stack.invoke(curio));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            warn(ACCESS.stack,failure);
            return false;
        } finally {
            active.remove(capability);
        }
    }

    // Curios builds this handler from real, non-cosmetic slots only. Calling
    // findCurios here would query this bridge again and count its own results.
    private static IItemHandler inventory(LivingEntity owner) {
        if (ACCESS==null || owner==null || owner.level()==null) return null;
        try {
            Object handler = ACCESS.inventory.getCapability(owner,null);
            return handler==null ? null : (IItemHandler)ACCESS.equipped.invoke(handler);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            warn(ACCESS.equipped,failure);
            return null;
        }
    }

    public static Iterable<ItemStack> equipped(LivingEntity owner) {
        IItemHandler real = inventory(owner);
        if (real==null) return List.of();
        List<ItemStack> hosts = null;
        for (int i=0; i<real.getSlots(); i++) {
            ItemStack stack = real.getStackInSlot(i);
            var data=ConceptRules.data(stack);
            if (stack.isEmpty() || data==null || !data.contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS)
                    && MiningGrants.on(stack)==null) continue;
            if (hosts==null) hosts = new ArrayList<>();
            hosts.add(stack);
        }
        return hosts==null ? List.of() : hosts;
    }

    public static boolean physical(LivingEntity owner, ItemStack source) {
        return !source.isEmpty() && physical(owner,source.getItem());
    }

    public static boolean physical(LivingEntity owner, Item source) {
        return hasItem(inventory(owner),source);
    }

    private static boolean hasItem(IItemHandler real, Item source) {
        if (real==null) return false;
        for (int i=0; i<real.getSlots(); i++) {
            ItemStack stack = real.getStackInSlot(i);
            if (!stack.isEmpty() && stack.is(source) && !CurioInheritance.severed(stack)) return true;
        }
        return false;
    }

    // A mob may acquire a real copy between two lease updates. Real slots
    // always win, including when a predicate inspects damage or custom NBT.
    private static boolean usable(IItemHandler real, ItemStack stack) {
        return !stack.isEmpty() && !CurioInheritance.severed(stack) && !hasItem(real,stack.getItem());
    }

    private static boolean matches(Predicate<ItemStack> filter, ItemStack stack) {
        var active = ACTIVE.get();
        if (!active.add(stack)) return false;
        try {
            return filter.test(stack);
        } finally {
            active.remove(stack);
        }
    }

    public static Optional<Object> first(LivingEntity owner, Predicate<ItemStack> filter) {
        var results = borrowed(owner);
        if (results.isEmpty()) return Optional.empty();
        var real = inventory(owner);
        for (Object result : results) {
            ItemStack stack = CurioApiBridge.stack(result);
            if (usable(real,stack) && matches(filter,stack)) return Optional.of(result);
        }
        return Optional.empty();
    }

    public static List<Object> all(LivingEntity owner, List<Object> actual, Predicate<ItemStack> filter) {
        var results = borrowed(owner);
        if (results.isEmpty()) return actual;
        var real = inventory(owner);
        var merged = new ArrayList<>(actual);
        for (Object result : results) {
            ItemStack stack = CurioApiBridge.stack(result);
            if (usable(real,stack) && matches(filter,stack)) merged.add(result);
        }
        return merged;
    }

    public static List<Object> slots(LivingEntity owner, List<Object> actual, String[] identifiers) {
        if (ACCESS==null) return actual;
        var merged = new ArrayList<>(actual);
        merged.removeIf(result -> CurioInheritance.severed(CurioApiBridge.stack(result)));
        var results = borrowed(owner);
        if (results.isEmpty()) return merged;
        var real = inventory(owner);
        var ids = Arrays.asList(identifiers);
        for (Object result : results) {
            if (ids.contains(CurioApiBridge.identifier(result)) && usable(real,CurioApiBridge.stack(result))) {
                merged.add(result);
            }
        }
        return merged;
    }

    public static Optional<Object> slot(LivingEntity owner, Optional<Object> actual, String id, int index) {
        if (ACCESS==null || actual.isPresent() && !CurioInheritance.severed(CurioApiBridge.stack(actual.get()))) return actual;
        for (Object result : borrowed(owner)) {
            if (CurioApiBridge.index(result)==index && CurioApiBridge.identifier(result).equals(id)
                    && usable(inventory(owner),CurioApiBridge.stack(result))) return Optional.of(result);
        }
        return Optional.empty();
    }

    public static boolean snow(LivingEntity owner) {
        return ACCESS!=null && invoke(owner,ACCESS.snow,new Object[1])!=0;
    }

    public static boolean piglins(LivingEntity owner) {
        return ACCESS!=null && invoke(owner,ACCESS.piglins,new Object[1])!=0;
    }

    public static boolean enderMask(LivingEntity owner, EnderMan mob) {
        return ACCESS!=null && invoke(owner,ACCESS.mask,null,mob)!=0;
    }

    public static int fortune(LivingEntity owner, LootContext loot) {
        return ACCESS==null ? 0 : invoke(owner,ACCESS.fortune,null,loot);
    }

    public static int looting(LivingEntity owner, DamageSource source, LivingEntity victim, int base) {
        return ACCESS==null ? 0 : invoke(owner,ACCESS.looting,null,source,victim,base);
    }

    /** Mirror Curios' short-circuit boolean checks and additive loot bonuses.
     * Every curio receives the original looting level and its own SlotContext. */
    private static int invoke(LivingEntity owner, Method callback, Object... args) {
        var results = borrowed(owner);
        if (results.isEmpty()) return 0;
        var active = ACTIVE.get();
        if (!active.add(callback)) return 0;
        try {
            var real = inventory(owner);
            int total = 0;
            for (Object result : results) {
                var stack = CurioApiBridge.stack(result);
                if (!usable(real,stack)) continue;
                try {
                    var capability = (java.util.Optional<?>)ACCESS.capability.invoke(null,stack);
                    var curio = capability.orElse(null);
                    if (curio==null) continue;
                    args[0] = CurioApiBridge.context(result);
                    Object answer = callback.invoke(curio,args);
                    if (Boolean.TRUE.equals(answer)) return 1;
                    if (answer instanceof Integer bonus) total += bonus;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    warn(callback,failure);
                }
            }
            return total;
        } finally {
            active.remove(callback);
        }
    }
}

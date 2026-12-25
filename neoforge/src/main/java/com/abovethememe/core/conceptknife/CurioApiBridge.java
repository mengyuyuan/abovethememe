package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Optional Curios 9 interface. No Curios class is resolved on a vanilla-only install. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class CurioApiBridge {
    private CurioApiBridge() {}
    private static final String API = "top.theillusivec4.curios.api.";
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static final Map<Item,Boolean> TYPES = new ConcurrentHashMap<>();
    private static final ThreadLocal<ItemStack> UPDATING = new ThreadLocal<>();
    private static volatile int generation;

    private static final class Access {
        final Class<?> api = Class.forName(API+"CuriosApi");
        final Class<?> context = Class.forName(API+"SlotContext");
        final Class<?> result = Class.forName(API+"SlotResult");
        final Class<?> curio = Class.forName(API+"type.capability.ICurio");
        final Class<?> handler = Class.forName(API+"type.capability.ICuriosItemHandler");
        final Class<?> slotAttribute = Class.forName(API+"SlotAttribute");
        final Constructor<?> make = context.getConstructor(String.class,LivingEntity.class,int.class,boolean.class,boolean.class);
        final Constructor<?> wrap = result.getConstructor(context,ItemStack.class);
        final Method stack = result.getMethod("stack"), slot = result.getMethod("slotContext");
        final Method id = context.getMethod("identifier"), index = context.getMethod("index");
        final Method slots = api.getMethod("getItemStackSlots",ItemStack.class,boolean.class);
        final Method valid = api.getMethod("isStackValid",context,ItemStack.class);
        final Method capability = api.getMethod("getCurio",ItemStack.class);
        final Method inventory = api.getMethod("getCuriosInventory",LivingEntity.class);
        final Method wearable = curio.getMethod("canEquip",context);
        final Method tick = curio.getMethod("curioTick",context);
        final Method equip = curio.getMethod("onEquip",context,ItemStack.class);
        final Method unequip = curio.getMethod("onUnequip",context,ItemStack.class);
        final Method modifiers = api.getMethod("getAttributeModifiers",context,net.minecraft.resources.ResourceLocation.class,ItemStack.class);
        final Method slotId = api.getMethod("getSlotId",context);
        final Method slotName = slotAttribute.getMethod("getIdentifier");
        final Method add = handler.getMethod("addTransientSlotModifiers",Multimap.class);
        final Method remove = handler.getMethod("removeSlotModifiers",Multimap.class);
        Access() throws ReflectiveOperationException {}
    }

    private static Access load() {
        try {
            return ModList.get()!=null && ModList.get().isLoaded("curios") ? new Access() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            AboveTheMemeMod.LOGGER.warn("Curios API unavailable, preserving stored powers",unavailable);
            return null;
        }
    }
    private static final class OptionalApi { static final Access INSTANCE = load(); }
    public static boolean available() { return OptionalApi.INSTANCE!=null; }
    static int generation() { return generation; }

    @SubscribeEvent public static void reload(TagsUpdatedEvent event) {
        TYPES.clear();
        ++generation;
    }

    static void warn(Item item, String stage, Throwable failure) {
        String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)+"/"+stage;
        if (WARNED.add(key)) AboveTheMemeMod.LOGGER.warn("Curios callback unavailable for {}",key,failure);
    }

    private static Object call(Method method, Object receiver, Object... arguments) {
        try {
            return method.invoke(receiver, arguments);
        } catch (InvocationTargetException error) {
            if (error.getCause() instanceof Error fatal && !(fatal instanceof LinkageError)) throw fatal;
            throw new IllegalStateException(method.getName(),error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(method.getName(),error);
        }
    }

    private static Object optional(Method method, Object target) {
        return ((java.util.Optional<?>)call(method,null,target)).orElse(null);
    }

    private static Object slot(LivingEntity owner, String id, int index) {
        try {
            return OptionalApi.INSTANCE.make.newInstance(id,owner,index,false,true);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("SlotContext",error);
        }
    }

    public static Object create(LivingEntity owner,String id,int index,ItemStack source) {
        if (!available() || source.isEmpty() || id.isBlank() || CurioInheritance.severed(source)) return null;
        try {
            return OptionalApi.INSTANCE.wrap.newInstance(slot(owner,id,index),source);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("SlotResult",error);
        }
    }

    public static ItemStack stack(Object result) { return (ItemStack)call(OptionalApi.INSTANCE.stack,result); }
    public static Object context(Object result) { return call(OptionalApi.INSTANCE.slot,result); }
    public static String identifier(Object result) { return (String)call(OptionalApi.INSTANCE.id,context(result)); }
    public static int index(Object result) { return (Integer)call(OptionalApi.INSTANCE.index,context(result)); }

    private static List<String> slots(ItemStack source, boolean client) {
        var a = OptionalApi.INSTANCE;
        if (a==null || source.isEmpty() || optional(a.capability,source)==null) return List.of();
        Map<?,?> types = (Map<?,?>) call(a.slots,null,source,client);
        Set<String> exact = new HashSet<>();
        source.getTags().map(tag->tag.location()).filter(id->"curios".equals(id.getNamespace()))
                .forEach(id->exact.add(id.getPath()));
        // Prefer a declared concrete slot to Curios' generic "curio" wildcard.
        return types.keySet().stream().map(Object::toString).filter(s->!s.isBlank() && s.length()<=128)
                .sorted(Comparator.comparingInt((String s)->"curio".equals(s) ? 2 : exact.contains(s) ? 0 : 1)
                        .thenComparing(Comparator.naturalOrder())).toList();
    }

    static String describe(ItemStack stack) {
        if (!available() || stack.isEmpty()) return "";
        try {
            var sample = stack;
            if (CurioInheritance.severed(stack)) {
                sample = stack.copy();
                StackData.removeTagKey(sample, ItemMechanicInspector.TAG_SEVERED_SPECIAL);
            }
            var types = slots(sample,false);
            if (types.isEmpty()) return "";
            TYPES.put(sample.getItem(),true);
            return "饰品槽 " + String.join(" / ",types);
        } catch (RuntimeException | LinkageError error) {
            warn(stack.getItem(),"inspect",error);
            return "";
        }
    }

    /** Filter before building a source proxy on every movement tick. */
    static boolean supports(Item item) {
        if (item==null || !available()) return false;
        Boolean known = TYPES.get(item);
        if (known!=null) return known;
        try {
            // A capability can choose its slots from the stack's own NBT.
            boolean candidate = optional(OptionalApi.INSTANCE.capability,new ItemStack(item))!=null;
            TYPES.putIfAbsent(item,candidate);
            return candidate;
        } catch (RuntimeException | LinkageError error) {
            warn(item,"capability",error);
            return false;
        }
    }

    static Object choose(LivingEntity owner, ItemStack source, int index) {
        var a = OptionalApi.INSTANCE;
        Object curio = optional(a.capability,source);
        if (curio==null) return null;
        for (String id : slots(source,false)) {
            var result = create(owner,id,index,source);
            if (result==null) continue;
            // Entity slot inventories restrict what may be physically inserted.
            // For a virtual slot use the same global stack predicate, including on
            // animals which have no physical inventory of that type.
            if (!Boolean.TRUE.equals(call(a.valid,null,slot(null,id,index),source))) continue;
            if (Boolean.TRUE.equals(call(a.wearable,curio,context(result)))) return result;
        }
        return null;
    }

    static void equipped(Object result, boolean adding) {
        var a = OptionalApi.INSTANCE;
        Object curio = optional(a.capability,stack(result));
        if (curio!=null) call(adding ? a.equip : a.unequip,curio,context(result),ItemStack.EMPTY);
    }

    /** A back-slot wing may forward curioTick to elytraFlightTick. The flight
     * dispatcher owns that invocation. Other work in the same curio still runs. */
    public static boolean forwardedFlight(ItemStack source) { return UPDATING.get()==source && ItemCallbacks.flight(source.getItem()); }

    public static boolean tick(Object result) {
        if (result==null || !available() || UPDATING.get()!=null) return false;
        var source = stack(result);
        if (source.isEmpty()) return false;
        var a = OptionalApi.INSTANCE;
        try {
            Object curio = optional(a.capability,source);
            if (curio==null) return false;
            UPDATING.set(source);
            call(a.tick,curio,context(result));
            return true;
        } catch (RuntimeException | LinkageError error) {
            warn(source.getItem(),"tick",error);
            return false;
        } finally { UPDATING.remove(); }
    }

    @SuppressWarnings("unchecked")
    static Multimap<Attribute,AttributeModifier> modifiers(Object result) {
        var a = OptionalApi.INSTANCE;
        Object ctx = context(result);
        var modifiers = (Multimap<net.minecraft.core.Holder<Attribute>,AttributeModifier>)
                call(a.modifiers,null,ctx,call(a.slotId,null,ctx),stack(result));
        Multimap<Attribute,AttributeModifier> values = com.google.common.collect.LinkedHashMultimap.create();
        modifiers.forEach((type,modifier) -> values.put(type.value(),modifier));
        return values;
    }

    static String slotAttribute(Attribute attribute) {
        var a = OptionalApi.INSTANCE;
        return a.slotAttribute.isInstance(attribute) ? (String)call(a.slotName,attribute) : null;
    }

    static boolean changeSlots(LivingEntity owner, Multimap<String,AttributeModifier> modifiers, boolean adding) {
        if (modifiers.isEmpty()) return true;
        var a = OptionalApi.INSTANCE;
        Object inventory = optional(a.inventory,owner);
        if (inventory==null) return false;
        call(adding ? a.add : a.remove,inventory,modifiers);
        return true;
    }
}

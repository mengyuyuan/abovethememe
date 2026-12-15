package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A bounded notebook of successful native item calls. No probing the world,
 * invoking an unknown method, storing an actor's identity or modifying a stack.
 * A sample describes what happened once. The original item still decides
 * whether an action is allowed and pays its own costs on every invocation.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ObservedItemUse extends SavedData {
    @SubscribeEvent
    public static void declarations(net.neoforged.neoforge.event.AddReloadListenerEvent event) {
        event.addListener(new ToolDeclarations());
    }

    private static String version(String mod) {
        return net.neoforged.fml.ModList.get().getModContainerById(mod)
                .map(container->container.getModInfo().getVersion().toString()).orElse("");
    }

    static String declared(ResourceLocation item,ItemStack stack) {
        var server=ServerLifecycleHooks.getCurrentServer();
        if (server==null || !server.isSameThread() || server.overworld()==null) return "";
        return ToolDeclarations.describe(item,ShotSignature.discriminators(StackData.getTag(stack)),
                profile(stack),ObservedItemUse::version);
    }

    public enum Trigger {
        RELEASE("松手"), FINISH("完成使用"), ENTITY("对生物"), FIRST("优先方块交互"), BLOCK("对方块"), USE("右键");
        final String label;
        Trigger(String label) { this.label=label; }
    }
    private static final int LIMIT=512;
    private static final String STORE="abovethememe_item_observations";
    private static final ThreadLocal<Attempt> ACTIVE=new ThreadLocal<>();
    private final Map<String, EnumMap<Trigger,CompoundTag>> samples=new LinkedHashMap<>();
    // The item dispatchers only know the registry type. Eligibility to actually
    // extract a newly observed ability still requires the exact variant below.
    private final Map<String,EnumSet<Trigger>> hooks=new HashMap<>();

    // A source observation alone does not prove that a different hand can pay
    // the same cost. Keep the last matching host only until the next sample or reload.
    private final Map<Entity,ShotTrace> flights=new java.util.WeakHashMap<>();
    private final Map<String,String> replays=new HashMap<>();

    static String checkedHost(ItemStack source) {
        var server=ServerLifecycleHooks.getCurrentServer();
        if (server==null || !server.isSameThread() || server.overworld()==null || source.isEmpty()) return "";
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(source.getItem());
        return id==null ? "" : get(server.overworld()).replays.getOrDefault(key(id,source),"");
    }

    // A graft enters the same event scope as the original. Its result can corroborate an
    // existing demonstration, but may never create a demonstration of its own.
    @Nullable static Attempt watch(Player player, ItemStack host, ItemStack proxy,
                                   Trigger trigger, InteractionHand hand, UseOnContext block, LivingEntity target) {
        return watch(player,host,proxy,trigger,hand,block,target,-1);
    }

    @Nullable static Attempt watch(LivingEntity actor, ItemStack host, ItemStack proxy,
                                   Trigger trigger, InteractionHand hand, UseOnContext block, LivingEntity target, int remaining) {
        if (!(actor instanceof ServerPlayer user) || user.getAbilities().instabuild || ACTIVE.get()!=null) return null;
        try {
            var sample=profile(proxy).get(trigger);
            if (sample==null) return null;
            var items=net.minecraft.core.registries.BuiltInRegistries.ITEM;
            var probe=new Attempt(user,proxy,key(items.getKey(proxy.getItem()),proxy),trigger);
            probe.host=items.getKey(host.getItem()).toString();
            probe.expected=sample;
            probe.inputs(hand,block,target);
            probe.duration(proxy,remaining);
            ACTIVE.set(probe);
            return probe;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    final HitEffects.History hits=new HitEffects.History(this);

    // NeoForge tools often select a mode via typed item components instead
    // of custom data. Only include named scalar selectors, never their fuel.
    static String heldKey(ItemStack stack) {
        var key=hitKey(stack);
        var modes=new java.util.TreeMap<String,String>();
        for (var type:stack.getComponents().keySet()) {
            var id=net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (!ShotSignature.modeSelector(id)) continue;
            var v=stack.get(type);
            if (v instanceof Enum<?> e) modes.put(id.toString(),e.name());
            else if (v instanceof ResourceLocation || v instanceof Boolean || v instanceof Integer
                    || v instanceof String s && s.length()<=120) modes.put(id.toString(),v.toString());
        }
        if (modes.isEmpty()) return key;
        int version=key.indexOf('@');
        var identity=key.substring(0,version);
        return ShotSignature.base(identity)+"#"+UUID.nameUUIDFromBytes((identity+modes)
                .getBytes(StandardCharsets.UTF_8))+key.substring(version);
    }

    static String hitKey(ItemStack stack) {
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id+itemMode(stack,true)+"@"+version(id.getNamespace());
    }

    static ObservedItemUse get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(ObservedItemUse::new, (tag, provider) -> ObservedItemUse.load(tag)), STORE);
    }

    private static String key(ResourceLocation id,ItemStack stack) {
        return id+itemMode(stack,false);
    }

    static String itemMode(ItemStack stack,boolean includeDose) {
        var mode=ShotSignature.discriminators(StackData.getTag(stack));
        if (includeDose && stack.getItem() instanceof net.minecraft.world.item.ThrowablePotionItem)
            ShotSignature.potionMode(stack,mode);
        if (mode.isEmpty()) return "";
        // Hash only the same narrow spell/mode fields used for volley separation.
        var sorted=new java.util.TreeMap<String,String>();
        mode.getAllKeys().forEach(k->sorted.put(k,mode.get(k).getAsString()));
        return "#"+UUID.nameUUIDFromBytes(sorted.toString().getBytes(StandardCharsets.UTF_8));
    }

    private void index(String key,Map<Trigger,CompoundTag> profile) {
        hooks.computeIfAbsent(ShotSignature.base(key),id->EnumSet.noneOf(Trigger.class)).addAll(profile.keySet());
    }

    private void write(String key,Trigger action,CompoundTag note) {
        replays.remove(key);
        EnumMap<Trigger,CompoundTag> profile=samples.remove(key);
        if (profile==null) profile=new EnumMap<>(Trigger.class);
        var last=profile.get(action);
        UseHistory.merge(last,note);
        profile.put(action,note);
        samples.put(key,profile);
        if (samples.size()>LIMIT) {
            String removed=samples.keySet().iterator().next();
            replays.remove(removed);
            samples.remove(removed);
            String item=ShotSignature.base(removed);
            hooks.remove(item);
            samples.forEach((id,remaining)->{
                if (ShotSignature.base(id).equals(item)) index(id,remaining);
            });
        }
        index(key,profile);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag entries=new ListTag();
        samples.forEach((key,notes)->{
            var row=new CompoundTag();
            row.putString("Item",key);
            notes.forEach((trigger,observation)->row.put(trigger.name(),observation.copy()));
            entries.add(row);
        });
        tag.put("Samples",entries);
        hits.save(tag);
        return tag;
    }

    static ObservedItemUse load(CompoundTag tag) {
        var data=new ObservedItemUse();
        var entries=tag.getList("Samples",Tag.TAG_COMPOUND);
        for (int i=0;i<entries.size() && i<LIMIT;i++) {
            var row=entries.getCompound(i);
            String item=row.getString("Item");
            if (item.isBlank() || item.length()>210) continue;
            var notes=new EnumMap<Trigger,CompoundTag>(Trigger.class);
            for (Trigger trigger:Trigger.values()) {
                var value=row.getCompound(trigger.name());
                if (value.getInt("Samples")>0 && value.sizeInBytes()<=UseHistory.MAX_BYTES) notes.put(trigger,value);
            }
            if (!notes.isEmpty()) data.samples.put(item,notes);
        }
        data.samples.forEach(data::index);
        data.hits.load(tag);
        return data;
    }

    private static Map<Trigger,CompoundTag> profile(ItemStack stack) {
        var server=ServerLifecycleHooks.getCurrentServer();
        if (server==null || !server.isSameThread() || server.overworld()==null || stack.isEmpty()) return Map.of();
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id==null) return Map.of();
        var profile=get(server.overworld()).samples.get(key(id,stack));
        return profile==null?Map.of():profile;
    }

    // A class loader can hide an implementation or a mod can inject behavior
    // into an otherwise empty class. Only a completed native call may fill that gap.
    static boolean confirmed(@Nullable Item item,Trigger trigger) {
        if (item==null || item instanceof BlockItem || item instanceof SpawnEggItem
                || item.components().has(net.minecraft.core.component.DataComponents.FOOD) || ItemCallbacks.defaultArmorUse(item)) return false;
        var server=ServerLifecycleHooks.getCurrentServer();
        if (server==null || !server.isSameThread() || server.overworld()==null) return false;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if (id==null || id.getNamespace().equals("minecraft") || id.getNamespace().equals(AboveTheMemeMod.MOD_ID)) return false;
        var hooks=get(server.overworld()).hooks.get(id.toString());
        return hooks!=null && hooks.contains(trigger);
    }

    static boolean executable(ItemStack stack) {
        if (ItemCallbacks.defaultArmorUse(stack.getItem()) || stack.has(net.minecraft.core.component.DataComponents.FOOD)) return false;
        var samples=profile(stack);
        for (var action : new Trigger[]{Trigger.USE,Trigger.FIRST,Trigger.BLOCK,Trigger.ENTITY}) {
            if (samples.containsKey(action) && confirmed(stack.getItem(),action)) return true;
        }
        return false;
    }

    /** Only automatic carriers lack a player to choose their release time. Keep
     * manual release, short finite uses and the engine's maximum time intact. */
    static int automaticRelease(ItemStack stack,int fallback,int maximum) {
        var note=profile(stack).get(Trigger.RELEASE);
        if (note==null) return fallback;
        int elapsed=note.getInt("Hold");
        return elapsed>=1 && elapsed<=maximum ? elapsed : fallback;
    }

    static String describe(ItemStack stack) {
        var notes=profile(stack);
        var text=new StringBuilder();
        for (var action : Trigger.values()) {
            var cases=UseHistory.examples(notes.get(action));
            for (int i=0;i<cases.size();i++) {
                var sample=cases.get(i);
                if (!text.isEmpty()) text.append('\n');
                if (i>0) text.append("另一次 · ");
                text.append("实测×").append(sample.getInt("Samples")).append("  ");
                text.append(sample.getBoolean("Offhand") ? "副手" : "主手");
                if (sample.getBoolean("Crouch")) text.append("潜行");
                text.append(action.label);
                if (sample.contains("Hold")) text.append("（按住 ").append(sample.getInt("Hold")).append(" 刻）");
                if (sample.contains("Target")) text.append(" → ").append(sample.getString("Target"));
                if (sample.contains("Face")) text.append(" · ").append(sample.getString("Face"));
                if (sample.contains("Output")) {
                    text.append(" · ").append(sample.getString("Output"));
                    if (sample.getInt("Shots")>1) text.append(" ×").append(sample.getInt("Shots"));
                }
                if (sample.contains("Cooldown")) text.append(" · 冷却 ").append(sample.getInt("Cooldown")).append(" 刻");
                if (sample.contains("Wear")) text.append(" · 耐久 -").append(sample.getInt("Wear"));
                if (sample.contains("Cost")) text.append(" · 消耗 ").append(sample.getInt("Cost")).append(" 件");
                if (sample.contains("Supply")) text.append(" · 背包减少 ").append(sample.getString("Supply"));
                if (sample.contains("Accompany")) text.append(" · 归属待确认 ").append(sample.getString("Accompany"));
                if (!sample.contains("Cost") && !sample.contains("Supply") && !sample.contains("Wear")) text.append(" · 消耗未知");
                if (!sample.contains("Cooldown")) text.append(" · 冷却未知");
                if (sample.contains("SourceVersion")) text.append(" · 版本 ").append(sample.getString("SourceVersion"));
                ShotTrace.describe(text,sample);
            }
        }
        if (!text.isEmpty()) {
            var variant=ShotSignature.discriminators(StackData.getTag(stack));
            if (!variant.isEmpty()) {
                text.append("\n变体");
                for (var field:new java.util.TreeSet<>(variant.getAllKeys()))
                    text.append(" · ").append(field).append("=").append(variant.get(field).getAsString());
            }
        }
        return text.toString();
    }

    @Nullable public static Attempt begin(ItemStack stack, LivingEntity actor, Trigger trigger,
                                         InteractionHand hand, int remaining, LivingEntity target, UseOnContext block) {
        if (!(actor instanceof ServerPlayer p) || p instanceof ItemPowerActivation.PowerUser || p.isSpectator()
                || !p.serverLevel().getServer().isSameThread() || stack.isEmpty() || ACTIVE.get()!=null
                || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress() || ConceptItemGrafting.isInItemPowerProxy()
                || stack.getItem() instanceof BlockItem || stack.getItem() instanceof SpawnEggItem) return null;
        try {
            if (StackData.hasTag(stack)) {
                for (String name : StackData.getTag(stack).getAllKeys()) if (name.startsWith("abovethememe:")) return null;
            }
            if (hand==null) hand=p.getOffhandItem()==stack ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            // Player.interactOn invokes the living interaction on a copy in creative mode.
            var held=p.getItemInHand(hand);
            if (held!=stack && !(trigger==Trigger.ENTITY && p.getAbilities().instabuild && ItemStack.matches(held,stack)))
                return null;
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (id==null || id.getNamespace().equals(AboveTheMemeMod.MOD_ID) || id.toString().length()>160) return null;
            var sample=new Attempt(p,stack,key(id,stack),trigger);
            sample.inputs(hand,block,target);
            sample.duration(stack,remaining);
            ACTIVE.set(sample);
            return sample;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    static boolean observingMeal(LivingEntity eater,ItemStack stack) {
        var sample=ACTIVE.get();
        return sample!=null && sample.trigger==Trigger.FINISH && sample.expected==null
                && sample.actor==eater && sample.item==stack.getItem() && AbilitySource.ownerOf(stack)==eater
                && !NativeMealUse.replaying() && !ItemPowerActivation.inCallback();
    }

    public static final class Attempt implements AutoCloseable {
        private final ServerPlayer actor;
        private final Item item;
        private final String key;
        private final Trigger trigger;
        private final UseEvidence supplies;
        private final int count,damage,cooldown;
        private final CompoundTag note=new CompoundTag();
        private java.util.List<Entity> shots;
        private String host;
        private CompoundTag expected;
        private net.minecraft.core.BlockPos clicked;
        private net.minecraft.world.level.block.state.BlockState before;

        private void duration(ItemStack stack,int remaining) {
            if (remaining<0) return;
            int elapsed=stack.getUseDuration(actor)-remaining;
            if (elapsed>0 && elapsed<=72000) note.putInt("Hold",elapsed);
        }

        private void inputs(InteractionHand hand,UseOnContext block,LivingEntity target) {
            if (actor.isShiftKeyDown()) note.putBoolean("Crouch",true);
            if (hand==InteractionHand.OFF_HAND) note.putBoolean("Offhand",true);
            if (target!=null) target(target);
            if (block!=null && block.getLevel().hasChunkAt(block.getClickedPos())) {
                clicked=block.getClickedPos().immutable();
                note.putString("Face",block.getClickedFace().getName());
                before=block.getLevel().getBlockState(clicked);
                note.putString("Target",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(before.getBlock()).toString());
            }
        }

        private Attempt(ServerPlayer actor,ItemStack stack,String key,Trigger trigger) {
            this.actor=actor;
            this.item=stack.getItem();
            String source=version(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace());
            if (!source.isEmpty()) note.putString("SourceVersion",source);
            this.key=key;
            this.trigger=trigger;
            supplies=new UseEvidence(actor,item);
            count=stack.getCount();
            damage=stack.getDamageValue();
            cooldown=ItemPowerActivation.cooldownTicks(actor,item);
        }

        private void target(Entity end) {
            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(end.getType());
            if (type!=null) note.putString("Target",end==actor ? "自身" : type.toString());
        }

        public void complete(@Nullable InteractionResult result,ItemStack after) {
            try {
                if (result==InteractionResult.FAIL || ACTIVE.get()!=this) return;
                int spent=count-(after.is(item)?after.getCount():0);
                if (spent>0) note.putInt("Cost",spent);
                if (after.is(item) && after.getDamageValue()>damage) note.putInt("Wear",after.getDamageValue()-damage);
                int ticks=ItemPowerActivation.cooldownTicks(actor,item);
                if (ticks>cooldown) note.putInt("Cooldown",ticks);
                supplies.record(actor,item,note);
                if (clicked!=null && actor.serverLevel().hasChunkAt(clicked) && !note.contains("Output")) {
                    var changed=actor.serverLevel().getBlockState(clicked);
                    if (before!=changed) note.putString("Output",
                            net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(changed.getBlock()).toString());
                }
                if (host!=null) {
                    var book=get(actor.serverLevel());
                    var current=book.samples.get(key);
                    if (current==null || current.get(trigger)!=expected) return;
                    var proof=UseHistory.compare(expected,note);
                    if (!proof.isEmpty()) book.replays.put(key,host+" · "+trigger.label+" · "+proof);
                    else book.replays.remove(key);
                    return;
                }
                // Several mods return PASS even after firing. Conversely, a bare PASS,
                // canceled attempt or early release is not evidence of an ability.
                if ((result==null || !result.consumesAction()) && !note.contains("Cost")
                        && !note.contains("Wear") && !note.contains("Cooldown") && !note.contains("Output")
                        && !note.contains("Supply")) return;
                var book=get(actor.serverLevel());
                book.write(key,trigger,note);
                if (shots!=null) {
                    var trace=new ShotTrace(key,trigger,UseHistory.signature(note),actor.getUUID(),actor.level().getGameTime());
                    for (var shot:shots) book.flights.put(shot,trace);
                }
            } catch (RuntimeException | LinkageError ignored) {
                // An unavailable optional field cannot change the result of a native action.
            }
        }

        @Override public void close() { ACTIVE.remove(); }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void emitted(EntityJoinLevelEvent event) {
        Attempt sample=ACTIVE.get();
        if (sample==null || event.loadedFromDisk()) return;
        var shot=event.getEntity();
        if (shot.level()!=sample.actor.level() || KnifeCombatMemory.isReplay(shot)) return;
        if (!ShotOwner.belongs(shot,sample.actor.getUUID())) {
            if (!(shot instanceof Projectile)) UseEvidence.companion(sample.actor,shot,sample.note);
            return;
        }
        if (sample.host==null) {
            if (sample.shots==null) sample.shots=new java.util.ArrayList<>();
            sample.shots.add(shot);
        }
        var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType());
        if (type==null) return;
        if (!sample.note.contains("Output")) sample.note.putString("Output",type.toString());
        if (type.toString().equals(sample.note.getString("Output")))
            sample.note.putInt("Shots",Math.min(999,sample.note.getInt("Shots")+1));
    }

    private static void impact(Entity shot,Entity owner,LivingEntity victim,String result) {
        if (!(victim.level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        var book=get(level);
        var trace=book.flights.get(shot);
        if (trace==null || owner!=null && !trace.owner().equals(owner.getUUID())) return;
        var profile=book.samples.get(trace.key());
        if (profile!=null && trace.record(shot,victim,result,profile.get(trace.trigger()))) book.setDirty();
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void damage(LivingDamageEvent.Post event) {
        if (!(event.getNewDamage()>0)) return;
        var direct=event.getSource().getDirectEntity();
        if (direct!=null && !(direct instanceof LivingEntity)) {
            impact(direct,event.getSource().getEntity(),event.getEntity(),"伤害 "+event.getNewDamage());
            return;
        }
        Attempt sample=ACTIVE.get();
        if (sample==null || event.getSource().getEntity()!=sample.actor) return;
        sample.target(event.getEntity());
        if (!sample.note.contains("Output")) sample.note.putString("Output","直接伤害");
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void applied(MobEffectEvent.Added event) {
        Attempt sample=ACTIVE.get();
        var source=event.getEffectSource();
        if (sample==null && (source==null || source instanceof LivingEntity)) return;
        var type=net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(event.getEffectInstance().getEffect().value());
        if (type==null) return;
        if (source!=null && !(source instanceof LivingEntity)) {
            impact(source,null,event.getEntity(),type.toString());
            return;
        }
        if (sample==null || event.getEntity()!=sample.actor && event.getEffectSource()!=sample.actor) return;
        sample.target(event.getEntity());
        if (!sample.note.contains("Output")) sample.note.putString("Output",type.toString());
    }
}

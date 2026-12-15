package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.Set;

/** Narrow observation and suppression to the donor's own callback and its
 * participants. Ordinary attack knockback and enchantments run outside this scope. */
public final class HitEffects {
    private static final ThreadLocal<HitEffects> ACTIVE=new ThreadLocal<>();
    private static final String SAMPLE="above$hitSample";
    private final LivingEntity user,victim;
    private final CompoundTag missingStatuses;
    private final HitMedia media;
    private final UseImpact impact;
    private final MeleeSweep sweep;
    private final CooldownTransfer.Scope clock;
    private final WearTransfer.Scope wear;
    private final BlinkTransfer.Scope blink;
    private static final ThreadLocal<Boolean> INDIRECT_HEAL=new ThreadLocal<>();
    private final HitMotion motion;
    private final HitSpawns spawns;
    private final boolean noFire,noPush,reversePush,meal;
    private final Set<String> listed;
    private final double direction;
    private final String key;
    private final CompoundTag observed=new CompoundTag();

    private HitEffects(ItemStack stack,LivingEntity user,LivingEntity victim,boolean nativeCall) {
        this.user=user;
        this.victim=victim;
        meal=false;
        listed=Set.of();
        missingStatuses=Part.STATUS.missing(stack) ? ConceptRules.data(stack).getCompound(Part.STATUS.field) : null;
        noFire=Part.IGNITE.missing(stack);
        noPush=Part.KNOCKBACK.missing(stack);
        reversePush=ImpactFlip.reversed(ImpactFlip.flags(ConceptRules.data(stack),Part.KNOCKBACK),"target/push","");
        direction=bearing(user,victim);
        key=nativeCall && user instanceof ServerPlayer p && p.getMainHandItem()==stack
                && !ItemPowerActivation.inCallback() && !ConceptItemGrafting.isInItemPowerProxy()
                && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()
                ? ObservedItemUse.hitKey(stack) : null;
        blink=BlinkTransfer.scope(stack,user,victim,Part.HIT_BLINK,"",key!=null ? observed : null);
        wear=new WearTransfer.Scope(stack,user,Part.HIT_WEAR,"",key!=null ? observed : null);
        clock=new CooldownTransfer.Scope(stack,user,Part.HIT_COOLDOWN,"",key!=null ? observed : null);
        impact=new UseImpact(user,stack,"",key!=null ? observed : null,Part.HIT_DAMAGE,null,Part.SWEEP_PUSH,Part.HEAL);
        sweep=new MeleeSweep(user,victim);
        media=new HitMedia(user,victim,stack,key!=null);
        motion=key!=null || Part.MOTION.missing(stack) || ImpactFlip.altered(stack,Part.MOTION)
                ? new HitMotion(user,victim,stack,key!=null ? observed : null) : null;
        spawns=key!=null || Part.SPAWN.missing(stack)
                ? new HitSpawns(user,victim,stack,key!=null) : null;
    }

    private HitEffects(ItemStack stack,LivingEntity eater,boolean learn) {
        user=victim=eater;
        meal=true;
        key=learn ? mealKey(stack) : null;
        blink=BlinkTransfer.scope(stack,eater,eater,Part.FINISH_BLINK,"",learn ? observed : null);
        wear=new WearTransfer.Scope(stack,eater,Part.FINISH_WEAR,"",learn ? observed : null);
        clock=new CooldownTransfer.Scope(stack,eater,Part.FINISH_COOLDOWN,"",learn ? observed : null);
        missingStatuses=Part.FINISH_STATUS.missing(stack)
                ? ConceptRules.data(stack).getCompound(Part.FINISH_STATUS.field) : null;
        listed=learn ? ToolWorkHooks.listedDoses(stack,eater) : Set.of();
        // The native potion ingredient already has its own removable sheet.
        boolean learnDose=learn && !listed.contains("minecraft:instant_health")
                && !listed.contains("minecraft:instant_damage");
        impact=new UseImpact(eater,stack,"",learnDose ? observed : null,Part.FINISH_DAMAGE,null,null,Part.FINISH_HEAL);
        sweep=null;
        noFire=Part.FINISH_FIRE.missing(stack);
        noPush=reversePush=false;
        motion=null;
        direction=0;
        media=new HitMedia(eater,eater,stack,learn,Part.FINISH_SOUND,Part.FINISH_PARTICLE,"");
        spawns=new HitSpawns(eater,eater,stack,learn,Part.FINISH_SPAWN,"");
    }

    private static String mealKey(ItemStack stack) { return ObservedItemUse.hitKey(stack)+"/finish"; }

    // Enter inside FoodEffectTransfer, immediately around the actual Item
    // method. The stack may be gone by the time an item applies its effects.
    public static ItemStack finish(ItemStack stack,LivingEntity eater,Supplier<ItemStack> original) {
        if (eater.level().isClientSide) {
            if (!Part.FINISH_COOLDOWN.missing(stack) && !Part.FINISH_WEAR.missing(stack)
                    && !ImpactFlip.altered(stack,Part.FINISH_WEAR)) {
                if (!UseEmissions.predictsCompletion(stack)) return original.get();
                boolean meal;
                try { meal=FoodEffectTransfer.nativeMeal(stack); }
                catch (RuntimeException | LinkageError unreadable) { meal=true; }
                return meal ? original.get() : UseEmissions.complete(stack,eater,false,original);
            }
            var outer=suspend();
            try {
                ACTIVE.set(new HitEffects(stack,eater,false));
                return original.get();
            } finally {
                ACTIVE.remove();
                resume(outer);
            }
        }
        if (!(eater.level() instanceof ServerLevel level) || !level.getServer().isSameThread())
            return original.get();
        var previous=ACTIVE.get();
        HitEffects scope=null;
        boolean complete=false,learn=false;
        try {
            learn=previous==null && ObservedItemUse.observingMeal(eater,stack);
            boolean food=FoodEffectTransfer.nativeMeal(stack);
            boolean sample=learn && food && !(stack.getItem() instanceof net.minecraft.world.item.SuspiciousStewItem);
            if (sample || ToolRatings.mealAltered(stack)) scope=new HitEffects(stack,eater,sample);
            else complete=previous==null && !food;
        } catch (RuntimeException | LinkageError unreadable) {
            // An optional food provider must never stop the original meal.
            if (ToolRatings.mealAltered(stack)) scope=new HitEffects(stack,eater,false);
        }
        // Natural completion has its own address. A manual release never passes here.
        if (complete) return UseEmissions.complete(stack,eater,learn,original);
        if (scope==null && previous==null) return original.get();
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            var result=original.get();
            if (scope!=null) scope.remember(level);
            return result;
        } finally {
            if (previous==null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    private void remember(ServerLevel level) {
        if (key==null) return;
        media.finish(observed);
        var groups=spawns.groups();
        if (!observed.isEmpty() || groups!=null)
            ObservedItemUse.get(level).hits.remember(key,observed,groups);
    }

    // A hit or food callback may itself ask the user to swing. Its child
    // gesture must neither inherit its recording nor add to the parent.
    static HitEffects suspend() {
        var previous=ACTIVE.get();
        if (previous!=null) ACTIVE.remove();
        return previous;
    }

    static void resume(HitEffects previous) {
        if (previous!=null) ACTIVE.set(previous);
    }

    static BlinkTransfer.Scope blink(LivingEntity who) {
        var scope=ACTIVE.get();
        return scope==null ? UseEmissions.blink(who) : scope.blink;
    }

    static WearTransfer.Scope wear() {
        var scope=ACTIVE.get();
        return scope==null ? UseEmissions.wear() : scope.wear;
    }

    static CooldownTransfer.Scope cooldown() {
        var scope=ACTIVE.get();
        return scope==null ? UseEmissions.cooldown() : scope.clock;
    }

    public static HitSpawns spawns() {
        var call=ACTIVE.get();
        return call==null ? UseEmissions.spawns() : call.spawns;
    }

    public static HitMotion motion(Entity entity) {
        var call=ACTIVE.get();
        var motion=call==null ? UseEmissions.motion() : call.motion;
        return motion!=null && motion.participant(entity) ? motion : null;
    }

    public static HitMedia media() {
        var call=ACTIVE.get();
        if (call!=null) return call.media;
        var use=UseEmissions.media();
        return use!=null ? use : FlightImpact.media();
    }

    static double bearing(LivingEntity user,LivingEntity target) {
        double x=user.getX()-target.getX(),z=user.getZ()-target.getZ();
        // For a self-applied meal, push forward along the eater's facing.
        return x*x+z*z>1e-12 ? Math.atan2(z,x) : Math.toRadians(user.getYRot()-90);
    }

    public static boolean call(ItemStack stack,LivingEntity user,LivingEntity victim,
                               boolean nativeCall,BooleanSupplier original) {
        if (!(user.level() instanceof ServerLevel level) || !level.getServer().isSameThread())
            return original.getAsBoolean();
        var previous=ACTIVE.get();
        boolean track=stack.isDamageableItem() || NativeHit.supports(stack.getItem());
        if (!track && previous==null) return original.getAsBoolean();
        var scope=track ? new HitEffects(stack,user,victim,nativeCall && previous==null) : null;
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            boolean result=original.getAsBoolean();
            if (scope!=null) scope.remember(level);
            return result;
        } finally {
            if (previous==null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static void query(net.minecraft.world.phys.AABB box,java.util.List<?> found) {
        var scope=ACTIVE.get();
        if (scope!=null && scope.sweep!=null) scope.sweep.observe(box,found);
    }

    // Observe only the outermost attempt. Vanilla's own knockback, sounds,
    // thorns and secondary effects belong to hurt, not to the item's script.
    public static boolean damage(LivingEntity victim,DamageSource cause,float amount,BooleanSupplier original) {
        // Wait for the real health change, including damage cancellation,
        // absorption and immunity. A counter must not teach the attacking item.
        float before=victim.getHealth();
        int protection=victim.invulnerableTime;
        boolean accepted=resolveDamage(victim,cause,amount,original);
        if (accepted && victim.getHealth()<before && victim.isAlive() && !ItemPowerActivation.inCallback()
                && cause.getEntity() instanceof LivingEntity attacker && attacker!=victim
                && attacker.level()==victim.level() && attacker.isAlive() && victim.level() instanceof ServerLevel) {
            var flight=FlightImpact.suspend();
            try {
                TriggerRoutes.struck(victim,attacker,cause,protection);
            } finally {
                FlightImpact.resume(flight);
            }
        }
        return accepted;
    }

    private static boolean resolveDamage(LivingEntity victim,DamageSource cause,float amount,BooleanSupplier original) {
        var direct=cause.getDirectEntity();
        if (direct!=null && !(direct instanceof LivingEntity) && direct.getPersistentData().contains(ReturningCast.ANCHOR)
                && ShotOwner.belongs(direct,victim.getUUID())) return false;
        var scope=ACTIVE.get();
        if (scope!=null) {
            if (INDIRECT_HEAL.get()!=null) return original.getAsBoolean();
            var area=scope.sweep==null ? null : scope.sweep.match(victim,cause);
            boolean own=scope.participant(victim,direct) && scope.participant(victim,cause.getEntity());
            ACTIVE.remove();
            var parent=UseEmissions.suspend();
            var flight=FlightImpact.suspend();
            try {
                return own || area!=null ? scope.impact.damage(victim,cause,amount,original,area)
                        : original.getAsBoolean();
            } finally {
                FlightImpact.resume(flight);
                UseEmissions.resume(parent);
                ACTIVE.set(scope);
            }
        }
        var cast=UseEmissions.suspend();
        if (cast==null) return FlightImpact.damage(victim,cause,amount,original);
        try {
            return cast.impact.damage(victim,cause,amount,original);
        } finally {
            UseEmissions.resume(cast);
        }
    }

    public static void heal(LivingEntity who,float amount,Runnable original) {
        var scope=ACTIVE.get();
        UseImpact action;
        if (scope!=null) action=scope.participant(who,null) ? scope.impact : null;
        else {
            action=UseEmissions.impact();
            if (action==null) action=FlightImpact.healing(who);
        }
        if (action==null || INDIRECT_HEAL.get()!=null || !(amount>0) || !Float.isFinite(amount)) {
            original.run();
            return;
        }
        // Other listeners can relay a dose to a linked entity. Only the outer
        // request travels with the paper, so those links run exactly once.
        INDIRECT_HEAL.set(true);
        try { action.heal(who,amount,original); }
        finally { INDIRECT_HEAL.remove(); }
    }

    public static boolean fire(Entity victim,float seconds) {
        if (!Float.isFinite(seconds) || seconds<=0) return false;
        var scope=ACTIVE.get();
        if (scope==null) {
            var impact=UseEmissions.impact();
            if (!(victim instanceof LivingEntity who)) return false;
            if (impact==null) impact=FlightImpact.contact(who);
            return impact!=null && impact.fire(who,seconds);
        }
        if (scope.victim!=victim) return false;
        if (scope.noFire) return true;
        if (scope.key!=null) scope.note(Part.IGNITE,seconds,0);
        return false;
    }

    // Scale only the horizontal direction passed into the native callback.
    // Vanilla still owns resistance, existing momentum and the vertical hop.
    public static int pushSign(LivingEntity victim,double strength,double x,double z) {
        if (!Double.isFinite(strength) || strength<=0 || !Double.isFinite(x) || !Double.isFinite(z)) return 1;
        var scope=ACTIVE.get();
        if (scope==null) {
            var impact=UseEmissions.impact();
            if (impact==null) impact=FlightImpact.contact(victim);
            return impact==null ? 1 : impact.pushSign(victim,strength,x,z,null);
        }
        if (scope.meal) return 1;
        if (scope.victim!=victim) {
            var area=scope.sweep.candidate(victim);
            return area==null ? 1 : scope.impact.pushSign(victim,strength,x,z,area);
        }
        if (scope.noPush) return 0;
        if (scope.key!=null) {
            double turn=(x==0 && z==0) ? 0 : Math.atan2(z,x)-scope.direction;
            var row=scope.note(Part.KNOCKBACK,strength,turn);
            if (x==0 && z==0) row.putBoolean("vertical",true);
        }
        return scope.reversePush ? -1 : 1;
    }

    private boolean participant(LivingEntity recipient,Entity source) {
        return (recipient==victim || recipient==user) && (source==null || source==user || source==victim);
    }

    public static boolean blockStatus(LivingEntity recipient,MobEffectInstance effect,Entity source) {
        var scope=ACTIVE.get();
        if (scope==null) return UseEmissions.blockStatus(recipient,effect,source);
        if (scope.missingStatuses==null || !scope.participant(recipient,source)) return false;
        var id=ToolWorkHooks.statusId(effect);
        return id!=null && scope.missingStatuses.hasUUID(HitStatuses.slot(recipient!=scope.victim,id.toString()));
    }

    // Observe successful additions, not a rejected attempt against an immune mob.
    public static void applied(LivingEntity recipient,MobEffectInstance effect,Entity source,boolean forced) {
        var scope=ACTIVE.get();
        if (scope==null) {
            UseEmissions.applied(recipient,effect,source,forced);
            return;
        }
        if (scope.key==null || !scope.participant(recipient,source)) return;
        var id=ToolWorkHooks.statusId(effect);
        if (id==null || scope.listed.contains(id.toString())) return;
        boolean self=recipient!=scope.victim;
        HitStatuses.record(scope.observed,HitStatuses.slot(self,id.toString()),self,id.toString(),
                effect,forced,source,scope.user);
    }

    private CompoundTag note(Part part,double value,double turn) {
        var actions=observed.getList(part.name,Tag.TAG_COMPOUND);
        var row=new CompoundTag();
        row.putDouble("value",value);
        if (turn!=0) row.putDouble("turn",turn);
        actions.add(row);
        observed.put(part.name,actions);
        return row;
    }

    static final class History {
        private final ObservedItemUse owner;
        private final LinkedHashMap<String,CompoundTag> values=new LinkedHashMap<>();
        final CompoundTag flightLinks=new CompoundTag();
        History(ObservedItemUse owner) { this.owner=owner; }

        void rememberHeld(String key,CompoundTag sample,CompoundTag spawns,HeldPulse pulse) {
            var last=values.get(key);
            pulse.stamp(Part.MOTION,sample.getCompound(Part.MOTION.name),last);
            pulse.stamp(Part.STATUS,sample.getCompound(Part.STATUS.name),last);
            pulse.stamp(Part.USE_DAMAGE,sample.getCompound(Part.USE_DAMAGE.name),last);
            pulse.stamp(Part.USE_BLINK,sample.getCompound(Part.USE_BLINK.name),last);
            pulse.stamp(Part.USE_WEAR,sample.getCompound(Part.USE_WEAR.name),last);
            pulse.stamp(Part.USE_COOLDOWN,sample.getCompound(Part.USE_COOLDOWN.name),last);
            pulse.stamp(Part.HEAL,sample.getCompound(Part.HEAL.name),last);
            pulse.stamp(Part.USE_FIRE,sample.getCompound(Part.USE_FIRE.name),last);
            pulse.stamp(Part.USE_PUSH,sample.getCompound(Part.USE_PUSH.name),last);
            pulse.stamp(Part.SOUND,sample.getCompound(Part.SOUND.name),last);
            pulse.stamp(Part.PARTICLE,sample.getCompound(Part.PARTICLE.name),last);
            pulse.stamp(Part.SPAWN,spawns,last);
            remember(key,sample,spawns);
        }

        // A local trail can fill a gap, never replace a server broadcast.
        void trail(String key,String id,ListTag rows) {
            var last=values.get(key);
            if (last!=null && last.getCompound(Part.PARTICLE.name).contains(id)) {
                var previous=last.getCompound(Part.PARTICLE.name).getList(id,Tag.TAG_COMPOUND);
                if (!FlightTrails.timed(rows) || previous.size()!=1) return;
                var old=previous.getCompound(0);
                // 0.17.38 had no local flag. Upgrade its directed-only samples
                // after a new live observation; keep server broadcasts intact.
                if (!old.getBoolean(FlightTrails.LOCAL)) {
                    if (old.contains("options") || old.getBoolean("above$broadcast")) return;
                    var raw=old.getIntArray("frames");
                    for (int i=0;i<raw.length;i+=8) if (i+7>=raw.length || raw[i+3]!=0
                            || Float.intBitsToFloat(raw[i+7])!=1f) return;
                }
                if (old.getByteArray(FlightTrails.RHYTHM).length>=rows.getCompound(0)
                        .getByteArray(FlightTrails.RHYTHM).length) return;
            }
            var sample=new CompoundTag();
            var group=new CompoundTag();
            group.put(id,rows);
            sample.put(Part.PARTICLE.name,group);
            remember(key,sample,null);
        }

        void remember(String key,CompoundTag sample,CompoundTag spawns) {
            var last=values.get(key);
            var next=last==null ? new CompoundTag() : last.copy();
            // A large formation must not crowd out the existing sound, status
            // and motion samples. Keep each kind of summon as a complete group.
            var groups=next.getCompound(Part.SPAWN.name);
            next.remove(Part.SPAWN.name);
            next.merge(sample);
            if (next.sizeInBytes()>UseHistory.MAX_BYTES) return;
            if (spawns!=null) for (String id:spawns.getAllKeys()) {
                var previous=groups.get(id);
                groups.put(id,spawns.get(id));
                if (groups.sizeInBytes()>HitSpawns.MAX_FORMATION_BYTES) {
                    if (previous==null) groups.remove(id);
                    else groups.put(id,previous);
                }
            }
            if (!groups.isEmpty()) next.put(Part.SPAWN.name,groups);
            if (next.isEmpty() || next.equals(last)) return;
            values.remove(key);
            values.put(key,next);
            if (values.size()>512) values.remove(values.keySet().iterator().next());
            owner.setDirty();
        }

        void save(CompoundTag tag) {
            var data=new CompoundTag();
            values.forEach((k,v)->data.put(k,v.copy()));
            if (!data.isEmpty()) tag.put("HitSamples",data);
            if (!flightLinks.isEmpty()) tag.put("FlightLinks",flightLinks.copy());
        }

        void load(CompoundTag tag) {
            flightLinks.merge(tag.getCompound("FlightLinks"));
            var data=tag.getCompound("HitSamples");
            for (var key:data.getAllKeys()) {
                var row=data.getCompound(key);
                if (!row.isEmpty() && row.sizeInBytes()<=UseHistory.MAX_BYTES+HitSpawns.MAX_FORMATION_BYTES+128)
                    values.put(key,row.copy());
                if (values.size()>=512) break;
            }
        }
    }

    private static CompoundTag lastHit(ServerLevel level,ItemStack stack,Part part,String slot) {
        if (part.flight()) return ObservedItemUse.get(level).hits.values.get(FlightImpact.profile(stack,part)+ReleaseSamples.suffix(slot));
        if (part.meal()) return ObservedItemUse.get(level).hits.values.get(mealKey(stack));
        if (part.activeUse()) return ObservedItemUse.get(level).hits.values.get(UseEmissions.key(stack,part)
                +(part.press() ? ReleaseSamples.suffix(slot) : part.release() ? ReleaseSamples.time(slot) : ""));
        if (Part.HIT.missing(stack) || part!=Part.HIT_BLINK && part!=Part.HIT_WEAR && !NativeHit.supports(stack.getItem())) return null;
        return ObservedItemUse.get(level).hits.values.get(ObservedItemUse.hitKey(stack));
    }

    static java.util.Set<String> statuses(ServerLevel level,ItemStack stack) {
        return slots(level,stack,Part.STATUS);
    }

    static java.util.Set<String> slots(ServerLevel level,ItemStack stack,Part part) {
        if (part.release()) return ReleaseSamples.slots(ObservedItemUse.get(level).hits.values,
                UseEmissions.key(stack,part),stack,part);
        var slots=new java.util.TreeSet<String>();
        if (part.flight()) {
            String profile=FlightImpact.profile(stack,part);
            for (var entry:ObservedItemUse.get(level).hits.values.entrySet()) {
                if (!entry.getKey().startsWith(profile)) continue;
                String suffix=entry.getKey().substring(profile.length());
                if (!FlightImpact.validSuffix(suffix)) continue;
                for (String id:entry.getValue().getCompound(part.channel().name).getAllKeys())
                    slots.add(id+suffix);
            }
            if (part.missing(stack)) slots.addAll(ConceptRules.data(stack).getCompound(part.field).getAllKeys());
            return slots;
        }
        if (part.press()) {
            var history=ObservedItemUse.get(level).hits.values;
            var base=UseEmissions.key(stack,part);
            for (String suffix:UseEmissions.GESTURES.keySet()) {
                var hit=history.get(base+suffix);
                if (hit!=null) for (String id:hit.getCompound(part.channel().name).getAllKeys()) slots.add(id+suffix);
            }
        }
        var last=lastHit(level,stack,part,"");
        if (part.continuous()) return HeldWaves.slots(last==null ? new CompoundTag()
                : last.getCompound(part.channel().name),stack,part,HeldPulse.suffix(UseEmissions.key(stack,part)));
        if (last!=null) slots.addAll(last.getCompound(part.channel().name).getAllKeys());
        if (part.missing(stack)) slots.addAll(ConceptRules.data(stack).getCompound(part.field).getAllKeys());
        return slots;
    }

    static ListTag observed(ServerLevel level,ItemStack stack,Part part) {
        return observed(level,stack,part,"");
    }

    static ListTag observed(ServerLevel level,ItemStack stack,Part part,String slot) {
        var last=lastHit(level,stack,part,slot);
        if (last==null) return null;
        int time=part.continuous() ? HeldWaves.tick(slot) : -1;
        if (part.press() || part.release() || part.continuous() || part.flight()) slot=ReleaseSamples.id(slot);
        part=part.channel();
        var rows=part.grouped() ? last.getCompound(part.name).getList(slot,Tag.TAG_COMPOUND)
                : last.getList(part.name,Tag.TAG_COMPOUND);
        if (time>=0) {
            rows=HeldWaves.select(rows,time);
            if (rows==null) return null;
        }
        if (!valid(part,rows) || part==Part.STATUS && !slot.equals(HitStatuses.slot(rows))) return null;
        if (part.impact() && !slot.equals(UseImpact.slot(part,rows))) return null;
        if (part.media() && !slot.equals(HitMedia.slot(rows))) return null;
        if (part==Part.SPAWN && !slot.equals(HitSpawns.slot(rows))) return null;
        if (part==Part.USE_BLINK && !slot.equals(BlinkTransfer.slot(rows))) return null;
        if (part==Part.USE_WEAR && !slot.equals(WearTransfer.slot(rows))) return null;
        if (part==Part.USE_COOLDOWN && !slot.equals(CooldownTransfer.slot(rows))) return null;
        if (part==Part.MOTION && !slot.equals(HitMotion.slot(rows))) return null;
        return rows;
    }

    static String describe(Part part,ListTag rows) {
        if (rows==null || rows.isEmpty()) return part.description;
        if (part.channel()==Part.USE_BLINK)
            return BlinkTransfer.describe(rows)+(part.continuous() ? HeldPulse.describe(rows) : "");
        if (part.channel()==Part.USE_WEAR)
            return WearTransfer.describe(rows)+(part.continuous() ? HeldPulse.describe(rows) : "");
        if (part.channel()==Part.USE_COOLDOWN)
            return CooldownTransfer.describe(part,rows)+(part.continuous() ? HeldPulse.describe(rows) : "");
        if (part==Part.HEAL || part==Part.HIT_DAMAGE || part==Part.FINISH_DAMAGE || part==Part.SWEEP_PUSH)
            return UseImpact.describe(part.channel(),rows);
        if (part.meal()) return describe(part.channel(),rows);
        if (part.activeUse()) return UseEmissions.describe(part,rows)
                +(part.continuous() ? HeldPulse.describe(rows) : "");
        if (part==Part.SPAWN) return HitSpawns.describe(rows);
        if (part==Part.MOTION) return HitMotion.describe(rows);
        if (part.media()) return HitMedia.describe(part,rows);
        if (part==Part.STATUS) return HitStatuses.describe(rows);
        var value=rows.getCompound(0).getDouble("value");
        String text=part==Part.IGNITE ? "点燃 "+value+" 秒" : (ImpactFlip.reversed(rows) ? "反向推力 " : "击退力度 ")+value;
        return text+(rows.size()>1 ? "，共 "+rows.size()+" 次" : "")+"。"+part.description;
    }

    static boolean valid(Part part,ListTag rows) {
        if (part==Part.SPAWN) return rows.sizeInBytes()<=HitSpawns.MAX_FORMATION_BYTES && HitSpawns.valid(rows);
        if (rows.isEmpty() || rows.sizeInBytes()>UseHistory.MAX_BYTES) return false;
        if (part==Part.USE_BLINK) return BlinkTransfer.valid(rows);
        if (part==Part.USE_WEAR) return WearTransfer.valid(rows);
        if (part==Part.USE_COOLDOWN) return CooldownTransfer.valid(rows);
        if (part==Part.MOTION) return HitMotion.valid(rows);
        if (part.media()) return HitMedia.valid(part,rows);
        if (part==Part.STATUS) return HitStatuses.valid(rows);
        if (part.impact()) return UseImpact.valid(part,rows);
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            double value=row.getDouble("value");
            if (value<=0 || !Double.isFinite(value) || !Double.isFinite(row.getDouble("turn"))) return false;
            if (part==Part.IGNITE && !Float.isFinite((float)value)) return false;
        }
        return true;
    }

    static void write(CompoundTag source,ListTag rows) { source.put(SAMPLE,rows.copy()); }
    static ListTag read(CompoundTag source) { return source.getList(SAMPLE,Tag.TAG_COMPOUND); }

    static boolean copy(Part part,CompoundTag from,CompoundTag to) {
        var rows=read(from);
        if (!valid(part.channel(),rows)) return false;
        write(to,rows);
        return true;
    }

    // The child carries only the observed operation. Calling the entire donor
    // again here would also spend its durability and repeat unrelated effects.
    static boolean apply(Part part,LivingEntity user,LivingEntity target,CompoundTag grant) {
        var rows=HeldWaves.once(read(grant));
        return rows!=null && apply(part,user,target,grant,rows);
    }

    static boolean apply(Part part,LivingEntity user,LivingEntity target,CompoundTag grant,ListTag rows) {
        return apply(part,user,target,grant,rows,null);
    }

    static boolean apply(Part part,LivingEntity user,LivingEntity target,CompoundTag grant,ListTag rows,net.minecraft.world.phys.Vec3 site) {
        return apply(part,user,target,grant,rows,site,null);
    }

    static boolean apply(Part part,LivingEntity user,LivingEntity target,CompoundTag grant,ListTag rows,
                         net.minecraft.world.phys.Vec3 site,net.minecraft.world.item.Item host) {
        return apply(part,user,target,grant,rows,site,host,null,null);
    }

    static boolean apply(Part part,LivingEntity user,LivingEntity target,CompoundTag grant,ListTag rows,
                         net.minecraft.world.phys.Vec3 site,net.minecraft.world.item.Item host,
                         CompoundTag launcher,net.minecraft.world.phys.HitResult contact) {
        return apply(part,user,target,grant,rows,site,host,launcher,contact,-1);
    }

    // Keep the caster, the event partner and the actual recipient distinct.
    // Only the target of this hit can borrow its pre-hit hurt interval.
    static boolean apply(Part part,LivingEntity user,LivingEntity partner,CompoundTag grant,ListTag rows,
                         net.minecraft.world.phys.Vec3 site,net.minecraft.world.item.Item host,
                         CompoundTag launcher,net.minecraft.world.phys.HitResult contact,int protection) {
        return apply(part,user,partner,grant,rows,site,host,launcher,contact,protection,false);
    }

    // A missed pulse elapses. A missing resource still returns the remaining
    // recording, so neither a miss nor a reload can repeat an emitted frame.
    static boolean pulse(Part part,LivingEntity user,LivingEntity partner,CompoundTag grant,ListTag rows,
                         net.minecraft.world.phys.Vec3 site,net.minecraft.world.item.Item host,
                         net.minecraft.world.phys.HitResult contact,int protection) {
        return apply(part,user,partner,grant,rows,site,host,null,contact,protection,true);
    }

    private static boolean apply(Part part,LivingEntity user,LivingEntity partner,CompoundTag grant,ListTag rows,
                         net.minecraft.world.phys.Vec3 site,net.minecraft.world.item.Item host,
                         CompoundTag launcher,net.minecraft.world.phys.HitResult contact,int protection,boolean pulse) {
        if (!valid(part,rows) || !(user.level() instanceof ServerLevel)) return false;
        int mode=RecipientRoutes.mode(grant);
        boolean directed=mode!=RecipientRoutes.ORIGINAL;
        var target=directed ? RecipientRoutes.resolve(mode,user,partner,site) : partner;
        if (target==null) return pulse && directed;
        if (target.level()!=user.level() || !ItemPowerActivation.enterCallback(grant)) return false;
        int after=target.invulnerableTime;
        boolean extra=protection>=0 && protection<=10 && after>protection && target==partner && target!=user
                && part==Part.USE_DAMAGE && !ImpactFlip.reversed(rows) && !rows.getCompound(0).contains("sweep")
                && (directed || LandingGrants.needsTarget(part,rows));
        if (extra) target.invulnerableTime=protection;
        // A hit can synchronously trigger another borrowed action. Do not
        // make the outer donor learn (or silence) the detached action.
        var previous=ACTIVE.get();
        if (previous!=null) ACTIVE.remove();
        var casting=UseEmissions.suspend();
        try {
            if (part==Part.USE_BLINK) return BlinkTransfer.apply(user,target,rows,contact,directed);
            if (part==Part.USE_WEAR) return WearTransfer.apply(directed ? target : user,directed && target!=user ? null : host,grant,rows);
            if (part==Part.USE_COOLDOWN) return CooldownTransfer.apply(directed ? target : user,directed && target!=user ? null : host,rows);
            if (part==Part.SPAWN) return HitSpawns.apply(rows,user,target,site,launcher,directed);
            if (part==Part.MOTION) return HitMotion.apply(rows,user,target,directed);
            if (!directed && contact!=null && part==Part.PARTICLE && FlightTrails.timed(rows))
                return FlightTrails.emitAt(user,target,rows,site);
            if (part.media()) return HitMedia.apply(part,rows,user,target,site,directed);
            if (part==Part.STATUS) return HitStatuses.apply(rows,user,target,directed);
            if (part.impact()) return UseImpact.apply(part,rows,user,target,directed);
            double angle=bearing(user,target);
            for (int i=0;i<rows.size();i++) {
                var row=rows.getCompound(i);
                double value=row.getDouble("value");
                if (part==Part.IGNITE) ToolWorkHooks.ignite(target,(float)value);
                else {
                    UseImpact.knockback(target,row,angle,ImpactFlip.reversed(rows));
                }
            }
            return true;
        } finally {
            if (extra) target.invulnerableTime=Math.max(after,target.invulnerableTime);
            if (previous!=null) ACTIVE.set(previous);
            UseEmissions.resume(casting);
            ItemPowerActivation.leaveCallback();
        }
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/** Capture the press, ongoing use or release callback itself. Each phase has its own
 * samples and cuts, even if both phases emit the same resource. */
public final class UseEmissions {
    private static final ThreadLocal<UseEmissions> ACTIVE=new ThreadLocal<>();
    // Keep old air-use sheets and holes at the original address. All
    // components of an interaction share the same caller and contact point.
    public enum Gesture {
        BLOCK("@block","右键方块",Anchor.BLOCK),
        FIRST("@first","方块优先交互",Anchor.BLOCK),
        ENTITY("@entity","右键生物",Anchor.ENTITY),
        LEFT("@left","左键实体",Anchor.ENTITY),
        COMPLETE("@complete","使用完成",Anchor.USER),
        THROW("@throw","独立投掷",Anchor.USER),
        SWING("@swing","挥动",Anchor.USER),
        CHECK("@check","破坏检查",Anchor.BLOCK),
        START("@start","开始挖掘",Anchor.BLOCK),
        MINE("@mine","采掘",Anchor.BLOCK);

        final String suffix,label;
        final Anchor anchor;

        Gesture(String suffix,String label,Anchor anchor) {
            this.suffix=suffix;
            this.label=label;
            this.anchor=anchor;
        }
    }

    private enum Anchor { USER, ENTITY, BLOCK }
    static final java.util.Map<String,Gesture> GESTURES=java.util.Arrays.stream(Gesture.values())
            .collect(java.util.stream.Collectors.toUnmodifiableMap(g->g.suffix,g->g));
    static boolean click(String suffix) { return GESTURES.containsKey(suffix); }
    static boolean entitySite(String suffix) { return click(suffix) && GESTURES.get(suffix).anchor==Anchor.ENTITY; }
    static boolean blockSite(String suffix) { return click(suffix) && GESTURES.get(suffix).anchor==Anchor.BLOCK; }
    static String stage(String suffix) {
        var gesture=GESTURES.get(suffix);
        return gesture==null ? "右键" : gesture.label;
    }

    private record Click(String suffix,LivingEntity target,BlockPos block) {}

    static boolean predictsCompletion(ItemStack stack) { return Phase.PRESS.predictedCut(stack); }

    static ItemStack complete(ItemStack stack,LivingEntity user,boolean learn,Supplier<ItemStack> original) {
        var click=new Click(Gesture.COMPLETE.suffix,null,null);
        return user.level().isClientSide ? predict(stack,user,-1,Phase.PRESS,click,original)
                : invoke(stack,user,Phase.PRESS,learn,0,click,original);
    }

    public static InteractionResult interact(ItemStack stack,LivingEntity user,ObservedItemUse.Trigger trigger,
                                             LivingEntity target,BlockPos block,boolean observed,Supplier<InteractionResult> original) {
        var gesture=switch (trigger) {
            case ENTITY -> Gesture.ENTITY;
            case FIRST -> Gesture.FIRST;
            case BLOCK -> Gesture.BLOCK;
            default -> throw new IllegalArgumentException("Not a contact callback");
        };
        var click=new Click(gesture.suffix,target,block);
        return user.level().isClientSide ? predict(stack,user,-1,Phase.PRESS,click,original)
                : invoke(stack,user,Phase.PRESS,observed,0,click,original);
    }

    // The boolean has a different meaning in each loader hook. Preserve it
    // exactly, even when an item emits an effect and vetoes the normal action.
    public static boolean gesture(ItemStack stack,LivingEntity user,Gesture gesture,Entity target,
                                  BlockPos block,java.util.function.BooleanSupplier original) {
        if (stack.isEmpty()) return original.getAsBoolean();
        boolean client=user.level().isClientSide;
        boolean observe=!client && user instanceof ServerPlayer && !user.isSpectator()
                && !(user instanceof ItemPowerActivation.PowerUser) && AbilitySource.current(user)==null
                && (user.getMainHandItem()==stack || gesture==Gesture.SWING && user.getOffhandItem()==stack)
                && !ItemPowerActivation.inCallback() && !ConceptItemGrafting.isInItemPowerProxy()
                && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()
                && !net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace()
                        .equals(com.abovethememe.AboveTheMemeMod.MOD_ID);
        var parent=HitEffects.suspend();
        try {
            if ((!observe || parent!=null) && ACTIVE.get()==null && !Phase.PRESS.cut(stack))
                return original.getAsBoolean();
            var click=new Click(gesture.suffix,target instanceof LivingEntity living ? living : null,block);
            if (client) return predict(stack,user,-1,Phase.PRESS,click,original::getAsBoolean);
            try (var source=AbilitySource.enter(user,stack,-1)) {
                return invoke(stack,user,Phase.PRESS,observe && parent==null,0,click,original::getAsBoolean);
            }
        } finally {
            HitEffects.resume(parent);
        }
    }

    // Whole equipment proxies invoke the item directly. Apply their existing
    // cuts there too without teaching the hand or the borrowed stack.
    static boolean borrowedLeft(ItemStack stack,net.minecraft.world.entity.player.Player user,Entity target) {
        return gesture(stack,user,Gesture.LEFT,target,null,()->stack.getItem().onLeftClickEntity(stack,user,target));
    }

    private enum Phase {
        PRESS(Part.USE_MOTION,Part.USE_SHOT,Part.USE_SOUND,Part.USE_PARTICLE,Part.USE_STATUS,
                Part.USE_DAMAGE,Part.USE_FIRE,Part.USE_PUSH,Part.USE_HEAL),
        HELD(Part.HOLD_MOTION,Part.HOLD_SHOT,Part.HOLD_SOUND,Part.HOLD_PARTICLE,Part.HOLD_STATUS,
                Part.HOLD_DAMAGE,Part.HOLD_FIRE,Part.HOLD_PUSH,Part.HOLD_HEAL),
        RELEASE(Part.RELEASE_MOTION,Part.RELEASE_SHOT,Part.RELEASE_SOUND,Part.RELEASE_PARTICLE,Part.RELEASE_STATUS,
                Part.RELEASE_DAMAGE,Part.RELEASE_FIRE,Part.RELEASE_PUSH,Part.RELEASE_HEAL);

        final Part motion,shots,sound,particles,status,damage,fire,push,heal;
        Phase(Part motion,Part shots,Part sound,Part particles,Part status,Part damage,Part fire,Part push,Part heal) {
            this.motion=motion;
            this.shots=shots;
            this.sound=sound;
            this.particles=particles;
            this.status=status;
            this.damage=damage;
            this.fire=fire;
            this.push=push;
            this.heal=heal;
        }

        boolean cut(ItemStack stack) {
            return predictedCut(stack) || FlightImpact.altered(stack) || LandingGrants.active(MiningGrants.on(stack)) || shots.missing(stack)
                    || ImpactFlip.altered(stack,damage) || ImpactFlip.altered(stack,heal);
        }

        Part blink() {
            return switch (this) {
                case PRESS -> Part.USE_BLINK;
                case HELD -> Part.HOLD_BLINK;
                case RELEASE -> Part.RELEASE_BLINK;
            };
        }

        Part wear() {
            return switch (this) {
                case PRESS -> Part.USE_WEAR;
                case HELD -> Part.HOLD_WEAR;
                case RELEASE -> Part.RELEASE_WEAR;
            };
        }

        Part cooldown() {
            return switch (this) {
                case PRESS -> Part.USE_COOLDOWN;
                case HELD -> Part.HOLD_COOLDOWN;
                case RELEASE -> Part.RELEASE_COOLDOWN;
            };
        }

        boolean predictedCut(ItemStack stack) {
            return blink().missing(stack) || wear().missing(stack) || ImpactFlip.altered(stack,wear()) || cooldown().missing(stack) || motion.missing(stack) || ImpactFlip.altered(stack,motion)
                    || ImpactFlip.altered(stack,push) || status.missing(stack) || damage.missing(stack)
                    || fire.missing(stack) || push.missing(stack) || heal.missing(stack)
                    || sound.missing(stack) || particles.missing(stack);
        }
    }

    private final HitMedia media;
    private final CooldownTransfer.Scope clock;
    private final WearTransfer.Scope wear;
    private final BlinkTransfer.Scope blink;
    private final HitSpawns spawns;
    private final HitMotion motion;
    private final String key,hold,motionKey;
    private final CompoundTag moves,note,missingStatuses;
    private final LivingEntity user;
    final UseImpact impact;

    private UseEmissions(ItemStack stack,LivingEntity user,Phase phase,boolean learn,boolean client,Click click) {
        this.user=user;
        note=learn ? new CompoundTag() : null;
        missingStatuses=phase.status.missing(stack) ? ConceptRules.data(stack).getCompound(phase.status.field) : null;
        var part=phase.motion;
        boolean release=phase==Phase.RELEASE;
        String base=phase==Phase.HELD ? heldKey(stack) : key(stack,release);
        key=learn ? base : null;
        hold=click!=null ? click.suffix : release ? ReleaseSamples.hold(stack,user,base)
                : phase==Phase.HELD ? HeldPulse.current(stack,user,base) : "";
        wear=new WearTransfer.Scope(stack,user,phase.wear(),hold,note);
        clock=new CooldownTransfer.Scope(stack,user,phase.cooldown(),hold,note);
        impact=new UseImpact(user,stack,hold,note,phase.damage,phase.fire,phase.push,phase.heal);
        motionKey=learn || part.missing(stack) || ImpactFlip.altered(stack,part) ? motionKey(stack,base) : null;
        moves=learn ? new CompoundTag() : null;
        LivingEntity target=click!=null && click.target!=null ? click.target : user;
        blink=BlinkTransfer.scope(stack,user,target,phase.blink(),hold,note);
        motion=motionKey==null ? null : new HitMotion(user,target,stack,moves,part,
                phase==Phase.HELD ? HeldPulse.current(stack,user,motionKey)
                        : click!=null || hold.isEmpty() ? hold : ReleaseSamples.time(hold)+ReleaseSamples.mode(motionKey));
        var site=click==null || click.block==null ? null : net.minecraft.world.phys.Vec3.atCenterOf(click.block);
        media=new HitMedia(user,target,stack,learn,phase.sound,phase.particles,hold,site);
        spawns=client ? null : new HitSpawns(user,target,stack,learn,phase.shots,hold,site);
    }

    static UseEmissions suspend() {
        var active=ACTIVE.get();
        if (active!=null) ACTIVE.remove();
        return active;
    }

    static void resume(UseEmissions previous) {
        if (previous!=null) ACTIVE.set(previous);
    }

    static UseImpact impact() {
        var scope=ACTIVE.get();
        return scope==null ? null : scope.impact;
    }

    static BlinkTransfer.Scope blink(LivingEntity who) {
        var scope=ACTIVE.get();
        return scope==null ? FlightImpact.blink(who) : scope.blink;
    }

    static WearTransfer.Scope wear() {
        var scope=ACTIVE.get();
        return scope==null ? null : scope.wear;
    }

    static CooldownTransfer.Scope cooldown() {
        var scope=ACTIVE.get();
        return scope==null ? null : scope.clock;
    }

    static HitMotion motion() {
        var active=ACTIVE.get();
        return active==null ? null : active.motion;
    }

    static HitSpawns spawns() {
        var active=ACTIVE.get();
        return active==null ? null : active.spawns;
    }

    static HitMedia media() {
        var active=ACTIVE.get();
        return active==null ? null : active.media;
    }

    // Only the synchronous operation belongs to this tool. Never copy an
    // unrelated source, or bind a detached action to a donor entity UUID.
    private boolean participant(LivingEntity recipient,Entity source) {
        return recipient.level()==user.level() && (source==null || source==user || source==recipient);
    }

    static boolean blockStatus(LivingEntity recipient,MobEffectInstance effect,Entity source) {
        var scope=ACTIVE.get();
        if (scope==null) return FlightImpact.blockStatus(recipient,effect,source);
        if (scope.missingStatuses==null || !scope.participant(recipient,source)) return false;
        var id=ToolWorkHooks.statusId(effect);
        return id!=null && ReleaseSamples.removed(scope.missingStatuses,
                HitStatuses.slot(recipient==scope.user,id.toString()),scope.hold);
    }

    static void applied(LivingEntity recipient,MobEffectInstance effect,Entity source,boolean forced) {
        var scope=ACTIVE.get();
        if (scope==null) {
            FlightImpact.applied(recipient,effect,source,forced);
            return;
        }
        if (scope.note==null || !scope.participant(recipient,source)) return;
        var id=ToolWorkHooks.statusId(effect);
        if (id==null) return;
        boolean self=recipient==scope.user;
        String slot=HitStatuses.slot(self,id.toString());
        if (!scope.impact.select(recipient,"status/"+slot)) return;
        HitStatuses.record(scope.note,slot,self,id.toString(),effect,forced,source,scope.user);
    }

    static String key(ItemStack stack,boolean release) {
        return ObservedItemUse.hitKey(stack)+(release ? "/release" : "/use");
    }

    // Keep the established projectile and sound keys. A momentum sample
    // belongs to the exact enchantments that produced it (e.g. Riptide III).
    private static String motionKey(ItemStack stack,String base) {
        var levels=new java.util.TreeMap<String,Integer>();
        for (var value:ItemEnchantments.rows(stack)) {
            var row=(CompoundTag)value;
            levels.put(row.getString("id"),row.getInt("lvl"));
        }
        if (levels.isEmpty()) return base+"/motion";
        int version=base.indexOf('@');
        var identity=base.substring(0,version);
        var digest=java.util.UUID.nameUUIDFromBytes((identity+levels).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return ShotSignature.base(identity)+"#"+digest+base.substring(version)+"/motion";
    }

    static String key(ItemStack stack,Part part) {
        if (part.flight()) return FlightImpact.key(stack);
        String base=part.continuous() ? heldKey(stack) : key(stack,part.release());
        return part.channel()==Part.MOTION ? motionKey(stack,base) : base;
    }

    private static String heldKey(ItemStack stack) {
        return ObservedItemUse.heldKey(stack)+"/held";
    }

    // Some items push the local player on both logical sides. Mirror only
    // the cut, never learn or fire a graft from client prediction.
    public static <T> T predict(ItemStack stack,LivingEntity user,int remaining,Supplier<T> original) {
        return predict(stack,user,remaining,remaining>=0 ? Phase.RELEASE : Phase.PRESS,null,original);
    }

    private static <T> T predict(ItemStack stack,LivingEntity user,int remaining,Phase phase,Click click,Supplier<T> original) {
        var parent=suspend();
        try {
            if (!phase.predictedCut(stack)) return original.get();
            try (var context=AbilitySource.enter(user,stack,remaining)) {
                ACTIVE.set(new UseEmissions(stack,user,phase,false,true,click));
                return original.get();
            }
        } finally {
            ACTIVE.remove();
            resume(parent);
        }
    }

    public static <T> T invoke(ItemStack stack,LivingEntity user,boolean release,boolean observed,Supplier<T> nativeUse) {
        if (!release && user.level() instanceof ServerLevel server && server.getServer().isSameThread())
            HeldPulse.reset(user);
        return invoke(stack,user,release ? Phase.RELEASE : Phase.PRESS,observed,0,null,nativeUse);
    }

    public static void tick(ItemStack stack,LivingEntity user,int remaining,Runnable original) {
        if (user.level().isClientSide) {
            predict(stack,user,remaining,Phase.HELD,null,()->{ original.run(); return null; });
            return;
        }
        var context=AbilitySource.current(user);
        boolean held=user instanceof ServerPlayer && !user.isSpectator() && !stack.isEmpty()
                && user.getUseItem()==stack && user.getItemInHand(user.getUsedItemHand())==stack;
        int elapsed=held && context!=null ? context.heldTicks(stack) : -1;
        boolean observe=elapsed>=0 && !(user instanceof ItemPowerActivation.PowerUser)
                && ItemCallbacks.useTick(stack.getItem());
        invoke(stack,user,Phase.HELD,observe,elapsed,null,()->{ original.run(); return null; });
        if (elapsed>=0 && user.getUseItem()==stack && !stack.isEmpty())
            UseGrants.tick(user,stack,elapsed+1);
    }

    private static <T> T invoke(ItemStack stack,LivingEntity user,Phase phase,boolean observed,int elapsed,Click click,Supplier<T> nativeUse) {
        if (!(user.level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return nativeUse.get();
        var parent=ACTIVE.get();
        boolean learn=observed && parent==null && !ItemPowerActivation.inCallback()
                && !ConceptItemGrafting.isInItemPowerProxy() && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress();
        var scope=learn || phase.cut(stack) ? new UseEmissions(stack,user,phase,learn,false,click) : null;
        if (scope==null && parent==null) return nativeUse.get();
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            T result=nativeUse.get();
            // PASS can still emit real effects before vanilla tries the next action.
            if (scope!=null && scope.key!=null && (click==null || result!=InteractionResult.FAIL)) {
                var pulse=phase==Phase.HELD ? HeldPulse.tick(user,stack,scope.motionKey,elapsed) : null;
                if (!scope.moves.isEmpty()) scope.save(level,scope.motionKey,scope.moves,null,pulse);
                var note=scope.note;
                scope.media.finish(note);
                var shots=scope.spawns.finishCast();
                if (shots!=null || !note.isEmpty()) scope.save(level,scope.key,note,shots,pulse);
            }
            return result;
        } finally {
            if (parent==null) ACTIVE.remove();
            else ACTIVE.set(parent);
            if (scope!=null) scope.spawns.finishBlocked(level);
        }
    }

    private void save(ServerLevel level,String profile,CompoundTag sample,CompoundTag shots,HeldPulse pulse) {
        var history=ObservedItemUse.get(level).hits;
        if (click(hold)) history.remember(profile+hold,sample,shots);
        else if (pulse!=null) history.rememberHeld(profile,sample,shots,pulse);
        else {
            if (!hold.isEmpty()) history.remember(profile+ReleaseSamples.time(hold),sample,shots);
            history.remember(profile,sample,shots);
        }
    }

    static String describe(Part part,ListTag rows) {
        String trigger=part.press() ? ReleaseSamples.selected(rows) : "";
        if (part.channel()==Part.MOTION) return HitMotion.describe(rows)
                +(entitySite(trigger) && HitMotion.targets(rows) ? "手持或技能瞄准 32 格内的生物。" : "");
        if (part.channel().media() && (entitySite(trigger) || blockSite(trigger))) return HitMedia.describe(part,rows)
                +(entitySite(trigger) ? "目标处的效果跟随新瞄准的生物。" : "点击处的效果跟随新瞄准的方块。")
                +"对空时以自身为原点。";
        if (part.flightMedia()) return HitMedia.describe(part,rows)
                +"瞄准生物时在目标处播放，对空使用时在自身播放。";
        if (part.aimed()) {
            String effect=part.impact() ? UseImpact.describe(part.channel(),rows) : HitStatuses.describe(rows);
            return effect+(rows.getCompound(0).getBoolean("self") ? "施加给使用者。" : "手持或技能瞄准 32 格内的生物，吃下或踩踏时作用于当事者。");
        }
        if (part.channel()==Part.SPAWN) {
            var first=rows.getCompound(0);
            int count=first.contains("key") ? first.getInt("count") : rows.size();
            double speed=HitSpawns.launchSpeed(first);
            return "按新朝向发射 "+count+" 个 "+HitSpawns.slot(rows)+"。"
                    +(speed>0 ? (count>1 ? "首发" : "")+"初速约 "+Math.round(speed*100)/100.0+" 格/刻。" : "");
        }
        return HitMedia.describe(part,rows);
    }
}

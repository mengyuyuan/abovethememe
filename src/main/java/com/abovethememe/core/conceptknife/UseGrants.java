package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/** Each detached operation lives on the same carrier as its removable paper.
 * The selector is a view. A stale entry can never cast a transferred grant. */
public final class UseGrants {
    private static final String CAST="use_piece|";
    private static final String POWERED="above$usePowered", FACE="above$useFace";
    private UseGrants() {}

    private static Part direct(String key,CompoundTag grants) {
        var part=Part.parse(key);
        if (part==null) return null;
        return switch (TriggerRoutes.mode(grants.getCompound(key))) {
            case TriggerRoutes.DEFAULT -> part.activeUse() ? part : null;
            case TriggerRoutes.USE -> part.sampled() ? part : null;
            default -> null;
        };
    }

    private static String spec(String key,CompoundTag grant,Part part) {
        return CAST+key+"|"+(PulseRuns.tail(key) ? PulseRuns.title(part,grant) : ImpactFlip.label(part,
                part.label(part.slot(grant)),ImpactFlip.reversed(HitEffects.read(grant))));
    }

    static boolean skill(String spec) { return spec!=null && spec.startsWith(CAST); }

    static void sync(LivingEntity entity,CompoundTag grants) {
        if (!(entity instanceof ServerPlayer)) return;
        SeveredCapabilityProvider.get(entity).ifPresent(cap->{
            boolean changed=cap.getBorrowedActiveSkills().removeIf(UseGrants::skill);
            for (String key:grants.getAllKeys()) {
                var part=direct(key,grants);
                if (part==null) continue;
                cap.addBorrowedActiveSkill(spec(key,grants.getCompound(key),part));
                changed=true;
            }
            if (!changed) return;
            SeveredCapabilityProvider.syncToPersistentData(entity,cap);
            ConceptKnifeDispatcher.syncSever(entity);
        });
    }

    // A host whose own right click opens a menu can still fire via the selector.
    static void appendHeld(Player player,Set<String> skills) {
        for (var hand:net.minecraft.world.InteractionHand.values()) {
            var host=player.getItemInHand(hand);
            appendSkills(skills,host,MiningGrants.on(host));
        }
        for (var host:player.getArmorSlots()) appendSkills(skills,host,EffectRoutes.worn(host));
    }

    private static void appendSkills(Set<String> skills,ItemStack host,CompoundTag grants) {
        if (grants==null) return;
        for (String key:grants.getAllKeys()) {
            var part=direct(key,grants);
            if (part!=null && (!DeathMeal.canEat(host) || TriggerRoutes.mode(grants.getCompound(key))==TriggerRoutes.USE))
                skills.add(spec(key,grants.getCompound(key),part));
        }
    }

    static boolean cast(ServerPlayer player,String spec) {
        if (!player.isAlive() || player.isSpectator()) return false;
        if (fire(player,MiningGrants.body(player),spec)) return true;
        for (var hand:net.minecraft.world.InteractionHand.values()) {
            var host=player.getItemInHand(hand);
            var grants=MiningGrants.on(host);
            if (grants==null) continue;
            if (DeathMeal.canEat(host) && grants.getAllKeys().stream().noneMatch(k->
                    TriggerRoutes.mode(grants.getCompound(k))==TriggerRoutes.USE && spec.startsWith(CAST+k+"|"))) continue;
            if (fire(player,grants,spec,-1,host.getItem())) {
                MiningGrants.clearSpent(host,grants);
                return true;
            }
        }
        for (var host:player.getArmorSlots())
            if (fire(player,EffectRoutes.worn(host),spec,-1,host.getItem())) return true;
        return false;
    }

    private static boolean fire(LivingEntity actor,CompoundTag grants,String selected) {
        return fire(actor,grants,selected,-1,null);
    }

    // Existing sheets keep their hold/release behaviour. Finite recordings
    // respond to the edge only, even on a host with its own use countdown.
    private static boolean fire(LivingEntity actor,CompoundTag grants,String selected,int elapsed,Item host) {
        if (grants==null || ItemPowerActivation.inCallback()) return false;
        boolean done=false;
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=direct(key,grants);
            if (part==null) continue;
            var state=grants.getCompound(key);
            // The grant key contains its UUID. The trailing localized title can
            // differ on an existing save or after a resource/language change.
            if (selected!=null && !selected.startsWith(CAST+key+"|")) continue;
            if (part.continuous() && PulseRuns.finite(state)) {
                if (elapsed<=0) done|=trigger(actor,grants,key,part,null,null,true,host);
                continue;
            }
            if (TriggerRoutes.mode(state)==TriggerRoutes.USE) {
                if (elapsed>0) continue;
                var rows=HeldWaves.once(HitEffects.read(state));
                if (rows!=null) done|=apply(part,actor,state,rows,true,host,grants);
                continue;
            }
            if (!part.continuous() && elapsed>0) continue;
            var rows=HitEffects.read(state);
            if (part.continuous()) rows=elapsed>=0 ? HeldWaves.due(rows,elapsed) : HeldWaves.once(rows);
            if (rows!=null) done|=apply(part,actor,state,rows,true,host,grants);
        }
        return done;
    }

    // Reacquire the recipient on every aimed pulse. An unmodified meal or
    // contact effect keeps its original eater or visitor.
    static boolean apply(Part part,LivingEntity actor,CompoundTag state,net.minecraft.nbt.ListTag rows,boolean aimed,Item host) {
        return apply(part,actor,state,rows,aimed,host,null);
    }

    private static boolean apply(Part part,LivingEntity actor,CompoundTag state,net.minecraft.nbt.ListTag rows,
                                 boolean aimed,Item host,CompoundTag grants) {
        int role=RecipientRoutes.mode(state);
        if (role!=RecipientRoutes.ORIGINAL) {
            var partner=role==RecipientRoutes.OTHER || role==RecipientRoutes.OWNER ? RecipientRoutes.opponent(actor) : actor;
            return HitEffects.apply(part.channel(),actor,partner,state,rows,null,host,grants,null);
        }
        LivingEntity recipient=actor;
        String trigger=part.press() ? ReleaseSamples.selected(rows) : "";
        boolean entity=UseEmissions.entitySite(trigger);
        boolean spatial=part.channel().media() || part.launch();
        net.minecraft.world.phys.Vec3 site=null;
        if (aimed && spatial && UseEmissions.blockSite(trigger)
                && actor.pick(32,1,false) instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK)
            site=net.minecraft.world.phys.Vec3.atCenterOf(hit.getBlockPos());
        if (aimed && (part.flightMedia() || entity && spatial) && actor instanceof ServerPlayer player) {
            var seen=ConceptKnifeDispatcher.findAimedLiving(player.serverLevel(),player,32);
            if (seen!=null && player.hasLineOfSight(seen)) recipient=seen;
        }
        boolean needsTarget=part.channel()==Part.USE_BLINK && BlinkTransfer.targets(rows)
                || part.aimed() && !rows.isEmpty() && !rows.getCompound(0).getBoolean("self")
                || entity && part.channel()==Part.MOTION && HitMotion.targets(rows);
        if (TriggerRoutes.mode(state)==TriggerRoutes.USE && !rows.isEmpty())
            needsTarget=LandingGrants.needsTarget(part.channel(),rows);
        if (aimed && needsTarget && actor instanceof ServerPlayer player) {
            recipient=ConceptKnifeDispatcher.findAimedLiving(player.serverLevel(),player,32);
            if (recipient==null || !player.hasLineOfSight(recipient)) return true;
        }
        return HitEffects.apply(part.channel(),actor,recipient,state,rows,site,host,grants,null);
    }

    static boolean trigger(LivingEntity actor,CompoundTag grants,String key,Part part,BlockPos pos,Direction face) {
        return trigger(actor,grants,key,part,pos,face,false,null);
    }

    static boolean trigger(LivingEntity actor,CompoundTag grants,String key,Part part,BlockPos pos,Direction face,
                           boolean aimed,Item host) {
        return trigger(actor,grants,key,part,pos,face,aimed,host,null,null);
    }

    static boolean trigger(LivingEntity actor,CompoundTag grants,String key,Part part,BlockPos pos,Direction face,
                           boolean aimed,Item host,BurstOrigin origin,LivingEntity initial) {
        var state=grants.getCompound(key);
        if (part.continuous() && PulseRuns.tail(key)) {
            if (!PulseRuns.resume(key,actor,pos,face,aimed,host,origin)) return false;
            grants.remove(key);
            return true;
        }
        if (part.continuous() && PulseRuns.finite(state)) return PulseRuns.start(part,actor,state,pos,face,aimed,host,origin,initial,-1);
        var rows=HeldWaves.once(HitEffects.read(state));
        return rows!=null && HitEffects.apply(part.channel(),actor,actor,state,rows,null,host);
    }

    public static boolean canHold(ItemStack stack) {
        if (ItemLooks.hold(stack)) return true;
        var grants=MiningGrants.on(stack);
        if (grants==null) return false;
        for (var key:grants.getAllKeys()) {
            var part=direct(key,grants);
            if (part!=null && part.continuous() && TriggerRoutes.mode(grants.getCompound(key))==TriggerRoutes.DEFAULT
                    && !PulseRuns.finite(grants.getCompound(key))
                    && HeldWaves.tick(part.slot(grants.getCompound(key)))<0)
                return !DeathMeal.canEat(stack);
        }
        return false;
    }

    // Ordinary items have no use action. Start vanilla hand tracking on both
    // sides. A bow or menu keeps the result and lifetime of its original use.
    public static InteractionResultHolder<ItemStack> start(Player player,InteractionHand hand,ItemStack stack,
                                                            InteractionResultHolder<ItemStack> result) {
        if (result==null || result.getResult()!=InteractionResult.PASS || player.isUsingItem()
                || player.isSpectator() || player.getItemInHand(hand)!=stack || stack.isEmpty()
                || ConceptItemGrafting.isInItemPowerProxy()) return result;
        if (canHold(stack)) player.startUsingItem(hand);
        else {
            if (!ItemLooks.styled(stack,player) || DeathMeal.canEat(stack) || stack.useOnRelease()) return result;
            ItemLooks.begin(player,hand,stack);
        }
        return player.getUseItem()==stack ? InteractionResultHolder.consume(stack) : result;
    }

    static void tick(LivingEntity actor,ItemStack host,int elapsed) {
        var grants=MiningGrants.on(host);
        if (grants!=null && !DeathMeal.canEat(host) && !ConceptItemGrafting.isInItemPowerProxy())
            fire(actor,grants,null,elapsed,host.getItem());
    }

    public static boolean held(Player player,ItemStack host) {
        var grants=MiningGrants.on(host);
        if (grants==null || player.isSpectator() || DeathMeal.canEat(host)
                || ConceptItemGrafting.isInItemPowerProxy()) return false;
        boolean used=fire(player,grants,null,player.getUseItem()==host ? 0 : -1,host.getItem());
        if (used) MiningGrants.clearSpent(host,grants);
        return used;
    }

    static void natural(LivingEntity actor,boolean landing) {
        if (landing) TriggerRoutes.living(actor,actor,TriggerRoutes.LAND);
        if (actor instanceof Player || (actor instanceof Chicken)==landing) return;
        fire(actor,MiningGrants.body(actor),null);
    }

    private static Part stepPart(String key,CompoundTag grants) {
        var part=Part.parse(key);
        if (part==null) return null;
        return switch (TriggerRoutes.mode(grants.getCompound(key))) {
            case TriggerRoutes.DEFAULT -> part.contact() ? part : null;
            case TriggerRoutes.STEP -> part.sampled() ? part : null;
            default -> null;
        };
    }

    static boolean contact(CompoundTag grants) {
        if (grants!=null) for (String key:grants.getAllKeys()) if (stepPart(key,grants)!=null) return true;
        return false;
    }

    static void step(LivingEntity visitor,BlockPos pos,CompoundTag grants) {
        if (ItemPowerActivation.inCallback() || !(visitor.level() instanceof ServerLevel level)) return;
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=stepPart(key,grants);
            if (part==null) continue;
            var state=grants.getCompound(key);
            // An edible block serves ordinary doses per bite unless explicitly wired to stepping.
            if (part==Part.USE_STATUS && TriggerRoutes.mode(state)==TriggerRoutes.DEFAULT
                    && EffectRoutes.dose(state)!=null && BlockSkillGrafts.edible(level,pos)) continue;
            if (part.continuous() && PulseRuns.finite(state)) {
                trigger(visitor,grants,key,part,null,null,false,null,BurstOrigin.step(visitor,pos,face(state)),null);
            } else if (RecipientRoutes.mode(state)==RecipientRoutes.OTHER) {
                var normal=Vec3.atLowerCornerOf(face(state).getNormal());
                var start=Vec3.atCenterOf(pos).add(normal.scale(.501));
                var partner=first(level,visitor,start,normal);
                var rows=HeldWaves.once(HitEffects.read(state));
                if (rows!=null) HitEffects.apply(part.channel(),visitor,partner,state,rows);
            } else trigger(visitor,grants,key,part,null,null);
        }
    }

    static void rearm(ServerLevel level,BlockPos pos,CompoundTag state) {
        state.putBoolean(POWERED,level.hasNeighborSignal(pos));
    }

    static void unbind(CompoundTag state) {
        state.remove(FACE);
        state.remove(POWERED);
    }

    static void attach(ServerLevel level,BlockPos pos,Direction face,CompoundTag grants) {
        for (String key:grants.getAllKeys()) {
            var part=Part.parse(key);
            if (part==null || !part.sampled()) continue;
            var state=grants.getCompound(key);
            if (state.contains(FACE)) continue;
            state.putString(FACE,face.getName());
            rearm(level,pos,state);
        }
    }

    static void power(ServerLevel level,BlockPos pos,CompoundTag grants) {
        if (grants==null || !level.isLoaded(pos)) return;
        boolean high=level.hasNeighborSignal(pos);
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=Part.parse(key);
            if (part==null || !part.sampled()) continue;
            var state=grants.getCompound(key);
            int mode=TriggerRoutes.mode(state);
            boolean legacy=mode==TriggerRoutes.DEFAULT && part.activeUse() && !part.contact();
            if (!legacy && mode!=TriggerRoutes.RISE && mode!=TriggerRoutes.FALL) continue;
            if (high==state.getBoolean(POWERED)) continue;
            state.putBoolean(POWERED,high);
            BlockMechanicManager.BlockSeverSavedData.get(level).setDirty();
            if (high!=(legacy || mode==TriggerRoutes.RISE)) continue;
            var face=face(state);
            if (legacy && (PulseRuns.finite(state) || RecipientRoutes.mode(state)==RecipientRoutes.ORIGINAL))
                trigger(emitter(level,pos,face),grants,key,part,pos,face);
            else block(level,pos,face,part,state);
        }
        MiningGrants.clearSpent(level,pos,grants);
    }

    static void opened(ServerLevel level,BlockPos pos,CompoundTag grants) {
        if (grants==null) return;
        for (String key:List.copyOf(grants.getAllKeys())) {
            var state=grants.getCompound(key);
            if (TriggerRoutes.mode(state)!=TriggerRoutes.OPEN) continue;
            var part=Part.parse(key);
            if (part!=null && part.sampled()) block(level,pos,face(state),part,state);
        }
    }

    static Direction face(CompoundTag state) {
        var face=Direction.byName(state.getString(FACE));
        return face==null ? Direction.UP : face;
    }

    private static void block(ServerLevel level,BlockPos pos,Direction face,Part part,CompoundTag state) {
        if (ItemPowerActivation.inCallback()) return;
        var source=emitter(level,pos,face);
        if (part.continuous() && PulseRuns.finite(state)) {
            PulseRuns.start(part,source,state,pos,face,false,null,null,null,-1);
            return;
        }
        var rows=HeldWaves.once(HitEffects.read(state));
        if (rows!=null && !rows.isEmpty()) blockFrame(source,pos,face,part,state,rows);
    }

    static boolean blockFrame(LivingEntity source,BlockPos pos,Direction face,Part part,CompoundTag state,
                              net.minecraft.nbt.ListTag rows) {
        var level=(ServerLevel)source.level();
        var kind=part.channel();
        var normal=Vec3.atLowerCornerOf(face.getNormal());
        var start=Vec3.atCenterOf(pos).add(normal.scale(.501));
        int role=RecipientRoutes.mode(state);
        if (role!=RecipientRoutes.ORIGINAL) {
            // A stationary block has no living body. For a self effect
            // the first living body in front of its marked face acts.
            var front=role==RecipientRoutes.NEAREST || role==RecipientRoutes.LOOK ? null : first(level,source,start,normal);
            if (role==RecipientRoutes.SELF && front==null) return true;
            return HitEffects.pulse(kind,role==RecipientRoutes.SELF ? front : source,front,state,rows,start,null,null,-1);
        } else if (kind.media()) {
            var anchored=rows.copy();
            for (int i=0;i<anchored.size();i++) anchored.getCompound(i).remove("self");
            var hit=new net.minecraft.world.phys.BlockHitResult(start,face,pos,false);
            return HitEffects.apply(kind,source,source,state,anchored,start,null,null,hit);
        } else if (kind==Part.SPAWN) {
            return HitEffects.apply(kind,source,source,state,rows);
        } else {
            var target=first(level,source,start,normal);
            if (target==null) return true;
            // Costs and caster-only boosts need a real inventory or body.
            var actor=LandingGrants.needsTarget(kind,rows) ? source : target;
            return HitEffects.apply(kind,actor,target,state,rows);
        }
    }

    static LivingEntity first(ServerLevel level,LivingEntity source,Vec3 start,Vec3 normal) {
        var ray=new net.minecraft.world.level.ClipContext(start,start.add(normal.scale(32)),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,source);
        var end=level.clip(ray).getLocation();
        double closest=start.distanceToSqr(end);
        LivingEntity found=null;
        var area=new net.minecraft.world.phys.AABB(start,end).inflate(.01);
        for (var e:level.getEntitiesOfClass(LivingEntity.class,area,e->e!=source && e.isAlive() && !e.isSpectator() && e.isPickable())) {
            var box=e.getBoundingBox();
            var point=box.contains(start) ? start : box.clip(start,end).orElse(null);
            if (point!=null && start.distanceToSqr(point)<closest) {
                closest=start.distanceToSqr(point);
                found=e;
            }
        }
        return found;
    }

    static ArmorStand emitter(ServerLevel level,BlockPos pos,Direction face) {
        var eye=Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.7));
        var source=new ArmorStand(level,eye.x,eye.y,eye.z);
        source.moveTo(eye.x,eye.y-source.getEyeHeight(),eye.z,face.toYRot(),
                face==Direction.UP ? -90 : face==Direction.DOWN ? 90 : 0);
        source.setYHeadRot(source.getYRot());
        return source;
    }
}

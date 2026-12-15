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

    private static Part part(String key) {
        var part=Part.parse(key);
        return part!=null && part.activeUse() ? part : null;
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
                var part=part(key);
                if (part==null || LandingGrants.enabled(grants.getCompound(key))) continue;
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
            var grants=MiningGrants.on(host);
            if (grants==null || DeathMeal.canEat(host)) continue;
            for (String key:grants.getAllKeys()) {
                var part=part(key);
                if (part!=null && !LandingGrants.enabled(grants.getCompound(key))) skills.add(spec(key,grants.getCompound(key),part));
            }
        }
    }

    static boolean cast(ServerPlayer player,String spec) {
        if (!player.isAlive() || player.isSpectator()) return false;
        var grants=MiningGrants.body(player);
        if (fire(player,grants,spec)) return true;
        for (var hand:net.minecraft.world.InteractionHand.values()) {
            var host=player.getItemInHand(hand);
            grants=MiningGrants.on(host);
            if (grants!=null && !DeathMeal.canEat(host) && fire(player,grants,spec,-1,host.getItem())) {
                MiningGrants.clearSpent(host,grants);
                return true;
            }
        }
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
            var part=part(key);
            if (part==null) continue;
            var state=grants.getCompound(key);
            if (LandingGrants.enabled(state)) continue;
            if (selected!=null && !selected.equals(spec(key,state,part))) continue;
            if (part.continuous() && PulseRuns.finite(state)) {
                if (elapsed<=0) done|=trigger(actor,grants,key,part,null,null,true,host);
                continue;
            }
            if (!part.continuous() && elapsed>0) continue;
            var rows=HitEffects.read(state);
            if (part.continuous()) rows=elapsed>=0 ? HeldWaves.due(rows,elapsed) : HeldWaves.once(rows);
            if (rows!=null) done|=apply(part,actor,state,rows,true,host,grants);
        }
        return done;
    }

    // Reacquire the recipient on every aimed pulse. A missed pulse elapses
    // normally. Food and contact blocks always use the eater or visitor.
    static boolean apply(Part part,LivingEntity actor,CompoundTag state,net.minecraft.nbt.ListTag rows,boolean aimed,Item host) {
        return apply(part,actor,state,rows,aimed,host,null);
    }

    private static boolean apply(Part part,LivingEntity actor,CompoundTag state,net.minecraft.nbt.ListTag rows,
                                 boolean aimed,Item host,CompoundTag grants) {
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
        var state=grants.getCompound(key);
        if (part.continuous() && PulseRuns.tail(key)) {
            if (!PulseRuns.resume(key,actor,pos,face,aimed,host)) return false;
            grants.remove(key);
            return true;
        }
        if (part.continuous() && PulseRuns.finite(state)) return PulseRuns.start(part,actor,state,pos,face,aimed,host);
        var rows=HeldWaves.once(HitEffects.read(state));
        return rows!=null && HitEffects.apply(part.channel(),actor,actor,state,rows,null,host);
    }

    public static boolean canHold(ItemStack stack) {
        if (ItemLooks.hold(stack)) return true;
        var grants=MiningGrants.on(stack);
        if (grants==null) return false;
        for (var key:grants.getAllKeys()) {
            var part=part(key);
            if (part!=null && part.continuous() && !LandingGrants.enabled(grants.getCompound(key)) && !PulseRuns.finite(grants.getCompound(key))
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
        if (actor instanceof Player || (actor instanceof Chicken)==landing) return;
        fire(actor,MiningGrants.body(actor),null);
    }

    static boolean contact(CompoundTag grants) {
        if (grants==null) return false;
        for (String key:grants.getAllKeys()) {
            var part=part(key);
            if (part!=null && part.contact()) return true;
        }
        return false;
    }

    static void step(LivingEntity visitor,CompoundTag grants) {
        if (ItemPowerActivation.inCallback()) return;
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=part(key);
            if (part!=null && part.contact()) trigger(visitor,grants,key,part,null,null);
        }
    }

    static void attach(ServerLevel level,BlockPos pos,Direction face,CompoundTag grants) {
        for (String key:grants.getAllKeys()) {
            var part=part(key);
            if (part==null || part.contact()) continue;
            var state=grants.getCompound(key);
            if (state.contains(FACE)) continue;
            state.putString(FACE,face.getName());
            state.putBoolean(POWERED,level.hasNeighborSignal(pos));
        }
    }

    static void power(ServerLevel level,BlockPos pos,CompoundTag grants) {
        if (grants==null || !level.isLoaded(pos)) return;
        boolean high=level.hasNeighborSignal(pos);
        for (String key:List.copyOf(grants.getAllKeys())) {
            var part=part(key);
            if (part==null || part.contact()) continue;
            var state=grants.getCompound(key);
            if (high==state.getBoolean(POWERED)) continue;
            state.putBoolean(POWERED,high);
            BlockMechanicManager.BlockSeverSavedData.get(level).setDirty();
            if (!high) continue;
            var face=Direction.byName(state.getString(FACE));
            if (face==null) face=Direction.UP;
            trigger(emitter(level,pos,face),grants,key,part,pos,face);
        }
        MiningGrants.clearSpent(level,pos,grants);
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

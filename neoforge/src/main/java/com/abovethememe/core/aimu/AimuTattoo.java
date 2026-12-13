package com.abovethememe.core.aimu;

import com.abovethememe.port.*;

import com.abovethememe.core.anomaly.Loan;
import com.abovethememe.core.anomaly.SealLab;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.AimuTattooItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.AimuPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** The patch belongs to the body. Only the pain response can travel with a concept paper. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class AimuTattoo {
    private static final String WORN = "abovethememe:aimu_worn";
    private static final String NEXT = "abovethememe:aimu_next";
    private static final String BOX = "abovethememe:aimu_folded";
    public static final String BLANK = "abovethememe:aimu_blank";
    private static final UUID SPEED = UUID.fromString("4f7755d8-3a7d-41ad-bdf8-5454d8e28177");
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, AboveTheMemeMod.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> PULSE = sound("aimu_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEEL = sound("aimu_peel");
    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, name)));
    }

    // Accessed only on the logical server. Neither the cache nor its values keep a world alive.
    private static final Map<LivingEntity, Pulse> LIVE = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> HEARD = new WeakHashMap<>();

    private static final class Pulse {
        boolean physical, active, intact;
        int beats, soak, lastLine=-1;
        long end, nextBeat, nextHit, searchAt;
        float yaw;
        UUID partner;
        Vec3 anchor;
    }

    private AimuTattoo() {}

    public static ItemStack worn(LivingEntity host) {
        if (!marked(host)) return ItemStack.EMPTY;
        ItemStack item=StackData.load(host.getPersistentData().getCompound(WORN));
        return item.is(ModItems.AIMU_TATTOO.get()) ? item : ItemStack.EMPTY;
    }

    public static boolean marked(LivingEntity host) {
        var data=host.getPersistentData();
        if (!data.contains(WORN, CompoundTag.TAG_COMPOUND)) return false;
        var patch=data.getCompound(WORN);
        // Slicing and rollback can duplicate ForgeData into a new entity, sometimes with an empty stack.
        return (patch.contains("count") ? patch.getInt("count") : patch.getByte("Count"))==1 && ModItems.AIMU_TATTOO.getId().toString().equals(patch.getString("id"))
                && patch.hasUUID("Wearer") && host.getUUID().equals(patch.getUUID("Wearer"));
    }

    public static boolean blank(ItemStack item) {
        return StackData.hasTag(item) && StackData.getTag(item).getBoolean(BLANK);
    }

    private static boolean intact(LivingEntity host) {
        return !blank(worn(host));
    }

    public static void replace(LivingEntity host, ItemStack item) {
        if (!(host.level() instanceof ServerLevel)) return;
        if (item.isEmpty()) host.getPersistentData().remove(WORN);
        else if (item.is(ModItems.AIMU_TATTOO.get())) {
            var patch=StackData.serializeNBT(item.copyWithCount(1));
            patch.putUUID("Wearer",host.getUUID());
            host.getPersistentData().put(WORN,patch);
        } else return;
        refresh(host);
    }

    private static boolean reachable(ServerPlayer actor, LivingEntity target) {
        if (actor.isSpectator() || !actor.isAlive() || !target.isAlive() || target.isSpectator()
                || target.isRemoved() || actor.level()!=target.level()) return false;
        if (target==actor) return true;
        if (target.distanceToSqr(actor)>25 || !actor.hasLineOfSight(target)) return false;
        if (target instanceof Player player) return player.isShiftKeyDown();
        return !(target instanceof OwnableEntity pet) || pet.getOwnerUUID()==null
                || actor.getUUID().equals(pet.getOwnerUUID());
    }

    public static boolean wear(ServerPlayer actor, LivingEntity target, ItemStack item) {
        if (!reachable(actor,target) || marked(target) || !item.is(ModItems.AIMU_TATTOO.get())
                || item.getCount()!=1) return false;
        long now=target.level().getGameTime();
        var data=target.getPersistentData();
        data.putLong(NEXT,Math.max(now+60,Math.min(data.getLong(NEXT),now+900)));
        replace(target,item);
        if (!actor.getAbilities().instabuild) item.shrink(1);
        peel(target);
        return true;
    }

    private static void peel(LivingEntity host) {
        host.level().playSound(null,host.getX(),host.getEyeY(),host.getZ(),PEEL.get(),SoundSource.PLAYERS,.46f,1f);
    }

    public static boolean seal(ItemStack box,ItemStack item) {
        if (!(box.getItem() instanceof ContainmentBoxItem) || box.getCount()!=1 || ContainmentBoxItem.isSealed(box)
                || item.getCount()!=1 || !item.is(ModItems.AIMU_TATTOO.get())) return false;
        var tag=StackData.getOrCreateTag(box);
        tag.putString(ContainmentBoxItem.TAG_SEALED_ANOMALY,ContainmentBoxItem.SEALED_AIMU);
        tag.put(BOX,StackData.serializeNBT(item));
        item.shrink(1);
        return true;
    }

    public static void returnPatch(ServerPlayer player, ItemStack patch) {
        // Inventory.add consumes excess items in creative mode.
        if (!patch.isEmpty() && (player.getInventory().getFreeSlot()<0 || !player.getInventory().add(patch)))
            player.drop(patch,false);
    }

    public static boolean canCollect(ServerPlayer player, ItemEntity drop) {
        if (drop.hasPickUpDelay() || !player.hasLineOfSight(drop)) return false;
        // Vanilla exposes the thrower via getOwner(), but the pickup restriction is a separate UUID.
        var data=drop.saveWithoutId(new CompoundTag());
        return !data.hasUUID("Owner") || player.getUUID().equals(data.getUUID("Owner"));
    }

    public static void clearBox(ItemStack box) { StackData.removeTagKey(box, BOX); }

    public static ItemStack unpack(ItemStack box) {
        if (!ContainmentBoxItem.SEALED_AIMU.equals(ContainmentBoxItem.getSealedType(box))) return ItemStack.EMPTY;
        var item=StackData.load(StackData.getTag(box).getCompound(BOX));
        if (item.getCount()!=1 || !item.is(ModItems.AIMU_TATTOO.get())) return ItemStack.EMPTY;
        ContainmentBoxItem.clearSeal(box);
        return item;
    }

    public static boolean contain(ServerPlayer actor,LivingEntity host,ItemStack box) {
        if (!reachable(actor,host) || !seal(box,worn(host))) return false;
        replace(host,ItemStack.EMPTY);
        peel(host);
        actor.getCooldowns().addCooldown(box.getItem(),16);
        return true;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void contact(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getTarget() instanceof LivingEntity host)) return;
        var stack=e.getItemStack();
        boolean paste=stack.getItem() instanceof AimuTattooItem;
        boolean box=stack.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(stack);
        if (!paste && !box) return;
        if (e.getEntity() instanceof ServerPlayer sp) {
            if (!paste && (!marked(host) || sp.getCooldowns().isOnCooldown(stack.getItem()))) return;
            if (host instanceof Player player && !player.isShiftKeyDown()) {
                sp.displayClientMessage(Component.translatable("message.abovethememe.aimu.consent").withStyle(ChatFormatting.GRAY),true);
            } else if (paste) wear(sp,host,stack);
            else contain(sp,host,stack);
        } else if (!paste) return;
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        e.setCanceled(true);
    }

    private static void speed(LivingEntity host, int beats) {
        var attribute=host.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute==null) return;
        Port.removeModifier(attribute, SPEED);
        if (beats>0) attribute.addTransientModifier(Port.modifier(SPEED,"Aimu",
                beats*.075,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static AimuPacket snapshot(LivingEntity host, Pulse pulse, boolean impact) {
        int remaining=(int)Math.min(50,Math.max(0,pulse.end-host.level().getGameTime()));
        return new AimuPacket(host.getId(),host.getUUID(),pulse.physical,pulse.active,pulse.beats,
                impact,remaining,pulse.yaw,pulse.intact);
    }

    private static void sync(LivingEntity host,Pulse pulse,boolean impact) {
        ModNetwork.sendToTracking(host,snapshot(host,pulse,impact));
    }

    public static void refresh(LivingEntity host) {
        if (!(host.level() instanceof ServerLevel)) return;
        boolean physical=marked(host);
        boolean intact=physical && intact(host);
        boolean active=!host.isSpectator() && (intact || AimuCuts.grants(host) || Loan.pulse(host));
        Pulse pulse=LIVE.get(host);
        if (pulse==null && !physical && !active) return;
        if (pulse==null) {
            pulse=new Pulse();
            LIVE.put(host,pulse);
        } else if (pulse.physical==physical && pulse.active==active && pulse.intact==intact) return;
        if (pulse.physical!=physical) pulse.soak=0;
        if (intact && !pulse.intact) pulse.anchor=host.position();
        pulse.physical=physical;
        pulse.active=active;
        pulse.intact=intact;
        if (!intact || !active) {
            pulse.end=0;
            pulse.partner=null;
        }
        if (!active) {
            if (pulse.beats>0) speed(host,0);
            pulse.beats=0;
            if (!physical) LIVE.remove(host);
        }
        sync(host,pulse,false);
    }

    public static int beats(LivingEntity host) {
        var state=LIVE.get(host);
        return state==null?0:state.beats;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void struck(LivingDamageEvent.Pre e) {
        LivingEntity host=e.getEntity();
        if (!(host.level() instanceof ServerLevel sl) || !host.isAlive() || host.isSpectator()
                || Port.canceledDamage(e) || !(e.getNewDamage()>0) || !Float.isFinite(e.getNewDamage())) return;
        refresh(host);
        Pulse pulse=LIVE.get(host);
        long now=sl.getGameTime();
        if (pulse==null || !pulse.active || now<pulse.nextHit) return;
        pulse.nextHit=now+8;
        if (pulse.beats+SealLab.stored(sl,host)<3 && !SealLab.store(sl,host)) {
            pulse.beats++;
            pulse.nextBeat=now+80;
        }
        pulse.end=0;
        pulse.partner=null;
        speed(host,pulse.beats);
        sync(host,pulse,true);
    }

    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent e) {
        var host=e.getEntity();
        if (!(host instanceof ServerPlayer sp) || !sp.isSprinting() || sp.isPassenger() || sp.isFallFlying()
                || sp.isInWaterOrBubble() || sp.getAbilities().flying || !sp.isAlive() || sp.isSpectator()
                || beats(host)==0) return;
        refresh(host);
        var pulse=LIVE.get(host);
        if (pulse==null || pulse.beats<=0) return;
        var fwd=Vec3.directionFromRotation(0,sp.getYRot());
        double push=.18+.055*pulse.beats;
        sp.push(fwd.x*push,.055,fwd.z*push);
        sp.hurtMarked=true;
        speed(sp,--pulse.beats);
        sync(sp,pulse,false);
    }

    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) {
        if (!(e.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity host=Port.living(e);
        if (!(host.level() instanceof ServerLevel sl) || !host.isAlive()) return;
        Pulse pulse=LIVE.get(host);
        if (host.tickCount<=1 || (pulse!=null && pulse.active && !pulse.intact)
                || ((host.tickCount+host.getId())%10==0 && (pulse!=null || AimuCuts.grants(host) || Loan.pulse(host)))) {
            refresh(host);
            pulse=LIVE.get(host);
        }
        if (pulse==null) return;
        long now=sl.getGameTime();
        if (pulse.physical && host instanceof ServerPlayer sp) {
            pulse.soak=sp.isShiftKeyDown() && sp.isUnderWater() && !sp.isSpectator() ? pulse.soak+1 : 0;
            if (pulse.soak>=40) {
                ItemStack original=worn(sp);
                replace(sp,ItemStack.EMPTY);
                returnPatch(sp,original);
                peel(sp);
                return;
            }
        }
        if (!pulse.active) return;
        if (pulse.beats>0 && now>=pulse.nextBeat) {
            pulse.nextBeat=now+80;
            speed(host,--pulse.beats);
            sync(host,pulse,false);
        }
        if (pulse.intact && host instanceof ServerPlayer actor) tickPose(sl,actor,pulse,now);
    }

    // Pose and local dialogue are generated by the server. They never become signed player chat.
    private static boolean standing(ServerPlayer actor) {
        return actor.isAlive() && !actor.isSpectator() && !actor.isInvisible() && !actor.isPassenger()
                && !actor.isSleeping() && !actor.isSwimming() && !actor.isFallFlying() && actor.onGround()
                && !actor.isUsingItem() && !actor.isShiftKeyDown() && !actor.isSprinting()
                && actor.containerMenu==actor.inventoryMenu && actor.hurtTime==0
                && actor.getDeltaMovement().horizontalDistanceSqr()<.0064;
    }

    private static boolean partner(ServerPlayer actor, ServerPlayer viewer) {
        return viewer!=actor && actor.level()==viewer.level() && viewer.isAlive() && !viewer.isSpectator()
                && !viewer.isInvisible() && !viewer.isSleeping() && actor.distanceToSqr(viewer)<=64
                && actor.position().subtract(viewer.position()).horizontalDistanceSqr()>.25
                && actor.hasLineOfSight(viewer) && viewer.hasLineOfSight(actor);
    }

    private static void tickPose(ServerLevel sl, ServerPlayer actor, Pulse pulse, long now) {
        // ServerPlayer packet movement does not always appear in getDeltaMovement().
        if (pulse.anchor==null || pulse.anchor.distanceToSqr(actor.position())>.015625) {
            pulse.anchor=actor.position();
            pulse.searchAt=now+10;
            if (pulse.partner!=null) {
                pulse.partner=null;
                pulse.end=0;
                sync(actor,pulse,false);
            }
            return;
        }
        if (pulse.partner!=null) {
            if (now>=pulse.end) { pulse.partner=null; return; }
            if (standing(actor) && sl.getPlayerByUUID(pulse.partner) instanceof ServerPlayer peer
                    && partner(actor,peer)) return;
            pulse.partner=null;
            pulse.end=0;
            sync(actor,pulse,false);
            return;
        }
        if (now<pulse.searchAt || now<actor.getPersistentData().getLong(NEXT)) return;
        pulse.searchAt=now+10;
        if (!standing(actor)) return;
        ServerPlayer closest=null;
        double dist=Double.MAX_VALUE;
        for (var peer:sl.players()) {
            double d=actor.distanceToSqr(peer);
            if (d<dist && partner(actor,peer) && now>=HEARD.getOrDefault(peer,0L)) {
                closest=peer;
                dist=d;
            }
        }
        if (closest!=null) invite(actor,closest);
    }

    public static boolean invite(ServerPlayer actor, ServerPlayer target) {
        long now=actor.level().getGameTime();
        var pulse=LIVE.get(actor);
        if (pulse==null || !pulse.intact || !pulse.active || !standing(actor) || !partner(actor,target)
                || now<actor.getPersistentData().getLong(NEXT) || now<HEARD.getOrDefault(target,0L)
                || now<HEARD.getOrDefault(actor,0L)) return false;
        pulse.anchor=actor.position();
        pulse.partner=target.getUUID();
        pulse.end=now+50;
        pulse.yaw=(float)Math.toDegrees(Math.atan2(target.getX()-actor.getX(),actor.getZ()-target.getZ()));
        actor.getPersistentData().putLong(NEXT,now+600+actor.getRandom().nextInt(301));
        int id=actor.getRandom().nextInt(pulse.lastLine<0?4:3);
        if (id>=pulse.lastLine && pulse.lastLine>=0) id++;
        pulse.lastLine=id;
        var speech=Component.literal("* ").withStyle(ChatFormatting.GRAY)
                .append(actor.getDisplayName().copy().withStyle(ChatFormatting.WHITE))
                .append(Component.translatable("message.abovethememe.aimu.ask_"+id).withStyle(ChatFormatting.GOLD));
        for (var viewer:actor.serverLevel().players()) {
            if (viewer==actor || viewer==target || viewer.isSpectator() || !viewer.isAlive()
                    || viewer.distanceToSqr(actor)>144 || !viewer.hasLineOfSight(actor)
                    || now<HEARD.getOrDefault(viewer,0L)) continue;
            viewer.sendSystemMessage(speech);
            HEARD.put(viewer,now+200);
        }
        actor.sendSystemMessage(speech);
        target.sendSystemMessage(speech);
        HEARD.put(actor,now+200);
        HEARD.put(target,now+200);
        sync(actor,pulse,false);
        return true;
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity host) {
            Pulse pulse=LIVE.remove(host);
            if (pulse!=null && pulse.beats>0) speed(host,0);
            if (host instanceof ServerPlayer player) HEARD.remove(player);
        }
    }

    @SubscribeEvent public static void track(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer sp && e.getTarget() instanceof LivingEntity host) {
            refresh(host);
            var pulse=LIVE.get(host);
            if (pulse!=null) ModNetwork.sendToPlayer(sp,snapshot(host,pulse,false));
        }
    }

    private static void resend(Player player) {
        if (player instanceof ServerPlayer sp) {
            refresh(sp);
            Pulse pulse=LIVE.get(sp);
            if (pulse!=null) ModNetwork.sendToPlayer(sp,snapshot(sp,pulse,false));
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) { resend(e.getEntity()); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) { resend(e.getEntity()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { resend(e.getEntity()); }

    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        // A normal drop clears WORN. A personal keep-inventory rule can cancel drops
        // even when the global gamerule is off, so follow the surviving physical item.
        var data=e.getOriginal().getPersistentData();
        if (marked(e.getOriginal()) && e.getEntity().getUUID().equals(e.getOriginal().getUUID())) {
            e.getEntity().getPersistentData().put(WORN,data.getCompound(WORN).copy());
            e.getEntity().getPersistentData().putLong(NEXT,data.getLong(NEXT));
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void drops(LivingDropsEvent e) {
        var host=e.getEntity();
        if (!(host.level() instanceof ServerLevel sl) || !marked(host) ||
                host instanceof Player && sl.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        var patch=worn(host);
        if (!patch.isEmpty()) {
            e.getDrops().add(new ItemEntity(sl,host.getX(),host.getY(),host.getZ(),patch));
            host.getPersistentData().remove(WORN);
        }
    }
}

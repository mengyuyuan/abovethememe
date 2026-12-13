package com.abovethememe.core.anomaly;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import java.util.Collections;
import java.util.Comparator;
import java.util.Set;
import java.util.WeakHashMap;
import static com.abovethememe.item.ContainmentBoxItem.*;

@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class Reliquary {
    private static final Set<ItemFrame> FRAMES=Collections.newSetFromMap(new WeakHashMap<>());
    private Reliquary() {}

    static boolean visible(Entity observer,LivingEntity other) {
        return other.isAlive() && !other.isSpectator() && !other.isInvisible() && other!=observer
                && observer.level().clip(new ClipContext(observer.getEyePosition(),other.getEyePosition(),
                    ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,observer)).getType()==HitResult.Type.MISS;
    }

    public static LivingEntity worst(Entity observer) {
        return observer.level().getEntitiesOfClass(LivingEntity.class,observer.getBoundingBox().inflate(20),
                e->!SinScoreTracker.isExemptEntity(e) && SinScoreTracker.getSinScore(e)>0 && visible(observer,e))
                .stream().max(Comparator.comparingDouble(SinScoreTracker::getSinScore)).orElse(null);
    }

    public static boolean inspect(ServerPlayer player,ItemStack box) {
        String seal=getSealedType(box);
        if (seal.equals(SEALED_DAYUN) || seal.isEmpty()) return false;
        if (player.getCooldowns().isOnCooldown(box.getItem())) return true;
        player.getCooldowns().addCooldown(box.getItem(),30);
        ServerLevel sl=player.serverLevel();
        if (seal.equals(SEALED_IMPOSTOR)) {
            com.abovethememe.core.impostor.Counterfeit.play(player);
            return true;
        }
        LivingEntity target=seal.equals(SEALED_KINDNESS)?worst(player)
                :sl.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(20),
                    e->e.isAlive() && !e.isSpectator() && !e.isInvisible() && reacts(seal,e)).stream()
                    .min(Comparator.comparingDouble(e->e.distanceToSqr(player))).orElse(null);
        if (target==null) {
            player.displayClientMessage(Component.literal("盒中一片寂静。"),true);
        } else {
            if (seal.equals(SEALED_AIMU)) sl.playSound(null,target.blockPosition(),
                    com.abovethememe.core.aimu.AimuTattoo.PULSE.get(),SoundSource.PLAYERS,.85f,1f);
            if (seal.equals(SEALED_MADUBIAO)) sl.playSound(null,target.blockPosition(),SoundEvents.HORSE_STEP,
                    SoundSource.PLAYERS,1.25f,.68f);
            if (seal.equals(SEALED_BITTER_POTATO)) sl.playSound(null,target.blockPosition(),SoundEvents.WARDEN_HEARTBEAT,
                    SoundSource.PLAYERS,.7f,1.25f);
            point(player,target);
        }
        return true;
    }

    private static void point(ServerPlayer p,LivingEntity target) {
        var start=p.getEyePosition().add(0,-.22,0);
        var dir=target.getBoundingBox().getCenter().subtract(start).normalize();
        for(int i=1;i<=10;i++) {
            var at=start.add(dir.scale(.32*i));
            p.serverLevel().sendParticles(p,ParticleTypes.WAX_ON,false,at.x,at.y,at.z,1,.02,.02,.02,.01);
        }
    }

    static boolean reacts(String seal,LivingEntity e) {
        return switch (seal) {
            case SEALED_KINDNESS -> !SinScoreTracker.isExemptEntity(e) && SinScoreTracker.getSinScore(e)>0;
            case SEALED_AIMU -> com.abovethememe.core.aimu.AimuTattoo.marked(e)
                    || com.abovethememe.core.aimu.AimuTattoo.beats(e)>0;
            case SEALED_MADUBIAO -> e.isVehicle() || e.isPassenger()
                    || MadubiaoCapabilityProvider.get(e).map(c->c.hasBadge() || c.isFullyTransformed()).orElse(false);
            case SEALED_BITTER_POTATO -> BitterMelancholyCapabilityProvider.get(e).map(c->c.isAfflicted() || c.isFullyTransformed()).orElse(false);
            case SEALED_DAYUN -> Flat2dCapabilityProvider.get(e).map(c->c.is2d()).orElse(false);
            case SEALED_IMPOSTOR -> e instanceof ImpostorEntity || com.abovethememe.capability.mimicry.MimicryCapabilityProvider
                    .get(e).map(c->c.isShell() || c.getProgress()>0).orElse(false);
            default -> false;
        };
    }

    @SubscribeEvent public static void toss(net.neoforged.neoforge.event.entity.item.ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) SealLab.thrown(event.getEntity(),player);
    }

    @SubscribeEvent public static void select(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND
                || !(event.getTarget() instanceof ItemFrame frame) || !SealLab.gesture(event.getEntity(),frame)) return;
        if (event.getEntity() instanceof ServerPlayer player) SealLab.interact(player,frame);
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    @SubscribeEvent public static void frame(EntityJoinLevelEvent e) {
        if (e.getLevel() instanceof ServerLevel && e.getEntity() instanceof ItemFrame frame) FRAMES.add(frame);
    }

    public static void update(ItemFrame frame) {
        var stack=frame.getItem();
        if (!(stack.getItem() instanceof ContainmentBoxItem) || !isSealed(stack)) return;
        String seal=getSealedType(stack);
        int strength=Loan.lent(stack)?SealLab.signal(frame):0;
        if (!Loan.lent(stack)) for (var e:frame.level().getEntitiesOfClass(LivingEntity.class,frame.getBoundingBox().inflate(14),
                e->e.isAlive() && !e.isSpectator() && !e.isInvisible() && reacts(seal,e))) {
            strength=Math.max(strength,7-(int)(frame.distanceTo(e)*.5));
        }
        // Rotation updates the comparator on the supporting block. 1 means a quiet sealed box.
        if (frame.getRotation()!=strength) frame.setRotation(strength);
    }

    @SubscribeEvent public static void monitor(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        SealLab.tick(event.getServer());
        var it=FRAMES.iterator();
        while(it.hasNext()) {
            ItemFrame frame=it.next();
            if (frame.isRemoved() || frame.getServer()!=event.getServer()) { it.remove(); continue; }
            if (Loan.lent(frame.getItem()) || (event.getServer().getTickCount()+frame.getId())%20==0) update(frame);
        }
    }

    @SubscribeEvent public static void held(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.tickCount%20!=0) return;
        var inventory=sp.getInventory();
        for (int i=0;i<inventory.getContainerSize();i++) {
            if (Loan.prune(sp.serverLevel(),inventory.getItem(i))) inventory.setChanged();
        }
        if (!Loan.active(sp.serverLevel(),sp.getMainHandItem(),Loan.Power.JUDGE) || !ConceptSight.canSee(sp)) return;
        var target=worst(sp);
        if (target!=null) point(sp,target);
    }

    @SubscribeEvent public static void flat(PlayerInteractEvent.RightClickBlock event) {
        var item=event.getItemStack();
        if (!event.getEntity().isShiftKeyDown()) return;
        boolean empty=item.isEmpty() && event.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND
                && event.getEntity().getOffhandItem().isEmpty();
        if (!Loan.has(item,Loan.Power.FLAT) && !(empty && event.getEntity() instanceof ServerPlayer player
                && Loan.body(player.serverLevel(),player,Loan.Power.FLAT))) return;
        if (event.getEntity() instanceof ServerPlayer sp) {
            if (!empty && !Loan.active(sp.serverLevel(),item,Loan.Power.FLAT)) return;
            if (!sp.isSpectator() && !sp.getCooldowns().isOnCooldown(ModItems.CONTAINMENT_BOX.get())) {
                DayunManager.toggle2dByBox(sp.serverLevel(),sp);
                sp.getCooldowns().addCooldown(ModItems.CONTAINMENT_BOX.get(),60);
            }
        }
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    /** Independent appearance, motion and recovery channels may inhabit the same stack. */
    public static void drift(ItemEntity drop,ServerLevel sl) {
        ItemStack stack=drop.getItem();
        if (!StackData.hasTag(stack) || drop.tickCount%5!=0 || drop.isRemoved()) return;
        var extra=drop.getPersistentData();
        if (drop.tickCount%20==0) {
            boolean relevant=StackData.getTag(stack).contains(Loan.THIN) || StackData.getTag(stack).contains(Loan.LOOK);
            for (var power:Loan.ALL) if (Loan.has(stack,power)) { relevant=true; break; }
            if (!relevant) return;
            ItemStack next=stack.copy();
            boolean changed=Loan.prune(sl,next);
            boolean flat=Loan.active(sl,next,Loan.Power.FLAT);
            if (flat!=StackData.getTag(stack).getBoolean(Loan.THIN)) {
                if (flat) StackData.getOrCreateTag(next).putBoolean(Loan.THIN,true);
                else StackData.removeTagKey(next, Loan.THIN);
                changed=true;
            }
            int model=0;
            if (Loan.active(sl,next,Loan.Power.COPY)) {
                var owner=sl.getEntitiesOfClass(LivingEntity.class,drop.getBoundingBox().inflate(6),
                    e->!e.getMainHandItem().isEmpty() && visible(drop,e)).stream()
                    .min(Comparator.comparingDouble(e->e.distanceToSqr(drop))).orElse(null);
                if (Loan.active(sl,next,Loan.Power.JUDGE)) owner=SealLab.face(sl,drop,owner);
                if (owner!=null) model=net.minecraft.world.item.Item.getId(owner.getMainHandItem().getItem());
            }
            if (model!=StackData.getTag(stack).getInt(Loan.LOOK)) {
                if (model>0) StackData.getOrCreateTag(next).putInt(Loan.LOOK,model);
                else StackData.removeTagKey(next, Loan.LOOK);
                changed=true;
            }
            if (changed) drop.setItem(next);
            stack=next;
        }
        boolean riding=Loan.active(sl,stack,Loan.Power.RIDE);
        boolean hunting=Loan.active(sl,stack,Loan.Power.JUDGE);
        if (!riding && !hunting) return;
        final String tag="abovethememe:follow";
        LivingEntity target=extra.hasUUID(tag) && sl.getEntity(extra.getUUID(tag)) instanceof LivingEntity le ? le:null;
        boolean mirror=hunting && Loan.active(sl,stack,Loan.Power.COPY) && SealLab.mirrored(sl,drop);
        if (mirror || target==null || !target.isAlive() || target.distanceToSqr(drop)>400 || !visible(drop,target)
                || drop.tickCount%60==0) {
            var last=target;
            target=hunting?worst(drop):null;
            if (riding && (target==null || (last==target && !mirror))) {
                var candidate=sl.getEntitiesOfClass(LivingEntity.class,drop.getBoundingBox().inflate(9),
                        e->e!=last && visible(drop,e)).stream()
                        .min(Comparator.comparingDouble(e->e.distanceToSqr(drop)-(e.isPassenger()?100:0))).orElse(null);
                if (candidate!=null) target=candidate;
            }
            if (target==null) { extra.remove(tag); return; }
            extra.putUUID(tag,target.getUUID());
        }
        Vec3 delta=target.position().subtract(drop.position());
        if (delta.lengthSqr()>.5) {
            boolean flat=Loan.active(sl,stack,Loan.Power.FLAT);
            Vec3 step=delta.normalize().scale(flat?.48:.27);
            drop.setDeltaMovement(step.x,flat ? Math.min(drop.getDeltaMovement().y,0) : Math.min(.25,.12+step.y),step.z);
            drop.hurtMarked=true;
        }
    }
}

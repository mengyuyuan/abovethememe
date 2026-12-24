package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.*;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncFlat2dPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import java.util.*;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;

/** A rider remains a live server player. Never serialize a player into an
 * item, add NBT to a stack, clone inventory contents or force-load an owner. */
public final class SurfaceCarrier {
    private SurfaceCarrier() {}
    public static final int ARMOUR=1, DROP=2, PACK=3, FALLING=4, PISTON=5;
    private record Ride(UUID host,ItemStack stack) {}
    private record Pickup(UUID player,Item item,int[] counts) {}
    private static final Map<ServerPlayer,Ride> RIDES=new WeakHashMap<>();
    private static final Map<ItemEntity,Pickup> PICKUPS=new WeakHashMap<>();

    private static boolean chest(LivingEntity target) {
        return !target.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
    }

    public static void touch(ServerPlayer rider,IFlat2dCapability cap,int id) {
        if (cap.inSection() || cap.ridingSurface() || rider.isPassenger() || rider.isSpectator()) return;
        if (id<0) {
            if (cap.getSurfaceMode()==SURFACE_CLING) press(rider);
            return;
        }
        var level=rider.serverLevel();
        var host=level.getEntity(id);
        if (host==null || host==rider || !host.isAlive() || host.isSpectator() || host.isInvisibleTo(rider)) return;
        boolean near=host.getBoundingBox().distanceToSqr(rider.getEyePosition())<=4.5*4.5 && rider.hasLineOfSight(host);
        if (!near) {
            var space=SurfaceSpace.of(rider);
            if (space==null || !space.visible(rider,host) || space.onto(host.getBoundingBox()).distanceToSqr(space.origin())>4.5*4.5)
                return;
        }
        if (host instanceof LivingEntity living && chest(living)) {
            var other=Flat2dCapabilityProvider.existing(living);
            if (other!=null && other.ridingSurface()) return;
            bind(rider,cap,ARMOUR,host,living.getItemBySlot(EquipmentSlot.CHEST));
        } else if (host instanceof ItemEntity item && !item.getItem().isEmpty())
            bind(rider,cap,DROP,item,ItemStack.EMPTY);
    }

    private static void bind(ServerPlayer rider,IFlat2dCapability cap,int kind,Entity host,ItemStack stack) {
        var level=rider.serverLevel();
        if (VoidPrisonManager.shouldBlockDirectTeleport(rider,host.getX(),host.getY(),host.getZ(),level.dimension())
                || !level.getWorldBorder().isWithinBounds(host.blockPosition())) return;
        SurfaceMotion.grip(rider,cap,0,0);
        cap.setSurfaceMode(STANDING_PAPER);
        cap.setFreeRoam(false);
        cap.setCarrier(kind,host.getId());
        cap.setAttachedBlockPos(host.blockPosition());
        Flat2dPhysicsHandler.clearManagedNoGravity(rider);
        Flat2dPhysicsHandler.setManagedNoGravity(rider,true);
        RIDES.put(rider,new Ride(host.getUUID(),stack));
        rider.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(rider);
        tick(rider,cap);
    }

    /** Only a successful vanilla pickup can transfer the rider, even when
     * the collected stack merged into one already present in the hotbar. */
    public static boolean beforePickup(ItemEntity drop,Player player) {
        if (!(player instanceof ServerPlayer p) || RIDES.isEmpty()) return false;
        if (drop.getItem().isEmpty() || RIDES.values().stream().noneMatch(r->r.host.equals(drop.getUUID()))) return false;
        // The rider cannot collect its own vehicle. Unrelated pickups still
        // use the ordinary inventory path even while somebody is carried.
        var cap=Flat2dCapabilityProvider.existing(p);
        if (cap!=null && cap.ridingSurface()) return true;
        var inv=p.getInventory();
        var type=drop.getItem().getItem();
        int[] before=new int[inv.getContainerSize()];
        for (int i=0;i<before.length;i++) if (inv.getItem(i).is(type)) before[i]=inv.getItem(i).getCount();
        PICKUPS.put(drop,new Pickup(p.getUUID(),type,before));
        return false;
    }

    public static void afterPickup(ItemEntity drop,Player player) {
        if (!(player instanceof ServerPlayer p) || PICKUPS.isEmpty()) return;
        var before=PICKUPS.remove(drop);
        if (before==null || !before.player.equals(p.getUUID())) return;
        var inv=p.getInventory();
        for (int i=0;i<Math.min(before.counts.length,inv.getContainerSize());i++) {
            var stack=inv.getItem(i);
            if (!stack.is(before.item) || stack.getCount()<=before.counts[i]) continue;
            for (var rider:List.copyOf(RIDES.keySet())) {
                var ride=RIDES.get(rider);
                if (ride==null || !ride.host.equals(drop.getUUID()) || rider.level()!=p.level()
                        || !rider.isAlive() || rider==p) continue;
                var c=Flat2dCapabilityProvider.existing(rider);
                if (c!=null && c.carrierKind()==DROP) bind(rider,c,PACK,p,stack);
            }
            break;
        }
    }

    private static boolean held(Player owner,ItemStack stack) {
        if (stack==null || stack.isEmpty()) return false;
        var inv=owner.getInventory();
        for (int i=0;i<inv.getContainerSize();i++) if (inv.getItem(i)==stack) return true;
        return owner.containerMenu.getCarried()==stack;
    }

    static void tick(ServerPlayer p,IFlat2dCapability cap) {
        if (cap.carrierKind()==FALLING || cap.carrierKind()==PISTON) {
            MovingSupport.advance(p,cap);
            return;
        }
        Ride ride=RIDES.get(p);
        Entity host=ride==null?null:p.serverLevel().getEntity(ride.host);
        if (host==null || !host.isAlive() || host.isSpectator() || !p.isAlive() || p.isSpectator()
                || host.getId()!=cap.carrierId() || host.level()!=p.level()
                || cap.carrierKind()==ARMOUR && (!(host instanceof LivingEntity living)
                        || !chest(living) || living.getItemBySlot(EquipmentSlot.CHEST)!=ride.stack)
                || cap.carrierKind()==PACK && (!(host instanceof Player owner) || !held(owner,ride.stack))
                || cap.carrierKind()==DROP && (!(host instanceof ItemEntity item) || item.getItem().isEmpty())) {
            leave(p,cap,false);
            return;
        }
        Vec3 at=host.position();
        if (host instanceof LivingEntity living) {
            Vec3 back=Vec3.directionFromRotation(0,living.yBodyRot).scale(-(.17+living.getBbWidth()*.5));
            at=at.add(back).add(0,living.getBbHeight()*.61,0);
        } else at=at.add(0,.14,0);
        if (!move(p,cap,at)) leave(p,cap,false);
    }

    static boolean move(ServerPlayer rider,IFlat2dCapability cap,Vec3 at) {
        var level=rider.serverLevel();
        if (!level.isLoaded(BlockPos.containing(at)) || !level.getWorldBorder().isWithinBounds(BlockPos.containing(at))
                || VoidPrisonManager.shouldBlockDirectTeleport(rider,at.x,at.y,at.z,level.dimension())) return false;
        boolean moved=at.distanceToSqr(rider.position())>1e-9;
        cap.setAttachedBlockPos(BlockPos.containing(at));
        rider.setPos(at);
        rider.setDeltaMovement(Vec3.ZERO);
        rider.fallDistance=0;
        if ((moved || rider.tickCount%10==0) && rider.connection!=null)
            ModNetwork.sendToTracking(rider,SyncFlat2dPacket.motion(rider,cap));
        return true;
    }

    public static void leave(ServerPlayer p,IFlat2dCapability cap,boolean free) {
        Vec3 exit=free?SurfaceExit.find(p,cap):null;
        if (free && exit==null) return;
        RIDES.remove(p);
        MovingSupport.forget(p);
        cap.setCarrier(0,-1);
        cap.setSurfaceMode(STANDING_PAPER);
        cap.setFreeRoam(free);
        Flat2dPhysicsHandler.clearManagedNoGravity(p);
        if (exit!=null) p.setPos(exit);
        p.refreshDimensions();
        p.fallDistance=0;
        p.setDeltaMovement(Vec3.ZERO);
        if (!p.isAlive() || p.isRemoved()) return;
        var level=p.serverLevel();
        Vec3 at=p.position();
        // Never unfold inside the solid wall behind a moving host.
        if (!level.noCollision(p,p.getBoundingBox())) {
            outer:for (double y:new double[]{0,.5,1,-.5,-1}) {
                for (var d:Direction.values()) {
                    Vec3 step=SurfaceGrid.normal(d).scale(.68).add(0,y,0);
                    Vec3 pos=at.add(step);
                    if (!level.isLoaded(BlockPos.containing(pos)) || !level.getWorldBorder().isWithinBounds(BlockPos.containing(pos))
                            || !level.noCollision(p,p.getBoundingBox().move(step))
                            || VoidPrisonManager.shouldBlockDirectTeleport(p,pos.x,pos.y,pos.z,level.dimension())) continue;
                    p.setPos(pos);
                    break outer;
                }
            }
        }
        Flat2dCapabilityEvents.syncToClient(p);
        if (p.connection!=null) p.teleportTo(p.getX(),p.getY(),p.getZ());
    }

    /** Folded hands can press switches on two different walls with a single
     * gesture. A block is addressed once even if several limbs overlap it. */
    private static void press(ServerPlayer p) {
        if (!p.getMainHandItem().isEmpty()) return;
        var body=PlaneBody.of(p);
        if (body==null) return;
        var level=p.serverLevel();
        var visited=new HashSet<BlockPos>();
        for (var patch:body.patches()) {
            var tile=patch.tile();
            for (var block:List.of(tile.block(),tile.block().relative(tile.face()))) {
                if (!visited.add(block) || !level.isLoaded(block) || !level.mayInteract(p,block)) continue;
                var state=level.getBlockState(block);
                var device=state.getBlock();
                if (!(device instanceof ButtonBlock || device instanceof LeverBlock || device instanceof NoteBlock
                        || device instanceof TrapDoorBlock || device instanceof FenceGateBlock || device instanceof DoorBlock)) continue;
                if (device instanceof DoorBlock && state.getValue(DoorBlock.HALF)
                        ==net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER
                        && !visited.add(block.below())) continue;
                var hit=new BlockHitResult(Vec3.atCenterOf(block),tile.face(),block,false);
                if (p.gameMode.useItemOn(p,level,ItemStack.EMPTY,InteractionHand.MAIN_HAND,hit).consumesAction())
                    p.swing(InteractionHand.MAIN_HAND);
            }
        }
    }
}

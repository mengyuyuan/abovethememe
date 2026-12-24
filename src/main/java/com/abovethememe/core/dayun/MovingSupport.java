package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.UUID;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;
import static com.abovethememe.core.dayun.SurfaceGrid.*;

/** Carry one contact across a real block move. Do not search for the nearest
 * matching block after removal: that could jump to an unrelated sand column. */
final class MovingSupport {
    private MovingSupport() {}
    private record Rest(BlockPos pos,BlockState state,Direction face,FoldMap.Pose pose) {}
    private record Motion(Rest rest,BlockPos destination,UUID falling,Vec3 last) {}
    private static final Map<ServerPlayer,Rest> REST=new WeakHashMap<>();
    private static final Map<ServerPlayer,Motion> MOTION=new WeakHashMap<>();

    static void forget(ServerPlayer p) {
        REST.remove(p);
        MOTION.remove(p);
    }

    private static Rest save(ServerPlayer p,IFlat2dCapability cap) {
        BlockPos pos=cap.getAttachedBlockPos();
        return new Rest(pos,p.level().getBlockState(pos),cap.getAttachedFace(),SurfaceMotion.pose(p,cap));
    }

    static void remember(ServerPlayer p,IFlat2dCapability cap) {
        if (!cap.inSection() && cap.getSurfaceMode()==SURFACE_CLING) REST.put(p,save(p,cap));
    }

    static boolean track(ServerPlayer p,IFlat2dCapability cap) {
        var level=p.serverLevel();
        var here=cap.getAttachedBlockPos();
        if (cap.getSurfaceMode()!=SURFACE_CLING || p.isPassenger() || p.isSpectator()
                || here.distToCenterSqr(p.position())>9 || !level.isLoaded(here)) {
            forget(p);
            return false;
        }
        var last=REST.get(p);
        var state=level.getBlockState(here);
        if (last==null || !last.pos.equals(here) || last.face!=cap.getAttachedFace()) {
            remember(p,cap);
            return false;
        }
        if (state==last.state) return false;
        if (state.getBlock()==last.state.getBlock()) {
            Rotation turn=rotation(last.state,state);
            // Lamps and redstone updates can change state every tick without
            // changing the support. Keep the current walk and its input.
            if (turn==Rotation.NONE && last.state.getCollisionShape(level,here)==state.getCollisionShape(level,here))
                remember(p,cap);
            else reattach(p,cap,last,here,turn);
            return false;
        }
        for (var d:Direction.values()) {
            var end=here.relative(d);
            if (!level.isLoaded(end)) continue;
            if (level.getBlockEntity(end) instanceof PistonMovingBlockEntity mover
                    && !mover.isSourcePiston() && mover.getMovementDirection()==d
                    && mover.getMovedState().getBlock()==last.state.getBlock()) {
                begin(p,cap,new Motion(last,end,null,Vec3.atCenterOf(here)),-1);
                return true;
            }
        }
        for (var falling:level.getEntitiesOfClass(FallingBlockEntity.class,new AABB(here).inflate(.35))) {
            if (falling.getBlockState().getBlock()!=last.state.getBlock() || !falling.getStartPos().equals(here)) continue;
            begin(p,cap,new Motion(last,null,falling.getUUID(),falling.position().add(0,.5,0)),falling.getId());
            return true;
        }
        forget(p);
        return false;
    }

    private static void begin(ServerPlayer p,IFlat2dCapability cap,Motion move,int id) {
        MOTION.put(p,move);
        SurfaceMotion.grip(p,cap,0,0);
        cap.setSurfaceMode(STANDING_PAPER);
        cap.setCarrier(id==-1?SurfaceCarrier.PISTON:SurfaceCarrier.FALLING,id);
        Flat2dPhysicsHandler.setManagedNoGravity(p,true);
        p.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(p);
    }

    static void advance(ServerPlayer p,IFlat2dCapability cap) {
        var move=MOTION.get(p);
        if (move==null || !p.isAlive() || p.isSpectator()) {
            SurfaceCarrier.leave(p,cap,false);
            return;
        }
        var level=p.serverLevel();
        var old=move.rest;
        Vec3 center=null;
        BlockPos end=move.destination;
        if (end!=null && level.isLoaded(end) && level.getBlockEntity(end) instanceof PistonMovingBlockEntity mover
                && !mover.isSourcePiston() && mover.getMovedState().getBlock()==old.state.getBlock()) {
            center=Vec3.atCenterOf(old.pos).lerp(Vec3.atCenterOf(end),mover.getProgress(1));
        } else if (move.falling!=null && level.getEntity(move.falling) instanceof FallingBlockEntity e && e.isAlive()) {
            center=e.position().add(0,.5,0);
            MOTION.put(p,new Motion(old,null,move.falling,center));
        }
        if (center!=null) {
            Vec3 contact=old.pose.point(old.pos,old.face).world().subtract(Vec3.atCenterOf(old.pos));
            if (!SurfaceCarrier.move(p,cap,center.add(contact).add(normal(old.face).scale(.018))))
                SurfaceCarrier.leave(p,cap,false);
            return;
        }
        if (end==null) {
            // A fast final tick can cover several Y levels. Follow only the
            // same falling column to its first landing, never a nearby pile.
            var at=BlockPos.containing(move.last);
            for (int i=0;i<=4;i++) {
                var pos=at.below(i);
                if (!level.isLoaded(pos)) break;
                var state=level.getBlockState(pos);
                if (state.getBlock()==old.state.getBlock()) { end=pos; break; }
                if (!state.getCollisionShape(level,pos).isEmpty()) break;
            }
        }
        if (end!=null && level.isLoaded(end) && level.getBlockState(end).getBlock()==old.state.getBlock()
                && reattach(p,cap,old,end,Rotation.NONE)) MOTION.remove(p);
        else SurfaceCarrier.leave(p,cap,false);
    }

    private static Rotation rotation(BlockState old,BlockState state) {
        if (state.getBlock() instanceof DoorBlock && old.getValue(DoorBlock.OPEN)!=state.getValue(DoorBlock.OPEN)) {
            boolean cw=state.getValue(DoorBlock.OPEN)!=(state.getValue(DoorBlock.HINGE)==DoorHingeSide.RIGHT);
            return cw?Rotation.CLOCKWISE_90:Rotation.COUNTERCLOCKWISE_90;
        }
        for (var r:Rotation.values()) if (old.rotate(r)==state) return r;
        return Rotation.NONE;
    }

    static Vec3 rotate(Vec3 p,Rotation r) {
        return switch (r) {
            case CLOCKWISE_90 -> new Vec3(-p.z,p.y,p.x);
            case COUNTERCLOCKWISE_90 -> new Vec3(p.z,p.y,-p.x);
            case CLOCKWISE_180 -> new Vec3(-p.x,p.y,-p.z);
            default -> p;
        };
    }

    private static boolean reattach(ServerPlayer p,IFlat2dCapability cap,Rest old,BlockPos end,Rotation r) {
        var level=p.serverLevel();
        if (!Flat2dSurfaceMatrix.isAttachableSurface(level,end)) return false;
        Vec3 local=old.pose.point(old.pos,old.face).world().subtract(Vec3.atCenterOf(old.pos));
        Direction face=r.rotate(old.face);
        Vec3 head=rotate(old.pose.head(old.face),r);
        var at=SurfaceGeometry.of(level,null).snap(end,face,Vec3.atCenterOf(end).add(rotate(local,r)));
        var feet=SurfaceMotion.feet(level,p,at);
        if (!level.getWorldBorder().isWithinBounds(end) ||
                VoidPrisonManager.shouldBlockDirectTeleport(p,feet.x,feet.y,feet.z,level.dimension())) return false;
        cap.setCarrier(0,-1);
        cap.setSurfaceMode(SURFACE_CLING);
        cap.setAttachedBlockPos(end);
        cap.setAttachedFace(face);
        cap.setFold(FoldMap.Pose.at(at,head).around(old.pose.around()));
        Flat2dPhysicsHandler.setManagedNoGravity(p,face!=Direction.UP);
        p.refreshDimensions();
        SurfaceMotion.place(p,at,feet);
        p.fallDistance=0;
        p.setDeltaMovement(Vec3.ZERO);
        remember(p,cap);
        Flat2dCapabilityEvents.syncToClient(p);
        if (p.connection!=null) p.teleportTo(feet.x,feet.y,feet.z);
        return true;
    }
}

package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.network.Flat2dInputPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncFlat2dPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.Map;
import java.util.WeakHashMap;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;

/** A vertical cut through the actual world. Two coordinates, normal collision shapes,
 * no simulated copy of the inventory, blocks, entities, or their updates. */
public final class SectionPlay {
    private SectionPlay() {}
    private static final Map<ServerPlayer,Motion> MOVING=new WeakHashMap<>();
    private static final class Motion {
        double vx,vy;
        float walk,climb;
        long last=Long.MIN_VALUE;
        int jump;
        boolean grounded;
    }

    public static Vec3 right(Direction face) {
        return new Vec3(0,1,0).cross(SurfaceGrid.normal(face));
    }

    public static AABB bounds(Vec3 p,Direction normal) {
        double x=normal.getStepX()==0?.30:1e-5, z=normal.getStepZ()==0?.30:1e-5;
        return new AABB(p.x-x,p.y,p.z-z,p.x+x,p.y+1.8,p.z+z);
    }

    private static void enter(ServerPlayer p,IFlat2dCapability cap) {
        Direction face=cap.getSurfaceMode()==SURFACE_CLING && cap.getAttachedFace().getAxis().isHorizontal()
                ?cap.getAttachedFace():p.getDirection().getOpposite();
        Vec3 pos=p.position();
        // The stand-up section must start on the same side of the surface.
        // Never move the player to the opposite side of a solid to make room.
        if (cap.getSurfaceMode()==SURFACE_CLING && cap.getAttachedFace()==Direction.DOWN)
            pos=new Vec3(pos.x,cap.getAttachedBlockPos().getY()-1.81,pos.z);
        ServerLevel level=p.serverLevel();
        if (level.getBlockCollisions(p,bounds(pos,face)).iterator().hasNext()) return;
        if (VoidPrisonManager.shouldBlockDirectTeleport(p,pos.x,pos.y,pos.z,level.dimension())) return;
        var m=new Motion();
        m.grounded=p.onGround();
        MOVING.put(p,m);
        cap.setSurfaceMode(SURFACE_CLING);
        cap.setAttachedFace(face);
        cap.setFold(new FoldMap.Pose(0,0,0,true));
        cap.setAttachedBlockPos(BlockPos.containing(pos.add(0,.88,0)));
        if (p.getAbilities().flying) {
            p.getAbilities().flying=false;
            p.onUpdateAbilities();
        }
        Flat2dPhysicsHandler.setManagedNoGravity(p,true);
        p.refreshDimensions();
        p.setPos(pos);
        p.setDeltaMovement(Vec3.ZERO);
        sync(p,cap,true);
    }

    private static void leave(ServerPlayer p,IFlat2dCapability cap) {
        MOVING.remove(p);
        var level=p.serverLevel();
        Direction behind=cap.getAttachedFace().getOpposite();
        Vec3 waist=p.position().add(0,.88,0);
        // Return to an actual touching surface, or remain two dimensional in free fall.
        for (Direction out:new Direction[]{behind,Direction.DOWN,Direction.UP,
                behind.getClockWise(),behind.getCounterClockWise(),behind.getOpposite()}) {
            Vec3 probe=waist.add(SurfaceGrid.normal(out).scale(out==Direction.UP?.96:out==Direction.DOWN?.94:.53));
            BlockPos b=BlockPos.containing(probe);
            if (!Flat2dSurfaceMatrix.isAttachableSurface(level,b)) continue;
            Direction face=out.getOpposite();
            var contact=SurfaceGrid.Point.project(b,face,waist);
            var pos=SurfaceMotion.feet(level,p,contact);
            if (VoidPrisonManager.shouldBlockDirectTeleport(p,pos.x,pos.y,pos.z,level.dimension())) continue;
            cap.setAttachedFace(face);
            cap.setAttachedBlockPos(b);
            cap.setFold(FoldMap.Pose.at(contact,FoldMap.vertical(face)));
            Flat2dPhysicsHandler.setManagedNoGravity(p,face!=Direction.UP);
            p.refreshDimensions();
            SurfaceMotion.place(p,contact,pos);
            p.setOnGround(face==Direction.UP);
            p.setDeltaMovement(Vec3.ZERO);
            sync(p,cap,true);
            return;
        }
        cap.setSurfaceMode(STANDING_PAPER);
        Flat2dPhysicsHandler.setManagedNoGravity(p,false);
        p.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(p);
    }

    /** Leave a sheet on the same side of the block. Flight and flotation use
     * the existing standing-paper physics. Re-enable attachment in midair
     * without snapping to a distant floor or breaking an ongoing glide. */
    private static void toggleRoam(ServerPlayer p,IFlat2dCapability cap) {
        if (cap.getSurfaceMode()==STANDING_PAPER) {
            cap.setFreeRoam(!cap.isFreeRoam());
        } else if (cap.getSurfaceMode()==SURFACE_CLING) {
            var level=p.serverLevel();
            Vec3 feet=p.position();
            if (!cap.inSection() && cap.getAttachedFace()==Direction.DOWN)
                feet=new Vec3(feet.x,cap.getAttachedBlockPos().getY()-1.81,feet.z);
            // Standing paper has a .27 wide body and a full-height silhouette.
            var box=new AABB(feet.x-.135,feet.y,feet.z-.135,feet.x+.135,feet.y+1.8,feet.z+.135);
            if (level.getBlockCollisions(p,box).iterator().hasNext()
                    || !level.getWorldBorder().isWithinBounds(box)
                    || VoidPrisonManager.shouldBlockDirectTeleport(p,feet.x,feet.y,feet.z,level.dimension())) {
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("hint.abovethememe.flat_no_room"),true);
                return;
            }
            MOVING.remove(p);
            SurfaceMotion.grip(p,cap,0,0);
            Flat2dPhysicsHandler.clearManagedNoGravity(p);
            cap.setSurfaceMode(STANDING_PAPER);
            cap.setFreeRoam(true);
            cap.setAttachedFace(Direction.UP);
            cap.setAttachedBlockPos(BlockPos.containing(feet));
            p.setPos(feet);
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance=0;
            p.refreshDimensions();
            if (p.connection!=null) p.teleportTo(feet.x,feet.y,feet.z);
        } else return;
        Flat2dCapabilityEvents.syncToClient(p);
    }

    /** Input is intent only. Packet rate cannot accelerate gravity or grant extra jumps. */
    static boolean input(ServerPlayer p,IFlat2dCapability cap,Flat2dInputPacket packet) {
        if (packet.action()==Flat2dInputPacket.Action.TOGGLE_FREE_ROAM) {
            toggleRoam(p,cap);
            return true;
        }
        if (packet.action()==Flat2dInputPacket.Action.TOGGLE_SECTION) {
            if (cap.inSection()) leave(p,cap); else enter(p,cap);
            return true;
        }
        if (!cap.inSection()) return packet.action()==Flat2dInputPacket.Action.SECTION_MOVE;
        if (packet.action()==Flat2dInputPacket.Action.SECTION_MOVE) {
            Motion m=MOVING.computeIfAbsent(p,key->new Motion());
            m.walk=packet.strafe();
            m.climb=packet.forward();
            m.last=p.serverLevel().getGameTime();
            if (packet.forwardY()>.5) m.jump=3;
        }
        return true;
    }

    private static double sweep(ServerLevel level,ServerPlayer p,AABB box,Direction.Axis axis,double step) {
        if (Math.abs(step)<1e-7) return 0;
        Vec3 motion=new Vec3(axis==Direction.Axis.X?step:0,axis==Direction.Axis.Y?step:0,axis==Direction.Axis.Z?step:0);
        // Collision shapes, including partial slabs and stairs, are sampled only on this slice.
        var shapes=level.getBlockCollisions(p,box.expandTowards(motion));
        return Shapes.collide(axis,box,shapes,step);
    }

    static boolean tick(ServerPlayer p,IFlat2dCapability cap) {
        if (!cap.inSection()) {
            MOVING.remove(p);
            return false;
        }
        if (!p.isAlive() || p.isSpectator() || p.isPassenger()) {
            MOVING.remove(p);
            cap.setSurfaceMode(STANDING_PAPER);
            Flat2dPhysicsHandler.setManagedNoGravity(p,false);
            Flat2dCapabilityEvents.syncToClient(p);
            return false;
        }
        ServerLevel level=p.serverLevel();
        Direction face=cap.getAttachedFace();
        if (!face.getAxis().isHorizontal()) {
            leave(p,cap);
            return true;
        }
        if (p.getAbilities().flying) {
            p.getAbilities().flying=false;
            p.onUpdateAbilities();
        }
        Flat2dPhysicsHandler.setManagedNoGravity(p,true);
        Motion m=MOVING.computeIfAbsent(p,key->new Motion());
        if (m.last<level.getGameTime()-2) m.walk=m.climb=0;
        Vec3 right=right(face);
        Vec3 from=p.position();
        AABB box=bounds(from,face);
        boolean lava=p.isInLava();
        boolean wet=p.isInWater() || lava;
        // Vanilla travel is disabled in a section. Sample the actual flow so the
        // current still carries the player, including down a waterfall.
        Vec3 flow=Vec3.ZERO;
        if (wet) {
            var feet=BlockPos.containing(from.add(0,.03,0));
            var fluid=level.getFluidState(feet);
            if (!fluid.isEmpty()) flow=fluid.getFlow(level,feet);
        }
        boolean ladder=p.onClimbable();
        boolean ground=m.vy<=0 && sweep(level,p,box,Direction.Axis.Y,-.025)>-.025+1e-7;
        double speed=p.isShiftKeyDown()?.089:p.isSprinting()?.285:.218;
        double drag=wet?(lava?.4:.66):1;
        double current=flow.dot(right)*(lava?.026:.083);
        m.vx+=(m.walk*speed*drag+current-m.vx)*(wet?.3:ground?.76:.42);
        if (Math.abs(m.vx)<.001) m.vx=0;
        if (m.jump>0 && (ground || wet || ladder)) {
            m.vy=wet?.23:.46;
            m.jump=0;
            ground=false;
        } else if (ladder || wet) {
            m.vy=m.climb*.18*(lava?.55:1)+(ladder?0:-.026)+flow.y*.085;
        } else if (ground) m.vy=0;
        else m.vy=Math.max(-1.36,(m.vy-.08)*.98);
        if (m.jump>0) m.jump--;
        boolean x=right.x!=0;
        double sign=x?right.x:right.z;
        double dx=sweep(level,p,box,x?Direction.Axis.X:Direction.Axis.Z,m.vx*sign)*sign;
        Vec3 across=right.scale(dx);
        double dy=sweep(level,p,box.move(across),Direction.Axis.Y,m.vy);
        if (Math.abs(dx-m.vx)>1e-6) m.vx=0;
        if (Math.abs(dy-m.vy)>1e-6) {
            ground=m.vy<0;
            m.vy=0;
        }
        Vec3 pos=from.add(across).add(0,dy,0);
        BlockPos block=BlockPos.containing(pos.add(0,.88,0));
        if (!level.isLoaded(block) || !level.getWorldBorder().isWithinBounds(block)
                || VoidPrisonManager.shouldBlockDirectTeleport(p,pos.x,pos.y,pos.z,level.dimension())) {
            m.vx=m.vy=0;
            return true;
        }
        p.setPos(pos);
        p.setDeltaMovement(Vec3.ZERO);
        p.setOnGround(ground);
        p.fallDistance=0;
        boolean changed=!cap.getAttachedBlockPos().equals(block);
        cap.setAttachedBlockPos(block);
        if (changed || from.distanceToSqr(pos)>1e-12 || m.grounded!=ground) sync(p,cap,changed);
        m.grounded=ground;
        return true;
    }

    private static void sync(ServerPlayer p,IFlat2dCapability cap,boolean changed) {
        if (changed) {
            com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.syncToPersistentData(p,cap);
            com.abovethememe.photo.PhotoFold.changed(p);
        }
        if (p.connection!=null) ModNetwork.sendToTracking(p,SyncFlat2dPacket.motion(p,cap));
    }
}

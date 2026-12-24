package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.dayun.SurfaceGrid.Edge;
import com.abovethememe.core.dayun.SurfaceGrid.Point;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncFlat2dPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING;

/** Server-side unfolding of the actual exposed faces. Caches only the contact point at a
 * crease where the vanilla eye/feet box has to stop a fraction before the geometric line. */
public final class SurfaceMotion {
    private SurfaceMotion() {}
    private record Last(Point at, Vec3 feet) {}
    private static final Direction[] DIRECTIONS=Direction.values();
    private static final Map<Entity,Last> LAST = new WeakHashMap<>();

    static Edge neighbor(ServerLevel level, Edge e) {
        BlockPos next = e.block().relative(e.out()), front = next.relative(e.face());
        if (!level.isLoaded(next) || !level.isLoaded(front)
                || !level.getWorldBorder().isWithinBounds(next)
                || !level.getWorldBorder().isWithinBounds(front)
                || level.isOutsideBuildHeight(next) || level.isOutsideBuildHeight(front)) return null;
        if (Flat2dSurfaceMatrix.isAttachableSurface(level,front)) return e.inside();
        if (Flat2dSurfaceMatrix.isAttachableSurface(level,next)) return e.straight();
        return e.outside();
    }

    private static boolean openLane(ServerLevel level, Edge from, Edge back, Direction along) {
        Edge side = from.shift(along), entry = back.shift(along);
        BlockPos air = side.block().relative(side.face());
        return level.isLoaded(air) && level.getWorldBorder().isWithinBounds(air)
                && Flat2dSurfaceMatrix.isAttachableSurface(level,side.block())
                && level.getBlockState(air).getCollisionShape(level,air).isEmpty()
                && entry.equals(neighbor(level,side)) && SurfaceSeams.passage(level,side,entry)==0;
    }

    private static Edge through(ServerLevel level, Edge edge, boolean truck, boolean allowPortal) {
        Edge next = neighbor(level,edge);
        int seam = SurfaceSeams.passage(level,edge,next);
        if (seam != 0) return seam>0 && allowPortal ? edge : null;
        if (next == null) return null;
        if (truck && !openLane(level,edge,next,edge.along())
                && !openLane(level,edge,next,edge.along().getOpposite())) return null;
        return next;
    }

    static boolean road(ServerLevel level, BlockPos block, Direction face, Direction out, BlockPos destination, Direction end) {
        if (face.getAxis()==out.getAxis()) return false;
        Edge back = through(level,new Edge(block,face,out),true,false);
        return back!=null && back.block().equals(destination) && back.face()==end;
    }

    static boolean intact(ServerLevel level, BlockPos support, Direction face, Vec3 from, Vec3 step) {
        var r = SurfaceGrid.walk(Point.project(support,face,from),step,
                edge -> SurfaceSeams.passage(level,edge,neighbor(level,edge))==0 ? edge.straight() : null);
        return !r.blocked();
    }

    /** Mounting across a loose edge would be a free escape from a closed loop. */
    public static boolean canMount(ServerPlayer player, DayunFlatEntity truck) {
        var cap=Flat2dCapabilityProvider.existing(player);
        if (cap==null || cap.getSurfaceMode()!=SURFACE_CLING || cap.getAttachedFace()!=truck.getAttachedFace())
            return true;
        Direction face=cap.getAttachedFace();
        BlockPos block=cap.getAttachedBlockPos();
        Vec3 normal=SurfaceGrid.normal(face);
        if (Vec3.atLowerCornerOf(truck.getSupportPos().subtract(block)).dot(normal)!=0) return true;
        Vec3 from=player.position(),to=truck.position();
        if (face.getAxis().isHorizontal()) from=from.add(0,pivot(player),0);
        return intact(player.serverLevel(),block,face,from,to.subtract(from));
    }

    private static double pivot(Entity e) {
        return e instanceof DayunFlatEntity ? .1 : e instanceof Player ? .88 : Math.min(1.4,e.getBbHeight()*.5);
    }

    public static SurfaceGrid.Result trace(ServerLevel level, Entity e, BlockPos block, Direction face, Vec3 delta) {
        Last saved = LAST.get(e);
        Point p = saved!=null && saved.at.block().equals(block) && saved.at.face()==face
                && saved.feet.distanceToSqr(e.position())<1e-6 ? saved.at :
                Point.project(block,face,e.position().add(0,face.getAxis().isHorizontal()?pivot(e):0,0));
        boolean truck = e instanceof DayunFlatEntity;
        Vec3 limited=delta;
        if (SurfaceSeams.ledger(level).size()!=0) {
            var body=PlaneBody.of(e);
            if (body!=null) limited=stopAtLip(level,p,delta,body,truck);
        }
        var result=SurfaceGrid.walk(p,limited,edge -> through(level,edge,truck,truck || e instanceof ServerPlayer));
        return limited==delta ? result : new SurfaceGrid.Result(result.point(),true,result.portal());
    }

    /** Stop the leading edge of the silhouette, not the waist. Once the centre turns a
     * corner the ordinary walker handles the remainder in the next face's coordinates. */
    private static Vec3 stopAtLip(ServerLevel level,Point p,Vec3 delta,PlaneBody.Body body,boolean truck) {
        for (var side:DIRECTIONS) {
            if (side.getAxis()==p.face().getAxis()) continue;
            Vec3 axis=SurfaceGrid.normal(side);
            double move=delta.dot(axis);
            if (move<1e-7) continue;
            double extent=body.reach(axis)+.04;
            double gap=.5-p.offset().dot(axis);
            Edge e=new Edge(p.block(),p.face(),side);
            for (int i=0;i<8 && gap<=move+extent;i++,gap++) {
                Edge next=neighbor(level,e);
                int seam=SurfaceSeams.passage(level,e,next);
                if (seam>0 || next==null) break;
                if (seam<0 || truck && through(level,e,true,false)==null) {
                    delta=delta.subtract(axis.scale(move-Math.max(0,gap-extent)));
                    break;
                }
                if (next.face()!=p.face()) break;
                e=new Edge(next.block(),p.face(),side);
            }
        }
        return delta;
    }

    /** Keep the eye clear of the two solids meeting at a concave fold. The hidden offset is
     * kept only while the same entity is still at this position, so teleports reset it. */
    public static Vec3 feet(ServerLevel level, Entity e, Point p) {
        boolean truck = e instanceof DayunFlatEntity;
        boolean wall = p.face().getAxis().isHorizontal();
        double inset = wall ? (truck ? (e.isVehicle() ? .24 : .05) : .16)
                : p.face()==Direction.DOWN ? (truck ? .12 : .38) : (truck ? .02 : .01);
        Vec3 pos = p.world().add(SurfaceGrid.normal(p.face()).scale(inset));
        BlockPos air = p.block().relative(p.face());
        if (wall) {
            pos = pos.add(0,-pivot(e),0);
            if (Flat2dSurfaceMatrix.isAttachableSurface(level,air.below()))
                pos = new Vec3(pos.x,Math.max(air.getY()+.01,pos.y),pos.z);
            double height = truck ? (e.isVehicle()?1.85:.12) : e instanceof Player ? 1.8 : e.getBbHeight();
            for (int i=1;i<=3 && air.getY()+i<pos.y+height+.01;i++) {
                if (Flat2dSurfaceMatrix.isAttachableSurface(level,air.above(i))) {
                    pos = new Vec3(pos.x,air.getY()+i-height-.01,pos.z);
                    break;
                }
            }
        }
        double radius = wall ? .15 : .28;
        if (p.face().getAxis()!=Direction.Axis.X)
            pos = new Vec3(clear(level,air,Direction.EAST,pos.x,air.getX(),radius),pos.y,pos.z);
        if (p.face().getAxis()!=Direction.Axis.Z)
            pos = new Vec3(pos.x,pos.y,clear(level,air,Direction.SOUTH,pos.z,air.getZ(),radius));
        return pos;
    }

    private static double clear(ServerLevel level,BlockPos air,Direction plus,double v,int min,double r) {
        if (v<min+r && Flat2dSurfaceMatrix.isAttachableSurface(level,air.relative(plus.getOpposite()))) return min+r;
        if (v>min+1-r && Flat2dSurfaceMatrix.isAttachableSurface(level,air.relative(plus))) return min+1-r;
        return v;
    }

    public static void place(Entity actor, Point p, Vec3 feet) {
        actor.setPos(feet);
        LAST.put(actor,new Last(p,feet));
    }

    static void advance(ServerLevel level, LivingEntity e, IFlat2dCapability cap, Vec3 step) {
        Direction face=cap.getAttachedFace();
        BlockPos block=cap.getAttachedBlockPos();
        if (e.isPassenger() || !level.isLoaded(block) || block.distToCenterSqr(e.position())>9) return;
        var result = trace(level,e,block,face,step);
        Point at = result.point();
        if (e instanceof ServerPlayer sp) {
            if (result.portal()!=null) {
                if (SurfaceSeams.cross(sp,cap,result.portal())) return;
            } else if (!result.blocked() && (at.face()!=face || !at.block().equals(block))
                    // Leaving a bridge head over open air first changes face on the same block.
                    && FoldBridge.cross(sp,cap,block,face,step,e.position().add(step))) return;
        }
        Vec3 feet = feet(level,e,at);
        if (!level.getWorldBorder().isWithinBounds(BlockPos.containing(feet))
                || e instanceof ServerPlayer sp && VoidPrisonManager.shouldBlockDirectTeleport(
                sp,feet.x,feet.y,feet.z,level.dimension())) return;
        boolean changed = face!=at.face() || !block.equals(at.block());
        Vec3 old = e.position();
        if (changed) {
            cap.setAttachedBlockPos(at.block());
            cap.setAttachedFace(at.face());
            Flat2dPhysicsHandler.setManagedNoGravity(e,at.face()!=Direction.UP);
            if (face!=at.face()) e.refreshDimensions();
        }
        place(e,at,feet);
        e.setOnGround(at.face()==Direction.UP);
        e.fallDistance=0;
        if (e instanceof Player) e.setDeltaMovement(Vec3.ZERO);
        if (changed) Flat2dCapabilityEvents.syncToClient(e);
        if (e instanceof ServerPlayer sp && sp.connection!=null && feet.distanceToSqr(old)>1e-12)
            ModNetwork.sendToPlayer(sp,SyncFlat2dPacket.motion(sp,cap));
    }

    public static boolean controlled(Player player) {
        if (player==null || player.isPassenger() || !player.isAlive() || player.isSpectator()) return false;
        var cap=Flat2dCapabilityProvider.existing(player);
        return cap!=null && cap.is2d() && cap.getSurfaceMode()==SURFACE_CLING;
    }

    /** The normal travel code must not add a second WASD step or a jump after the surface input. */
    public static boolean move(Entity actor,MoverType kind,Vec3 motion) {
        if (!(actor instanceof LivingEntity e) || e.isPassenger() || !e.isAlive() || e.isSpectator()) return false;
        var cap = Flat2dCapabilityProvider.existing(e);
        if (cap==null || !cap.is2d() || cap.getSurfaceMode()!=SURFACE_CLING) return false;
        if (e instanceof Player) {
            if (kind==MoverType.SELF || kind==MoverType.PLAYER) {
                e.setDeltaMovement(Vec3.ZERO);
                e.setOnGround(cap.getAttachedFace()==Direction.UP);
                e.fallDistance=0;
                return true;
            }
        }
        if (!(e.level() instanceof ServerLevel level)) return false;
        Direction face=cap.getAttachedFace();
        Vec3 delta=motion;
        if (e instanceof Mob mob && face.getAxis().isHorizontal()) {
            double rise=0;
            if (mob.getTarget()!=null && mob.getTarget().isAlive()
                    && (!ServerConfig.SPEC.isLoaded() || ServerConfig.ENABLE_MONSTER_WALL_CLIMB.get()))
                rise=Math.max(-.22,Math.min(.22,mob.getTarget().getY()-mob.getY()));
            delta=new Vec3(motion.x,rise,motion.z);
        }
        if (delta.lengthSqr()>1e-12) advance(level,e,cap,delta);
        if (!(e instanceof Player)) {
            Vec3 n=SurfaceGrid.normal(cap.getAttachedFace());
            Vec3 v=e.getDeltaMovement();
            e.setDeltaMovement(v.subtract(n.scale(v.dot(n))));
        }
        return true;
    }
}

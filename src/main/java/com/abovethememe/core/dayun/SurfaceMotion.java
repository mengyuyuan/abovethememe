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
import net.minecraft.world.level.Level;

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

    /** The last held direction is consumed once per server tick. A stop packet
     * clears it immediately. A missing client cannot leave an avatar circling. */
    // An Alt grip stays on one block. F6 input travels in the moving body's
    // axes, so the same key stays valid when a packet crosses a block edge.
    private record Grip(BlockPos anchor,long tick,float forward,float strafe) {}
    private static final Map<ServerPlayer,Grip> GRIPS=new WeakHashMap<>();

    static void grip(ServerPlayer p,IFlat2dCapability cap,float forward,float strafe) {
        if (forward==0 && strafe==0) GRIPS.remove(p);
        else GRIPS.put(p,new Grip(wrapping(cap)?cap.getAttachedBlockPos():null,p.serverLevel().getGameTime(),forward,strafe));
    }

    static void stepPlayer(ServerPlayer p,IFlat2dCapability cap) {
        var held=GRIPS.get(p);
        var level=p.serverLevel();
        long tick=level.getGameTime();
        if (!controlled(p) || cap.inSection()) {
            GRIPS.remove(p);
            return;
        }
        var support=cap.getAttachedBlockPos();
        if (held!=null && (tick<held.tick || tick-held.tick>2
                || (held.anchor!=null)!=wrapping(cap)
                || held.anchor!=null && !held.anchor.equals(support)
                || !level.isLoaded(support) || !Flat2dSurfaceMatrix.isAttachableSurface(level,support))) {
            GRIPS.remove(p);
            held=null;
        }
        var current=SurfaceFlow.current(p,cap);
        if (held==null || p.getPersistentData().getLong("abovethememe:f2d_last_move_tick")==tick) {
            if (current.lengthSqr()>1e-8) advance(level,p,cap,current);
            return;
        }
        p.getPersistentData().putLong("abovethememe:f2d_last_move_tick",tick);
        var face=cap.getAttachedFace();
        // Resolve the input and water as one step, never two snapshots that
        // alternately pull the camera towards the bank and down the stream.
        Flat2dPhysicsHandler.applyTangentSurfaceStep(level,p,cap,0,0,held.forward,held.strafe,true,current);
        com.abovethememe.photo.PhotoWalk.step(p,cap,support,face);
    }

    public static Edge neighbor(Level level, Edge e) {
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

    private static Edge through(ServerLevel level, Edge edge, boolean wide, boolean allowPortal) {
        Edge next = neighbor(level,edge);
        int seam = SurfaceSeams.passage(level,edge,next);
        if (seam != 0) return seam>0 && allowPortal ? edge : null;
        if (next == null) return null;
        if (wide && !openLane(level,edge,next,edge.along())
                && !openLane(level,edge,next,edge.along().getOpposite())) return null;
        return next;
    }

    /** Thin bodies extend over adjacent faces. Do not unfold material across a disconnected seam. */
    public static Edge adjacent(Level level,Edge edge,boolean around) {
        // Around a single cube the destination is still this loaded block.
        // A neighbour outside build height should not disable a perfectly valid face.
        Edge next=around ? edge.outside() : neighbor(level,edge);
        if (next==null) return null;
        // An ordinary step in a buried interface follows that layer to its end.
        if (!around && buried(level,edge.block(),edge.face()))
            next=Flat2dSurfaceMatrix.isAttachableSurface(level,edge.block().relative(edge.out()))
                    ? edge.straight():edge.outside();
        if (level instanceof ServerLevel sl && SurfaceSeams.passage(sl,edge,next)!=0) return null;
        return next;
    }

    public static boolean buried(Level level,BlockPos block,Direction face) {
        return Flat2dSurfaceMatrix.isAttachableSurface(level,block.relative(face));
    }

    public static boolean buried(LivingEntity actor,IFlat2dCapability cap) {
        if (cap.getSurfaceMode()!=SURFACE_CLING || cap.inSection()) return false;
        var level=actor.level();
        var block=cap.getAttachedBlockPos();
        var face=cap.getAttachedFace();
        if (cap.getFold()!=null && cap.getFold().depth()<-.00001f) return false;
        if (!buried(level,block,face)) return false;
        var geometry=SurfaceGeometry.of(level,null);
        return !geometry.detailed(block.relative(face)) || geometry.buried(pose(actor,cap).point(block,face));
    }

    public static boolean wrapping(IFlat2dCapability cap) {
        return cap!=null && cap.getFold()!=null && cap.getFold().around();
    }

    public static boolean canOccupyFace(Entity entity) {
        if (!(entity instanceof Player p) || !controlled(p)) return false;
        var cap=Flat2dCapabilityProvider.existing(p);
        // The network proxy can overlap both sides of an inside corner.
        return !cap.inSection() && cap.getAttachedBlockPos().distToCenterSqr(p.position())<9;
    }

    public static FoldMap.Pose pose(LivingEntity actor,IFlat2dCapability cap) {
        if (cap.getFold()!=null) return cap.getFold();
        Direction face=cap.getAttachedFace();
        boolean wall=face.getAxis().isHorizontal();
        Point p=SurfaceGeometry.of(actor.level(),null).snap(cap.getAttachedBlockPos(),face,actor.position().add(0,wall?pivot(actor):0,0));
        // Aiming a held item writes the vanilla yaw every frame. Until the first
        // step stores a fold, use the heading captured at landing on both sides.
        float yaw=actor instanceof Player?cap.getFacingPlaneYaw():actor.getYRot();
        return FoldMap.Pose.at(p,wall?FoldMap.vertical(face):Vec3.directionFromRotation(0,yaw));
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
        return trace(level,e,block,face,delta,null);
    }

    public static Point contact(Entity e,BlockPos block,Direction face) {
        Last saved = LAST.get(e);
        return saved!=null && saved.at.block().equals(block) && saved.at.face()==face
                && saved.feet.distanceToSqr(e.position())<1e-6 ? saved.at :
                Point.project(block,face,e.position().add(0,face.getAxis().isHorizontal()?pivot(e):0,0));
    }

    public static SurfaceGrid.Result trace(ServerLevel level,Entity e,BlockPos block,Direction face,Vec3 delta,Vec3 heading) {
        Point p=contact(e,block,face);
        if (e instanceof LivingEntity living) {
            var cap=Flat2dCapabilityProvider.existing(living);
            if (cap!=null && cap.getFold()!=null && cap.getAttachedBlockPos().equals(block)
                    && cap.getAttachedFace()==face && !cap.inSection()) p=cap.getFold().point(block,face);
        }
        boolean truck = e instanceof DayunFlatEntity;
        // A wild truck searches for a broad road. A driver can follow the
        // centre line up a lone block or across a one-block-wide bridge.
        boolean wide=e instanceof DayunFlatEntity flat && !(flat.isTamed() && flat.isVehicle());
        Vec3 limited=delta;
        if (SurfaceSeams.ledger(level).size()!=0) {
            var body=PlaneBody.of(e);
            if (body!=null) limited=stopAtLip(level,p,delta,body,wide);
        }
        var cap=e instanceof LivingEntity living ? Flat2dCapabilityProvider.existing(living) : null;
        boolean around=wrapping(cap);
        Vec3 head=cap!=null && e instanceof LivingEntity living ? pose(living,cap).head(face) : heading;
        var geometry=SurfaceGeometry.of(level,around?block:null);
        if (geometry.detailed(block)) p=geometry.snap(block,face,p.world());
        boolean inside=e instanceof Player && geometry.buried(p);
        SurfaceGrid.Connections links=edge -> {
            if (e instanceof Player && (around || buried(level,edge.block(),edge.face())))
                return adjacent(level,edge,around);
            return through(level,edge,wide,truck || e instanceof ServerPlayer);
        };
        var result=inside && !around?SurfaceGrid.walk(p,limited,links,head):geometry.walk(p,limited,links,head);
        return limited==delta ? result : new SurfaceGrid.Result(result.point(),true,result.portal(),result.head());
    }

    /** Stop the leading edge of the silhouette, not the waist. Once the centre turns a
     * corner the ordinary walker handles the remainder in the next face's coordinates. */
    private static Vec3 stopAtLip(ServerLevel level,Point p,Vec3 delta,PlaneBody.Body body,boolean wide) {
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
                if (seam<0 || wide && through(level,e,true,false)==null) {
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
        if (SurfaceGeometry.of(level,null).detailed(p.block())
                || e instanceof Player && buried(level,p.block(),p.face())) {
            return wall ? pos.add(0,-pivot(e),0) : pos;
        }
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
            } else if (!wrapping(cap) && !buried(e,cap) && !result.blocked() && (at.face()!=face || !at.block().equals(block))
                    // Leaving a bridge head over open air first changes face on the same block.
                    && FoldBridge.cross(sp,cap,block,face,step,e.position().add(step))) return;
        }
        Vec3 feet = feet(level,e,at);
        if (!level.getWorldBorder().isWithinBounds(BlockPos.containing(feet))
                || e instanceof ServerPlayer sp && VoidPrisonManager.shouldBlockDirectTeleport(
                sp,feet.x,feet.y,feet.z,level.dimension())) return;
        boolean changed = face!=at.face() || !block.equals(at.block());
        Vec3 old = e.position();
        var previous=cap.getFold();
        if (result.head()!=null) cap.setFold(FoldMap.Pose.at(at,result.head()).around(wrapping(cap)));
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
        // An elbow can cross a crease while the vanilla eye box is stationary.
        // All observers use the same contact, including on the last step before stopping.
        if (e instanceof ServerPlayer walker) MovingSupport.remember(walker,cap);
        if (e instanceof ServerPlayer sp && sp.connection!=null) {
            if (changed) {
                com.abovethememe.photo.PhotoFold.changed(e);
                Flat2dCapabilityProvider.syncToPersistentData(e,cap);
            }
            if (changed || !java.util.Objects.equals(cap.getFold(),previous) || feet.distanceToSqr(old)>1e-12)
                ModNetwork.sendToTracking(sp,SyncFlat2dPacket.motion(sp,cap).route(
                        !result.blocked() && (face!=at.face() || previous!=null && previous.depth()!=cap.getFold().depth())
                                ? step:null));
        } else if (changed) Flat2dCapabilityEvents.syncToClient(e);
    }

    public static boolean controlled(Player player) {
        if (player==null || player.isPassenger() || !player.isAlive() || player.isSpectator()) return false;
        var cap=Flat2dCapabilityProvider.existing(player);
        return cap!=null && cap.is2d() && (cap.getSurfaceMode()==SURFACE_CLING || cap.ridingSurface());
    }

    /** The first gravity tick after an unfold can precede vanilla's ground
     * flag. Avoid a sideways flutter while the feet are already landing. */
    public static boolean canFlutter(LivingEntity actor) {
        return !actor.level().getBlockCollisions(actor,actor.getBoundingBox().move(0,-.08,0)).iterator().hasNext();
    }

    /** The normal travel code must not add a second WASD step or a jump after the surface input. */
    public static boolean move(Entity actor,MoverType kind,Vec3 motion) {
        if (kind==MoverType.SELF && actor.level() instanceof ServerLevel sl && SurfaceLoot.move(sl,actor,motion)) return true;
        if (!(actor instanceof LivingEntity e) || e.isPassenger() || !e.isAlive() || e.isSpectator()) return false;
        var cap = Flat2dCapabilityProvider.existing(e);
        if (cap==null || !cap.is2d()) return false;
        if (cap.ridingSurface()) {
            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance=0;
            return true;
        }
        if (cap.getSurfaceMode()!=SURFACE_CLING) return false;
        if (e instanceof Player) {
            if (kind==MoverType.SELF || kind==MoverType.PLAYER) {
                e.setDeltaMovement(Vec3.ZERO);
                // A vertical section can have solid footing. Reporting every tick as
                // airborne would apply the vanilla 5x mining penalty even on a floor.
                if (cap.inSection()) {
                    var box=SectionPlay.bounds(e.position(),cap.getAttachedFace());
                    e.setOnGround(e.level().getBlockCollisions(e,box.move(0,-.025,0)).iterator().hasNext());
                } else e.setOnGround(cap.getAttachedFace()==Direction.UP);
                e.fallDistance=0;
                return true;
            }
        }
        // A piston or an external push may move a section player along the two playable axes.
        // It must not turn this into a surface walk or clear the section on the client.
        if (cap.inSection()) {
            Vec3 n=SurfaceGrid.normal(cap.getAttachedFace());
            return Math.abs(motion.dot(n))>1e-8;
        }
        if (!(e.level() instanceof ServerLevel level)) return false;
        if (kind==MoverType.SELF && e instanceof Mob mob && SurfaceRoute.driven(mob)) return true;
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

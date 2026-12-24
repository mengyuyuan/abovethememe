package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.config.ServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING;
import static com.abovethememe.core.dayun.SurfaceGrid.*;

/** A node is a face, not an air block. Two sides of a single cube can be five
 * steps apart after a cut. Walkers validate their next edge even on a cached path. */
final class SurfaceRoute {
    private SurfaceRoute() {}
    private static final Direction[] SIDES=Direction.values();
    private static final Map<Entity,Plan> ROUTES=new WeakHashMap<>();
    private static final Map<Mob,Long> STRIKES=new WeakHashMap<>();
    private static final Map<Mob,Long> DRIVEN=new WeakHashMap<>();

    record Face(BlockPos block,Direction face) {
        static Face of(Point p) { return new Face(p.block(),p.face()); }
        static Face of(Edge e) { return new Face(e.block(),e.face()); }
        Point center() { return new Point(block,face,Vec3.ZERO); }
    }
    private record Plan(Face goal,Deque<Edge> path,long expires) {}
    private record Node(Face tile,Node previous,Edge edge,int steps,double score) {}

    static Deque<Edge> path(Face from,Face goal,Connections links,int budget) {
        Deque<Edge> route=new ArrayDeque<>();
        if (from.equals(goal)) return route;
        var open=new PriorityQueue<Node>(Comparator.comparingDouble(Node::score).thenComparingInt(n->-n.steps));
        var best=new HashMap<Face,Integer>();
        open.add(new Node(from,null,null,0,0));
        best.put(from,0);
        Vec3 destination=goal.center().world();
        while (!open.isEmpty() && budget-->0) {
            var node=open.remove();
            if (node.steps!=best.get(node.tile)) continue;
            if (node.tile.equals(goal)) {
                for (;node.edge!=null;node=node.previous) route.addFirst(node.edge);
                return route;
            }
            for (var d:SIDES) {
                if (d.getAxis()==node.tile.face.getAxis()) continue;
                var out=new Edge(node.tile.block,node.tile.face,d);
                var entry=links.through(out);
                if (entry==null || entry.equals(out)) continue;
                var face=Face.of(entry);
                int cost=node.steps+1;
                if (best.getOrDefault(face,Integer.MAX_VALUE)<=cost) continue;
                best.put(face,cost);
                Vec3 delta=face.center().world().subtract(destination);
                double estimate=Math.abs(delta.x)+Math.abs(delta.y)+Math.abs(delta.z);
                open.add(new Node(face,node,out,cost,cost+estimate));
            }
        }
        return route;
    }

    static Point onFace(LivingEntity living,IFlat2dCapability cap) {
        return SurfaceMotion.pose(living,cap).point(cap.getAttachedBlockPos(),cap.getAttachedFace());
    }

    static Point target(LivingEntity living) {
        var cap=Flat2dCapabilityProvider.existing(living);
        if (cap!=null && cap.is2d() && cap.getSurfaceMode()==SURFACE_CLING && !cap.inSection())
            return SurfaceMotion.buried(living,cap)?null:onFace(living,cap);
        var floor=BlockPos.containing(living.position().add(0,-.08,0));
        if (Flat2dSurfaceMatrix.isAttachableSurface(living.level(),floor))
            return SurfaceGeometry.of(living.level(),null).snap(floor,Direction.UP,living.position());
        return null;
    }

    static Vec3 direction(ServerLevel level,Entity e,Point at,Point to,double speed) {
        var from=Face.of(at);
        var goal=Face.of(to);
        if (from.equals(goal)) {
            ROUTES.remove(e);
            Vec3 v=to.offset().subtract(at.offset());
            return v.lengthSqr()<=speed*speed?v:v.normalize().scale(speed);
        }
        long tick=level.getGameTime();
        Plan plan=ROUTES.get(e);
        Connections links=edge->SurfaceMotion.adjacent(level,edge,false);
        if (plan!=null && !plan.path.isEmpty() && !Face.of(plan.path.peek()).equals(from)) {
            plan.path.removeFirst();
            if (plan.path.isEmpty() || !Face.of(plan.path.peek()).equals(from)) plan=null;
        }
        if (plan==null || !plan.goal.equals(goal) || tick>=plan.expires) {
            var route=path(from,goal,links,384);
            plan=new Plan(goal,route,tick+(route.isEmpty()?12:24));
            ROUTES.put(e,plan);
        }
        var next=plan.path.peek();
        if (next==null) return Vec3.ZERO;
        var entry=links.through(next);
        Face expected=goal;
        if (plan.path.size()>1) {
            var it=plan.path.iterator();
            it.next();
            expected=Face.of(it.next());
        }
        if (entry==null || !Face.of(entry).equals(expected)) {
            ROUTES.remove(e);
            return Vec3.ZERO;
        }
        // Aim a little beyond the midpoint, so crossing consumes the remaining
        // fraction on the other face instead of oscillating on the crease.
        return normal(next.out()).scale(.68).subtract(at.offset()).normalize().scale(speed);
    }

    static boolean driven(Mob mob) {
        return DRIVEN.getOrDefault(mob,Long.MIN_VALUE)==mob.level().getGameTime();
    }

    static void touchAttack(ServerLevel level,Mob mob,LivingEntity target) {
        if (mob.isNoAi() || mob instanceof RangedAttackMob || mob instanceof Creeper || !mob.canAttack(target)
                || mob.distanceToSqr(target)<4 || STRIKES.getOrDefault(mob,0L)>level.getGameTime()) return;
        STRIKES.put(mob,level.getGameTime()+20);
        mob.swing(InteractionHand.MAIN_HAND);
        mob.doHurtTarget(target);
    }

    static void tick(ServerLevel level,Mob mob,IFlat2dCapability cap) {
        if (mob.isPassenger() || !mob.isAlive() || mob.isNoAi()) return;
        if (cap.getSurfaceMode()!=SURFACE_CLING || cap.inSection() || SurfaceMotion.buried(mob,cap)
                || !Flat2dSurfaceMatrix.isAttachableSurface(level,cap.getAttachedBlockPos())) return;
        var target=mob.getTarget();
        if (target==null || !target.isAlive() || target.level()!=level || !mob.canAttack(target)
                || ServerConfig.SPEC.isLoaded() && !ServerConfig.ENABLE_MONSTER_WALL_CLIMB.get()) return;
        Point here=onFace(mob,cap), goal=target(target);
        if (goal==null || here.world().distanceToSqr(goal.world())>48*48) return;
        DRIVEN.put(mob,level.getGameTime());
        mob.getNavigation().stop();
        mob.setDeltaMovement(Vec3.ZERO);
        var speed=Math.min(.4,Math.max(0,mob.getAttributeValue(Attributes.MOVEMENT_SPEED)*.55));
        boolean close=here.face()==goal.face() && here.world().distanceToSqr(goal.world())<.46;
        if (!SurfaceCombat.engage(level,mob,target,here,goal) && !close) {
            var step=direction(level,mob,here,goal,speed);
            if (step.lengthSqr()>1e-9) SurfaceMotion.advance(level,mob,cap,step);
        }
        mob.getLookControl().setLookAt(target,30,30);
    }
}

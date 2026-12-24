package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

import static com.abovethememe.core.dayun.SurfaceGrid.*;

/** Keep vanilla item and XP entities (including delay, age, ownership and
 * Mending). Their centre and momentum move across the same edges as the player. */
public final class SurfaceLoot {
    // Read the actual target after vanilla and concept-knife relation changes.
    // Never give the nearest flat player a second, uncut XP attraction.
    public interface Attraction { Player above$attractedTo(); }
    private SurfaceLoot() {}
    private record Rest(Point point,Vec3 position) {}
    private static final Map<Entity,Rest> REST=new WeakHashMap<>();
    private static final Direction[] SIDES=Direction.values();

    private static Player nearby(ServerLevel level,Entity e) {
        double nearest=24*24;
        Player chosen=null;
        for (var player:level.players()) {
            double d=player.distanceToSqr(e);
            if (d>nearest || !SurfaceMotion.controlled(player)) continue;
            var cap=Flat2dCapabilityProvider.existing(player);
            if (cap.ridingSurface() || cap.inSection() || SurfaceMotion.buried(player,cap)) continue;
            nearest=d;
            chosen=player;
        }
        return chosen;
    }

    private static Point land(ServerLevel level,Entity e,Vec3 step) {
        Vec3 mid=e.getBoundingBox().getCenter();
        double reach=Math.max(e.getBbWidth(),e.getBbHeight())*.5+.06;
        double best=Double.POSITIVE_INFINITY;
        Point point=null;
        for (var face:SIDES) {
            Vec3 n=normal(face);
            double inward=-step.dot(n);
            if (inward<-.001) continue;
            var block=BlockPos.containing(mid.subtract(n.scale(reach+Math.min(.8,inward))));
            if (!Flat2dSurfaceMatrix.isAttachableSurface(level,block) || SurfaceMotion.buried(level,block,face)) continue;
            var hit=SurfaceGeometry.of(level,null).snap(block,face,mid);
            double gap=mid.subtract(hit.world()).dot(n);
            if (gap<-.01 || gap>reach+inward || gap>=best) continue;
            best=gap;
            point=hit;
        }
        return point;
    }

    static boolean move(ServerLevel level,Entity e,Vec3 delta) {
        if (!(e instanceof ItemEntity || e instanceof ExperienceOrb) || e.isPassenger() || !e.isAlive()) return false;
        var p=nearby(level,e);
        var rest=REST.get(e);
        if (p==null || rest!=null && (rest.position.distanceToSqr(e.position())>.01
                || !Flat2dSurfaceMatrix.isAttachableSurface(level,rest.point.block())
                || SurfaceMotion.buried(level,rest.point.block(),rest.point.face()))) {
            if (rest!=null) REST.remove(e);
            return false;
        }
        Point at=rest==null?land(level,e,delta):rest.point;
        if (at==null) return false;
        Vec3 n=normal(at.face());
        Vec3 v=delta.subtract(n.scale(delta.dot(n)));
        if (e instanceof ExperienceOrb && e instanceof Attraction attraction && attraction.above$attractedTo()==p
                && p.distanceToSqr(e)<64) {
            var goal=SurfaceRoute.target(p);
            if (goal!=null) v=SurfaceRoute.direction(level,e,at,goal,.21);
        }
        var current=SurfaceFlow.at(level,at);
        if (current.wet()) v=v.scale(.65).add(current.drift());
        if (v.lengthSqr()>.65*.65) v=v.normalize().scale(.65);
        var result=SurfaceGeometry.of(level,null).walk(at,v,edge->SurfaceMotion.adjacent(level,edge,false),v);
        var end=result.point();
        Vec3 pos=end.world().add(normal(end.face()).scale(.018+e.getBbWidth()*.5)).add(0,-e.getBbHeight()*.5,0);
        e.setPos(pos);
        e.setOnGround(end.face()==Direction.UP);
        e.setDeltaMovement(result.blocked()?Vec3.ZERO:result.head().scale(.89));
        e.fallDistance=0;
        REST.put(e,new Rest(end,pos));
        return true;
    }
}

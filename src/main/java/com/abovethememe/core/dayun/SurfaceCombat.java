package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.authorbrush.SuspendedInk;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.*;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING;
import static com.abovethememe.core.dayun.SurfaceGrid.*;

/** Unfold the shot once at release. No homing, duplicate projectiles or
 * replacement damage: the original arrow, potion, pearl etc. makes contact. */
public final class SurfaceCombat {
    private SurfaceCombat() {}

    private record Flight(Point point,Vec3 velocity,double remaining,int struck) {}
    // Shared by the integrated server and renderer. Values never retain an entity or level.
    private static final Map<Projectile,Flight> FLIGHTS=Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Mob,Long> NEXT_SHOT=new WeakHashMap<>();

    private static Point attached(LivingEntity actor) {
        var cap=Flat2dCapabilityProvider.existing(actor);
        if (cap==null || !cap.is2d() || cap.getSurfaceMode()!=SURFACE_CLING || cap.inSection()
                || cap.ridingSurface() || SurfaceMotion.wrapping(cap) || SurfaceMotion.buried(actor,cap)) return null;
        return SurfaceRoute.onFace(actor,cap);
    }

    /** Express the destination in the initial tangent frame, then test that
     * the straight ray really crosses those folds. Never jump a cut via A*. */
    static Vec3 bearing(Point start,Point end,SurfaceGeometry geometry,Connections links) {
        Vec3 v=FoldMap.vertical(start.face()),u=v.cross(normal(start.face()));
        Vec3 d=end.world().subtract(start.world());
        if (start.face()==end.face() && Math.abs(d.dot(normal(start.face())))<.0001
                && arrives(start,end,d,geometry,links)) return d;
        var route=SurfaceRoute.path(SurfaceRoute.Face.of(start),SurfaceRoute.Face.of(end),links,192);
        // Face-centre distances are exact on cubes. At a stair riser or
        // slab the same block can have several parallel landings.
        boolean detail=geometry.detailed(start.block()) || geometry.detailed(end.block());
        for (var edge:route) if (geometry.detailed(edge.block())) { detail=true; break; }
        if (detail && (start.face()!=end.face() || Math.abs(d.dot(normal(start.face())))>.0001)) {
            Vec3 best=null;
            for (var tile:geometry.tiles(start,d.length()+2,links)) {
                if (tile.face()!=end.face() || !tile.block().equals(end.block())) continue;
                Vec3 local=end.world().subtract(tile.center());
                if (Math.abs(local.dot(normal(end.face())))>.0001) continue;
                double tx=tile.x()+tile.u().dot(local),ty=tile.y()+tile.v().dot(local);
                if (!tile.contains(tx,ty)) continue;
                var ray=u.scale(tx).add(v.scale(ty));
                if ((best==null || ray.lengthSqr()<best.lengthSqr()) && arrives(start,end,ray,geometry,links))
                    best=ray;
            }
            return best;
        }
        if (route.isEmpty()) return null;
        Vec3 x=u,y=v;
        double a=-x.dot(start.offset()),b=-y.dot(start.offset());
        for (var edge:route) {
            var next=links.through(edge);
            if (next==null || edge.equals(next)) return null;
            var step=normal(edge.out());
            a+=x.dot(step); b+=y.dot(step);
            x=turn(x,edge.face(),next.face());
            y=turn(y,edge.face(),next.face());
        }
        Vec3 ray=u.scale(a+x.dot(end.offset())).add(v.scale(b+y.dot(end.offset())));
        return arrives(start,end,ray,geometry,links)?ray:null;
    }

    private static boolean arrives(Point from,Point to,Vec3 d,SurfaceGeometry geometry,Connections links) {
        var r=geometry.walk(from,d,links,null);
        return !r.blocked() && r.portal()==null && r.point().world().distanceToSqr(to.world())<.0001;
    }

    private static Vec3 aim(Level level,Point from,Point to) {
        return bearing(from,to,SurfaceGeometry.of(level,null),edge->SurfaceMotion.adjacent(level,edge,false));
    }

    static boolean engage(ServerLevel level,Mob mob,LivingEntity enemy,Point here,Point there) {
        double range=here.world().distanceToSqr(there.world());
        if (mob instanceof Creeper creeper && range<=9) {
            Vec3 ray=aim(level,here,there);
            if (ray!=null && ray.lengthSqr()<=9) {
                creeper.setSwellDir(1);
                return true;
            }
        }
        // When the usual bow goal has line of sight it still draws and fires.
        if (!(mob instanceof AbstractSkeleton archer) || range>15*15 || archer.hasLineOfSight(enemy)
                || !(archer.getMainHandItem().getItem() instanceof BowItem)) return false;
        long now=level.getGameTime();
        if (NEXT_SHOT.getOrDefault(mob,0L)>now) return false;
        Vec3 ray=aim(level,here,there);
        if (ray==null || ray.lengthSqr()>15*15) {
            NEXT_SHOT.put(mob,now+6);
            return false;
        }
        NEXT_SHOT.put(mob,now+30);
        archer.performRangedAttack(enemy,1f);
        return true;
    }

    public static boolean follows(Projectile shot) {
        if (FLIGHTS.containsKey(shot)) return true;
        if (shot.tickCount>1 || !(shot.getOwner() instanceof LivingEntity owner)) return false;
        Point start=attached(owner);
        if (start==null || start.world().distanceToSqr(shot.position())>16) return false;
        Vec3 velocity=shot.getDeltaMovement();
        double speed=velocity.length();
        if (!Double.isFinite(speed) || speed<.015) return false;
        Vec3 n=normal(start.face()),dir=velocity.subtract(n.scale(velocity.dot(n)));
        if (owner instanceof Mob mob && mob.getTarget()!=null) {
            Point end=SurfaceRoute.target(mob.getTarget());
            Vec3 ray=end==null?null:aim(shot.level(),start,end);
            if (ray!=null) dir=ray;
            if (shot.level() instanceof ServerLevel) NEXT_SHOT.put(mob,shot.level().getGameTime()+30);
        }
        if (dir.lengthSqr()<.0001) dir=SurfaceMotion.pose(owner,Flat2dCapabilityProvider.existing(owner)).head(start.face());
        FLIGHTS.put(shot,new Flight(start,dir.normalize().scale(speed),Math.min(128,speed*60),-1));
        return true;
    }

    private record Candidate(Entity victim,PlaneBody.Body body) {}

    private static List<Candidate> candidates(Projectile shot,Vec3 at,double reach,Predicate<Entity> allowed,int ignore) {
        Entity owner=shot.getOwner();
        var area=new AABB(at,at).inflate(reach+1.7);
        var result=new ArrayList<Candidate>();
        for (var e:shot.level().getEntities(shot,area)) {
            if (e==owner || e.getId()==ignore || !e.isAlive() || e.isSpectator() || !allowed.test(e)) continue;
            if (owner instanceof Player player && e instanceof Player target && !player.canHarmPlayer(target)) continue;
            result.add(new Candidate(e,PlaneBody.of(e)));
        }
        return result;
    }

    private static Entity contact(List<Candidate> nearby,Vec3 at) {
        if (nearby.isEmpty()) return null;
        var area=new AABB(at,at).inflate(.105);
        for (var c:nearby)
            if (c.body==null?c.victim.getBoundingBox().intersects(area):c.body.touches(area)) return c.victim;
        return null;
    }

    public static void move(Projectile shot,Predicate<Entity> allowed,Consumer<HitResult> hit) {
        var state=FLIGHTS.get(shot);
        if (state==null || shot.isRemoved() || SuspendedInk.held(shot)) return;
        var level=shot.level();
        Point at=state.point;
        if (!level.isLoaded(at.block()) || !Flat2dSurfaceMatrix.isAttachableSurface(level,at.block())
                || state.remaining<=.001 || shot.tickCount>120) {
            FLIGHTS.remove(shot);
            return;
        }
        var geometry=SurfaceGeometry.of(level,null);
        Connections links=edge->SurfaceMotion.adjacent(level,edge,false);
        Vec3 speed=state.velocity;
        double length=Math.min(speed.length(),state.remaining);
        int count=Math.max(1,Math.min(96,(int)Math.ceil(length/.14)));
        double part=length/count;
        Vec3 pos=at.world().add(normal(at.face()).scale(.04));
        // Query once per stretch, not per substep. After a fold, no point
        // can be further away than the distance travelled along the surface.
        int stretch=Math.max(1,(int)(3.5/part));
        List<Candidate> nearby=List.of();
        for (int i=0;i<count;i++) {
            if (level instanceof ServerLevel && i%stretch==0)
                nearby=candidates(shot,pos,Math.min(count-i,stretch)*part,allowed,state.struck);
            var step=geometry.walk(at,speed.normalize().scale(part),links,speed);
            at=step.point(); speed=step.head();
            pos=at.world().add(normal(at.face()).scale(.04));
            if (!(level instanceof ServerLevel)) continue;
            boolean cut=step.blocked() || step.portal()!=null;
            Entity victim=cut?null:contact(nearby,pos);
            if (!cut && victim==null) continue;
            FLIGHTS.remove(shot);
            shot.setPos(pos);
            shot.setDeltaMovement(speed);
            HitResult impact=cut?new BlockHitResult(at.world(),at.face(),at.block(),false):new EntityHitResult(victim,pos);
            hit.accept(impact);
            // Piercing arrows and cancelled hits may continue. Deflections,
            // lodged arrows and returning tridents resume native movement.
            if (!cut && !shot.isRemoved() && shot.getDeltaMovement().dot(speed)>0 && shot.getOwner()!=victim)
                FLIGHTS.put(shot,new Flight(at,shot.getDeltaMovement(),state.remaining-part*(i+1),victim.getId()));
            return;
        }
        shot.setPos(pos);
        shot.setDeltaMovement(speed);
        if (state.velocity.distanceToSqr(speed)>.0001) shot.hurtMarked=true;
        shot.setYRot((float)Math.toDegrees(Math.atan2(speed.x,speed.z)));
        shot.setXRot((float)Math.toDegrees(Math.atan2(speed.y,speed.horizontalDistance())));
        FLIGHTS.put(shot,new Flight(at,speed,state.remaining-length,-1));
    }

    /** Replace only the surface victim's vanilla exposure calculation. Keep
     * the original event's filtered recipient list, block damage and sound. */
    static void detonate(ServerLevel level,Entity source,float radius,List<Entity> targets) {
        if (!(source instanceof Creeper creeper) || radius<=0) return;
        Point start=attached(creeper);
        if (start==null) return;
        double reach=radius*2;
        var geometry=SurfaceGeometry.of(level,null);
        Connections links=edge->SurfaceMotion.adjacent(level,edge,false);
        for (var it=targets.iterator();it.hasNext();) {
            var target=it.next();
            if (!(target instanceof LivingEntity living) || target==source || !living.isAlive() || target.isSpectator()) continue;
            var end=attached(living);
            if (end==null) continue;
            it.remove();
            Vec3 ray=bearing(start,end,geometry,links);
            if (ray==null || ray.length()>=reach) continue;
            double exposure=1-ray.length()/reach;
            float damage=(float)Math.floor((exposure*exposure+exposure)*3.5*reach+1);
            if (living.hurt(level.damageSources().explosion(creeper,creeper),damage)) {
                Vec3 away=geometry.walk(start,ray,links,ray).head().normalize().scale(exposure);
                living.push(away.x,away.y,away.z);
            }
        }
    }
}

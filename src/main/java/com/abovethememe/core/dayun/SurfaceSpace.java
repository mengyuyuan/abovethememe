package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Orthogonal projection onto the face carrying the waist. A target has exactly
 * one identity in the level. Only its coordinates for contact lose depth. */
public record SurfaceSpace(Vec3 origin, Direction face) {
    public static SurfaceSpace of(Player p) {
        if (!SurfaceMotion.controlled(p)) return null;
        var cap=Flat2dCapabilityProvider.existing(p);
        if (cap.ridingSurface() || cap.inSection() || SurfaceMotion.wrapping(cap) || SurfaceMotion.buried(p,cap)) return null;
        var point=SurfaceMotion.pose(p,cap).point(cap.getAttachedBlockPos(),cap.getAttachedFace());
        return new SurfaceSpace(point.world(),point.face());
    }

    public Vec3 normal() { return SurfaceGrid.normal(face); }

    public Vec3 onto(Vec3 point) {
        Vec3 n=normal();
        return point.add(n.scale(origin.subtract(point).dot(n)));
    }

    public AABB onto(AABB box) {
        // The original thickness along the dropped axis cannot reach around a crease.
        return new AABB(onto(new Vec3(box.minX,box.minY,box.minZ)),
                onto(new Vec3(box.maxX,box.maxY,box.maxZ)));
    }

    public AABB column(double radius) {
        return column(radius,512);
    }

    private AABB column(double radius,double range) {
        var n=normal();
        return new AABB(origin,origin).inflate(radius+Math.abs(n.x)*range,
                radius+Math.abs(n.y)*4096,radius+Math.abs(n.z)*range);
    }

    public AABB column(ServerPlayer p,double radius) {
        return column(radius,p.serverLevel().getServer().getPlayerList().getViewDistance()*16.0);
    }

    /** Restrict the server to the same live, tracked targets a client can see.
     * Projection never loads terrain, moves the original or creates a copy. */
    public boolean visible(Player observer,Entity other) {
        if (other==observer || !other.isAlive() || other.isSpectator() || other.level()!=observer.level()
                || other.isInvisibleTo(observer) || !other.level().isLoaded(other.blockPosition())) return false;
        if (other instanceof LivingEntity || other instanceof ItemEntity
                || other instanceof ExperienceOrb || other instanceof net.minecraft.world.entity.projectile.Projectile || other.isPickable()) {
            double distance=other.getType().clientTrackingRange()*16.0;
            if (observer instanceof ServerPlayer sp) {
                var server=sp.serverLevel().getServer();
                distance=Math.min(server.getPlayerList().getViewDistance()*16.0,server.getScaledTrackingDistance((int)distance));
            }
            return Math.abs(other.getX()-origin.x)<=distance && Math.abs(other.getZ()-origin.z)<=distance;
        }
        return false;
    }

    public boolean touches(PlaneBody.Body body,AABB box) {
        if (body==null) return false;
        var projected=onto(box);
        // In 3D an arm can already be around a corner. In the unfolded view
        // that same arm occupies the next square, up to an actual severed edge.
        if (body.touches(box)) return true;
        var flat=projected.move(normal().scale(.04));
        if (body.patches().isEmpty()) return body.touches(flat);
        Vec3 v=FoldMap.vertical(face),u=v.cross(normal());
        var outline=new PlaneBody.Body(body.center(),body.normal(),body.up(),body.parts());
        for (var patch:body.patches()) {
            var tile=patch.tile();
            Vec3 c=body.center().add(u.scale(tile.x())).add(v.scale(tile.y()));
            Vec3 diagonal=u.scale(tile.halfX()).add(v.scale(tile.halfY()));
            AABB area=new AABB(c.subtract(diagonal),c.add(diagonal)).inflate(1e-7);
            if (area.intersects(flat) && outline.touches(area.intersect(flat))) return true;
        }
        return false;
    }

    /** Move the box for the packet's vanilla range calculation only. Keep the
     * actual target and local interaction point for armour, drops and mod hooks. */
    public static AABB reachBox(Player player,Entity entity,AABB physical) {
        var space=of(player);
        if (space==null || !space.visible(player,entity)) return physical;
        return space.onto(physical).move(player.getEyePosition().subtract(space.origin()));
    }

    static void collect(ServerPlayer p) {
        var space=of(p);
        if (space==null) return;
        var loot=p.serverLevel().getEntities(p,space.column(p,1.25),
                e->e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Mob m && m.getTarget()==p);
        if (loot.isEmpty()) return;
        var body=PlaneBody.of(p);
        for (var e:loot) {
            if (!space.visible(p,e) || !space.touches(body,e.getBoundingBox())) continue;
            if (e instanceof Mob mob) SurfaceRoute.touchAttack(p.serverLevel(),mob,p);
            else e.playerTouch(p);
        }
    }
}

package com.abovethememe.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.client.gui.ThreadCanvas.clamp;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Local projection only. No ray cast or inspection packet is sent while aiming. */
final class ThreadSight {
    private ThreadSight() {}

    static boolean anchored(int entityId) {
        return Minecraft.getInstance().screen instanceof TraitSeverScreen view && view.focusedOn(entityId);
    }

    record Anchor(float x, float y, float span, float radius) {}

    // A buried furnace, for example, only shows its lid. Use the struck face
    // and the block outline so roots also follow partial blocks such as slabs.
    private static Anchor blockFace(BlockPos pos, int w, int h) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit)
                || !pos.equals(hit.getBlockPos())) return null;
        var shape = mc.level.getBlockState(pos).getShape(mc.level,pos);
        if (shape.isEmpty()) return null;
        var box = shape.bounds().move(pos);
        var face = hit.getDirection().getAxis();
        var center = box.getCenter().with(face,hit.getLocation().get(face));
        var u = face == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        var v = face == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
        var p = ThreadMesh.project(center,w,h);
        var a = ThreadMesh.project(center.with(u,box.max(u)),w,h);
        var b = ThreadMesh.project(center.with(v,box.max(v)),w,h);
        if (p == null || a == null || b == null) return null;
        // The projected half-edges compress as the view becomes more oblique.
        float radius = (float)Math.hypot(a.x-p.x,b.x-p.x)*.55f;
        float span = (float)Math.hypot(a.y-p.y,b.y-p.y)*.53f;
        return new Anchor(clamp(p.x,8,w-8),clamp(p.y,12,h-18),
                clamp(span,1,h*.19f),clamp(radius,1,w*.13f));
    }

    static Anchor project(int mode,int id,BlockPos pos,int w,int h) {
        var level = Minecraft.getInstance().level;
        Vec3 world = null;
        double height = 1, width = 1;
        if (mode == MODE_BLOCK) {
            var face = blockFace(pos,w,h);
            if (face != null) return face;
            world = Vec3.atCenterOf(pos);
        } else if (level != null && (mode == MODE_ENTITY || mode == MODE_ITEM_ENTITY)) {
            var entity = level.getEntity(id);
            if (entity != null) {
                height = entity.getBbHeight();
                width = entity.getBbWidth();
                float partial = ThreadMesh.partial();
                double lift = height*.55;
                if (entity instanceof ItemEntity drop) {
                    // Follow the ground transform and bob of the rendered drop, above its hit box.
                    lift = .35+.1*Math.sin((drop.getAge()+partial)/10f+drop.bobOffs);
                }
                world = entity.getPosition(partial).add(0,lift,0);
            }
        }
        var p = world == null ? null : ThreadMesh.project(world,w,h);
        if (p == null) return new Anchor(w*.5f,h*.5f,12,7);
        var top = ThreadMesh.project(world.add(0,height*.32,0),w,h);
        float span = top==null ? 8 : clamp(Math.abs(p.y-top.y),6,h*.19f);
        // Use both horizontal axes so the attachment width survives a change of view direction.
        var east = ThreadMesh.project(world.add(width*.38,0,0),w,h);
        var south = ThreadMesh.project(world.add(0,0,width*.38),w,h);
        float radius = east==null || south==null ? 8 : (float)Math.hypot(p.x-east.x,p.x-south.x);
        return new Anchor(clamp(p.x,8,w-8),clamp(p.y,12,h-18),span,clamp(radius,3,w*.13f));
    }
}

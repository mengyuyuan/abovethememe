package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.dayun.FoldMap;
import com.abovethememe.core.dayun.SurfaceSpace;
import com.abovethememe.core.dayun.PlaneBody;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.network.chat.Component;
import com.abovethememe.client.ClientSetup;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING;

/** Map the mouse directly into the active plane. Vanilla still owns reach checks,
 * block progress, durability, consumption and all entity interaction packets. */
public final class SurfaceCursor {
    private SurfaceCursor() {}
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("abovethememe","textures/misc/white.png");
    private static double x=1.45,y=-.32;
    private static Vec3 selected;
    private static BlockPos marked;
    private static boolean entity;
    private static Vec3 at,u,v,n;

    private record Candidate(int id,EntityHitResult hit,double score) {}
    private static final int BLOCK=-1, NONE=-2;
    private static int locked=NONE,picked=NONE,cycle;
    private static FoldMap.Tile detail;
    private static Component label;
    static Component label() { return label; }
    static void cycle() { cycle++; }
    static void clear() {
        selected=null; marked=null; x=1.45; y=-.32;
        picked=locked=NONE; cycle=0; label=null; detail=null;
    }

    /** Cycling only affects the cursor. An item is a valid carrier, never a
     * vanilla attack target (the server rejects attempts to attack drops). */
    static int choose(List<Integer> ids,int lock,int steps) {
        if (ids.isEmpty()) return NONE;
        int start=Math.max(0,ids.indexOf(lock));
        return ids.get(Math.floorMod(start+steps,ids.size()));
    }

    static int touchTarget(Minecraft mc) {
        if (active(mc.player)!=null) return picked;
        if (mc.hitResult instanceof EntityHitResult hit) return hit.getEntity().getId();
        var eye=mc.player.getEyePosition();
        double len=Flat2dCameraHandler.reach(mc.player,false);
        if (mc.hitResult!=null) len=Math.min(len,eye.distanceTo(mc.hitResult.getLocation()));
        var end=eye.add(mc.player.getLookAngle().scale(len));
        int id=BLOCK;
        for (var drop:mc.level.getEntitiesOfClass(ItemEntity.class,new AABB(eye,end).inflate(.25))) {
            var hit=drop.getBoundingBox().inflate(.16).clip(eye,end);
            if (hit.isPresent() && hit.get().distanceTo(eye)<=len) {
                len=hit.get().distanceTo(eye); id=drop.getId();
            }
        }
        return id;
    }

    private static IFlat2dCapability active(Player p) {
        var mc=Minecraft.getInstance();
        if (p==null || mc.screen!=null || mc.getCameraEntity()!=p || p.isPassenger()
                || !Flat2dView.selected(p) || mc.level==null || !p.isAlive() || p.isSpectator()) return null;
        var cap=Flat2dCapabilityProvider.existing(p);
        return cap!=null && cap.is2d() && cap.getSurfaceMode()==SURFACE_CLING && !SurfaceMotion.wrapping(cap)
                && !SurfaceMotion.buried(p,cap)? cap:null;
    }

    public static boolean replacesReticle() {
        var cap=active(Minecraft.getInstance().player);
        return cap!=null;
    }

    public static boolean turn(Player p,double dx,double dy) {
        if (Flat2dView.selected(p) && p.getVehicle() instanceof com.abovethememe.entity.DayunFlatEntity truck
                && truck.isTamed() && Minecraft.getInstance().screen==null) return true;
        var cap=active(p);
        if (cap==null) return false;
        double limit=cap.inSection()?4.12:3.03;
        x=Mth.clamp(x+dx*.012,-limit*1.65,limit*1.65);
        y=Mth.clamp(y-dy*.012,-limit,limit);
        return true;
    }

    public static void pick() {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        var cap=active(p);
        selected=null;
        marked=null;
        entity=false; label=null; detail=null; picked=NONE;
        if (cap==null) { locked=NONE; cycle=0; return; }
        boolean side=cap.inSection();
        var frame=side?null:FoldFrame.sample(p,cap);
        Direction face=side?cap.getAttachedFace():frame.point().face();
        n=SurfaceGrid.normal(face);
        v=side?FoldMap.vertical(face):frame.head();
        u=v.cross(n);
        at=side?p.position().add(0,.90,0):frame.point().world();
        Vec3 cursor=at.add(u.scale(x)).add(v.scale(y));
        Vec3 eye=p.getEyePosition();
        double reach=Flat2dCameraHandler.reach(p,true), attack=Flat2dCameraHandler.reach(p,false);
        Vec3 start=side?eye:at.add(n.scale(.04)), end=side?cursor:cursor.add(n.scale(.04));
        Vec3 ray=end.subtract(start);
        double len=ray.length();
        if (len>Math.max(reach,attack)) end=start.add(ray.scale(Math.max(reach,attack)/len));
        var hand=p.getMainHandItem();
        // The camera looks along the surface normal, so its direction cannot
        // aim an arrow. Keep the vanilla view vector pointing along the cursor
        // in the *latest* contact frame, even while a turn is interpolating.
        if (!side && (!hand.isEmpty() || !p.getOffhandItem().isEmpty())) {
            var current=SurfaceMotion.pose(p,cap).head(cap.getAttachedFace());
            faceCursor(p,current.scale(y).add(current.cross(SurfaceGrid.normal(cap.getAttachedFace())).scale(x)));
        }
        var mode=hand.is(Items.BUCKET) ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
        BlockHitResult block;
        BlockPos chart=null;
        if (side) {
            block=p.level().clip(new ClipContext(start,end,ClipContext.Block.OUTLINE,mode,p));
        } else {
            // Resolve the displayed patch first. A straight 3D ray would
            // select an unrelated wall when the surface turns a corner.
            var cell=BlockPos.containing(cursor.subtract(n.scale(.01)));
            var top=FoldMap.vertical(face);
            Vec3 offset=cursor.subtract(at);
            double a=offset.dot(top.cross(n)), b=offset.dot(top);
            detail=SurfaceWindow.tileAt(mc,frame.point(),a,b);
            if (detail==null) {
                block=BlockHitResult.miss(end,face,cell);
            } else {
                var surface=detail.world(a,b,0);
                block=new BlockHitResult(surface,detail.face(),detail.block(),false);
                chart=cell;
                var front=detail.block().relative(detail.face());
                var state=p.level().getBlockState(front);
                if (!state.isAir() && state.getCollisionShape(p.level(),front).isEmpty()) {
                    // A lever or source liquid may occupy the air cell immediately
                    // outside the chosen patch. Never trace beyond that cell.
                    var axis=SurfaceGrid.normal(detail.face());
                    var air=surface.add(axis.scale(Vec3.atCenterOf(front).subtract(surface).dot(axis)+.499));
                    var mounted=p.level().clip(new ClipContext(air,surface.subtract(axis.scale(.001)),
                            ClipContext.Block.OUTLINE,mode,p));
                    if (mounted.getType()!=HitResult.Type.MISS && mounted.getBlockPos().equals(front)) block=mounted;
                }
            }
        }
        boolean hit=block.getType()!=HitResult.Type.MISS && block.getLocation().distanceTo(eye)<=reach+.001;
        double distance=hit?block.getLocation().distanceTo(start):start.distanceTo(end)+.0001;
        Vec3 endpoint=end;
        EntityHitResult target=null;
        var options=new ArrayList<Candidate>();
        var space=side?null:new SurfaceSpace(at,face);
        if (space!=null) {
            // The drawn projection is the target. An overlapping animal at the
            // waist must not swallow every click aimed at something farther out.
            for (var e:p.level().getEntities(p,space.column(Math.min(attack,len)+1),t->t.isPickable() || t instanceof ItemEntity)) {
                if (!space.visible(p,e)) continue;
                var physical=e.getBoundingBox();
                var projected=space.onto(physical);
                if (projected.distanceToSqr(at)>attack*attack || projected.distanceToSqr(cursor)>.045*.045) continue;
                Vec3 center=physical.getCenter();
                double score=projected.getCenter().distanceToSqr(cursor)+center.distanceToSqr(at)*1e-8;
                if (e instanceof ItemEntity) score+=.25;
                Vec3 hitAt=cursor.add(center.subtract(projected.getCenter()));
                var candidate=new EntityHitResult(e,new Vec3(Mth.clamp(hitAt.x,physical.minX,physical.maxX),
                        Mth.clamp(hitAt.y,physical.minY,physical.maxY),Mth.clamp(hitAt.z,physical.minZ,physical.maxZ)));
                options.add(new Candidate(e.getId(),candidate,score));
            }
        }
        var depth=face.getAxis();
        if (space==null) for (var e:p.level().getEntities(p,new AABB(start,end).inflate(.6),t->!t.isSpectator() && t.isPickable())) {
            if (side && e.blockPosition().get(depth)!=p.blockPosition().get(depth)) continue;
            var body=PlaneBody.of(e);
            AABB box=e.getBoundingBox();
            if (side) box=face.getStepX()==0 ? box.inflate(0,0,1) : box.inflate(1,0,0);
            Vec3 point=body==null?(box.contains(start)?start:box.clip(start,endpoint).orElse(null))
                    :body.clip(start,endpoint).orElse(null);
            if (point==null || point.distanceTo(start)>distance || point.distanceTo(eye)>attack+.001) continue;
            target=new EntityHitResult(e,point);
            distance=point.distanceTo(start);
        }
        selected=cursor;
        mc.crosshairPickEntity=null;
        if (space!=null) {
            options.sort(Comparator.comparingDouble(Candidate::score).thenComparingInt(Candidate::id));
            if (hit) options.add(new Candidate(BLOCK,null,Double.MAX_VALUE));
            var ids=options.stream().map(Candidate::id).toList();
            boolean cycling=cycle!=0;
            picked=choose(ids,locked,cycle);
            if (cycling) locked=picked;
            if (!ids.contains(locked) || ids.size()<2) locked=NONE;
            cycle=0;
            if (picked!=NONE) {
                target=options.get(ids.indexOf(picked)).hit;
                var chosen=target==null?null:target.getEntity();
                if (ids.size()>1) {
                    Component name=chosen==null?p.level().getBlockState(block.getBlockPos()).getBlock().getName()
                            :chosen instanceof ItemEntity drop?drop.getItem().getHoverName():chosen.getDisplayName();
                    label=Component.translatable("hint.abovethememe.plane_target",name,ids.indexOf(picked)+1,ids.size(),
                            ClientSetup.PLANE_SELECT.getTranslatedKeyMessage());
                }
                if (chosen instanceof ItemEntity || chosen instanceof net.minecraft.world.entity.LivingEntity living
                        && !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()) {
                    var key=Component.translatable("hint.abovethememe.plane_key",ClientSetup.PLANE_TOUCH.getTranslatedKeyMessage(),
                            Component.translatable(chosen instanceof ItemEntity?"hint.abovethememe.plane_hide":"hint.abovethememe.plane_armor"));
                    label=label==null?key:label.copy().append("   ").append(key);
                }
                if (chosen instanceof ItemEntity) {
                    mc.hitResult=BlockHitResult.miss(cursor,face,BlockPos.containing(cursor));
                    entity=true;
                    return;
                }
            }
        }
        if (target!=null) {
            mc.crosshairPickEntity=target.getEntity();
            if (side) faceCursor(p,target.getLocation().subtract(eye));
            mc.hitResult=target;
            entity=true;
            return;
        }
        if (side && !hit && (hand.getItem() instanceof BlockItem || hand.is(Items.WATER_BUCKET)
                || hand.is(Items.LAVA_BUCKET)) && eye.distanceTo(cursor)<=reach) {
            // A block may be placed in the empty cell directly above a ledge.
            BlockPos cell=BlockPos.containing(cursor);
            for (Direction d:Direction.values()) {
                if (d.getAxis()==face.getAxis()) continue;
                BlockPos neighbor=cell.relative(d);
                if (p.level().getBlockState(neighbor).isAir()) continue;
                var center=Vec3.atCenterOf(cell).add(SurfaceGrid.normal(d).scale(.5));
                if (center.distanceTo(eye)>reach) continue;
                var test=p.level().clip(new ClipContext(eye,center.add(SurfaceGrid.normal(d).scale(.02)),
                        ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
                if (!test.getBlockPos().equals(neighbor) || test.getType()==HitResult.Type.MISS) continue;
                block=test;
                hit=true;
                break;
            }
        }
        if (side || hit && (hand.is(Items.WATER_BUCKET) || hand.is(Items.LAVA_BUCKET) || hand.is(Items.BUCKET)))
            faceCursor(p,(hit?block.getLocation():end).subtract(eye));
        if (hit) {
            mc.hitResult=block;
            marked=chart==null?block.getBlockPos():chart;
        } else mc.hitResult=BlockHitResult.miss(end,face,BlockPos.containing(end));
    }

    // Vanilla buckets, bows and thrown items trace the player's view vector.
    // The side camera stays fixed while the actual player faces the cursor.
    private static void faceCursor(Player p,Vec3 delta) {
        if (delta.lengthSqr()<1e-8) return;
        p.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        p.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
    }

    static void draw(PoseStack stack,MultiBufferSource out,Vec3 center,boolean side) {
        var shown=Flat2dView.window();
        if (selected==null || shown==null || !Flat2dView.rendering()) return;
        var brush=out.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        var pose=stack.last();
        double front=side?.22:.18;
        // The mouse offset belongs to the screen. Only the highlighted tile scrolls.
        if (!side && shown.frame()!=null) {
            var top=shown.frame().head();
            var axis=SurfaceGrid.normal(shown.face());
            if (n.dot(axis)<.999) marked=null;
            n=axis;
            v=top;
            u=v.cross(n);
        }
        if (marked!=null) {
            Vec3 c=Vec3.atCenterOf(marked).subtract(center);
            c=c.add(n.scale(front+at.subtract(center).dot(n)-c.dot(n)));
            var right=side?u:FoldMap.vertical(shown.face()).cross(n);
            var up=n.cross(right);
            double rx=.5,ry=.5;
            if (!side && detail!=null) {
                c=right.scale(detail.x()).add(up.scale(detail.y())).add(n.scale(front));
                rx=detail.halfX(); ry=detail.halfY();
            }
            for (int sign:new int[]{-1,1}) {
                SurfaceWindow.rect(brush,pose,c.add(right.scale((rx-.01)*sign)),up.scale(ry),right.scale(.012),0xffdb90,0xfff9e0);
                SurfaceWindow.rect(brush,pose,c.add(up.scale((ry-.01)*sign)),right.scale(rx),up.scale(.012),0xffdb90,0xfff9e0);
            }
        }
        Vec3 c=(side?selected.subtract(center):u.scale(x).add(v.scale(y))).add(n.scale(front+.015));
        int color=entity?0xff805f:0xffffff;
        SurfaceWindow.rect(brush,pose,c,u.scale(.067),v.scale(.012),color,color);
        SurfaceWindow.rect(brush,pose,c,u.scale(.012),v.scale(.067),color,color);
    }
}

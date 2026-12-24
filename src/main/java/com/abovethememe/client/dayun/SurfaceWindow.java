package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.dayun.FoldMap;
import com.abovethememe.core.dayun.SurfaceSpace;
import com.abovethememe.core.dayun.SurfaceFlow;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.joml.Quaternionf;

/** A camera-local cutaway, built from the live level. Render into a small depth
 * range in front of the camera so opaque cover does not require chunk rebuilds.
 * The rest of the level (including other people's view of it) is never altered. */
public record SurfaceWindow(Vec3 focus, Vec3 back, float yaw, float pitch, double distance,
                            BlockPos support,Direction face,boolean around,boolean section,FoldFrame frame) {
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("abovethememe","textures/misc/white.png");

    private static void point(VertexConsumer out,PoseStack.Pose pose,Vec3 at,int color) {
        DayunFlatRenderer.point(out,pose,(float)at.x,(float)at.y,(float)at.z,.5f,.5f,color,255);
    }

    static void rect(VertexConsumer out,PoseStack.Pose pose,Vec3 at,Vec3 u,Vec3 v,int a,int b) {
        point(out,pose,at.subtract(u).subtract(v),a);
        point(out,pose,at.add(u).subtract(v),a);
        point(out,pose,at.add(u).add(v),b);
        point(out,pose,at.subtract(u).add(v),b);
    }

    private void shade(PoseStack stack,MultiBufferSource out) {
        var brush=out.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        var right=Vec3.directionFromRotation(0,yaw+90);
        var up=Vec3.directionFromRotation(pitch-90,yaw);
        var sky=Minecraft.getInstance().level.canSeeSky(support.above());
        double half=(distance+6)*.88;
        Vec3 mid=back.scale(-6);
        rect(brush,stack.last(),mid,right.scale(60),up.scale(half),
                sky?(section?0xabcbe5:0x314251):0x090e19,sky?(section?0x497cb5:0x799aaf):0x384e61);
        // Cover the edges of ultra-wide or very high FOV displays.
        int top=sky?(section?0x497cb5:0x799aaf):0x384e61, bottom=sky?(section?0xabcbe5:0x314251):0x090e19;
        rect(brush,stack.last(),mid.add(up.scale(half+15)),right.scale(60),up.scale(15),top,top);
        rect(brush,stack.last(),mid.subtract(up.scale(half+15)),right.scale(60),up.scale(15),bottom,bottom);
    }

    private void block(Minecraft mc,PoseStack stack,MultiBufferSource out,BlockPos b,
                       Vec3 shift,int light,boolean shallow) {
        block(mc,stack,out,b,shift,light,shallow,1);
    }

    private void block(Minecraft mc,PoseStack stack,MultiBufferSource out,BlockPos b,
                       Vec3 shift,int light,boolean shallow,float size) {
        block(mc,stack,out,b,shift,light,shallow,size,face);
    }

    private void block(Minecraft mc,PoseStack stack,MultiBufferSource out,BlockPos b,
                       Vec3 shift,int light,boolean shallow,float size,Direction side) {
        if (!mc.level.isLoaded(b)) return;
        var state=mc.level.getBlockState(b);
        if (state.isAir() || state.getRenderShape()==RenderShape.INVISIBLE) return;
        Vec3 center=Vec3.atCenterOf(b).subtract(focus).add(shift);
        stack.pushPose();
        try {
            stack.translate(center.x,center.y,center.z);
            if (shallow) flatten(stack,.08f,side);
            if (size!=1) stack.scale(size,size,size);
            stack.translate(-.5,-.5,-.5);
            mc.getBlockRenderer().renderSingleBlock(state,stack,out,light,OverlayTexture.NO_OVERLAY);
        } finally {
            stack.popPose();
        }
    }

    /** Peel away only the foreground. The same world-space neighbours stay
     * in the background through a turn, even if the contact normal changes. */
    private void surround(Minecraft mc,PoseStack stack,MultiBufferSource out,Vec3 eye) {
        Vec3 shift=eye.scale(-1.6);
        for (int x=-4;x<=4;x++) for (int y=-4;y<=4;y++) for (int z=-4;z<=4;z++) {
            int r=x*x+y*y+z*z;
            if (r==0 || r>20) continue;
            double d=eye.x*x+eye.y*y+eye.z*z;
            if (d>.64 || d<-2.45) continue;
            float size=(float)Math.min(1,Math.min((.64-d)*1.85,(d+2.45)*2));
            if (size<.02f) continue;
            int light=(int)Math.max(2,Math.min(10,9-r*.18+d*1.9));
            block(mc,stack,out,support.offset(x,y,z),shift,(light<<20) | (light<<4),false,size);
        }
    }

    /** Dim a couple of actual layers behind the playable slice. Empty cells
     * still reveal their surroundings, but cannot be targeted through depth. */
    private void scenery(Minecraft mc,PoseStack stack,MultiBufferSource out,Vec3 n,Vec3 u,Vec3 shift) {
        for (int depth:new int[]{1,4,7}) {
            double z=depth==1?.42:depth==4?1.35:2.5;
            int extent=depth==1?11:depth==4?13:15;
            int light=depth==1?0x800060:depth==4?0x600040:0x400020;
            Vec3 offset=shift.add(n.scale(depth-z));
            var center=support.relative(face.getOpposite(),depth);
            for (int i=-extent;i<=extent;i++) for (int j=-8;j<=8;j++) {
                var b=center.offset((int)u.x*i,j,(int)u.z*i);
                if (!mc.level.isLoaded(b) || mc.level.getBlockState(b).isAir()) continue;
                if (depth==1 && mc.level.getBlockState(b.relative(face)).canOcclude()) continue;
                block(mc,stack,out,b,offset,light,true);
            }
        }
    }

    private static float edgeHeight(Minecraft mc,BlockPos next,FluidState fluid,float height) {
        var other=mc.level.getFluidState(next);
        if (!other.getType().isSame(fluid.getType())) return height;
        float adjacent=other.getHeight(mc.level,next);
        return adjacent>=1 || height>=1 ? 1 : (height+adjacent)*.5f;
    }

    /** Single-block renderers omit liquid meshes. Draw the live atlas animation
     * with the two heights of this section only; no foreground stream may leak in. */
    private void liquid(Minecraft mc,PoseStack stack,MultiBufferSource out,BlockPos pos,Vec3 n,Vec3 u,Vec3 shift) {
        if (!mc.level.isLoaded(pos)) return;
        var fluid=mc.level.getFluidState(pos);
        if (fluid.isEmpty()) return;
        boolean lava=fluid.is(FluidTags.LAVA);
        if (!lava && !fluid.is(FluidTags.WATER)) return;
        float h=fluid.getHeight(mc.level,pos);
        Direction right=face.getCounterClockWise();
        float leftY=edgeHeight(mc,pos.relative(right.getOpposite()),fluid,h);
        float rightY=edgeHeight(mc,pos.relative(right),fluid,h);
        String spriteName=(lava?"block/lava":"block/water")+(fluid.isSource()?"_still":"_flow");
        var atlas=mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        var sprite=atlas.apply(ResourceLocation.fromNamespaceAndPath("minecraft",spriteName));
        int color=lava?0xffffff:BiomeColors.getAverageWaterColor(mc.level,pos);
        var brush=out.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        Vec3 base=Vec3.atCenterOf(pos).subtract(focus).add(shift).add(n.scale(.057)).add(0,-.5,0);
        for (int i=0;i<4;i++) {
            boolean rightSide=i==1 || i==2;
            float height=i<2 ? 0 : rightSide?rightY:leftY;
            Vec3 v=base.add(u.scale(rightSide?.5:-.5)).add(0,height,0);
            float texV=sprite.getV1()+(sprite.getV0()-sprite.getV1())*height;
            DayunFlatRenderer.point(brush,stack.last(),(float)v.x,(float)v.y,(float)v.z,
                    rightSide?sprite.getU1():sprite.getU0(),texV,color,lava?255:218);
        }
    }

    // Keep the support behind thin attachments. Otherwise projecting a
    // lever replaces the entire stone square with sky.
    private static boolean handle(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.LeverBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock;
    }

    // Cast along this face normal for the visible terrain. A distant hill
    // changes the picture but never decides which block the walker steps on.
    private BlockPos exposed(Minecraft mc,BlockPos cell) {
        if (!mc.level.isLoaded(cell)) return null;
        Direction search=mc.level.getBlockState(cell).isAir()?face.getOpposite():face;
        BlockPos best=null;
        for (int k=0;k<=16;k++,cell=cell.relative(search)) {
            if (!mc.level.isLoaded(cell)) break;
            var state=mc.level.getBlockState(cell);
            if (state.isAir() || state.getRenderShape()==RenderShape.INVISIBLE || best!=null && handle(state)) {
                if (best!=null) return best;
            } else {
                best=cell;
                if (search!=face) return cell;
            }
        }
        return best;
    }

    private record Cell(BlockPos block,int light,SurfaceFlow flow,FoldMap.Tile fold,Quaternionf rotation) {}
    private record Frame(WeakReference<Object> world,BlockPos support,Direction face,long tick,List<Cell> tiles,
                         Map<BlockPos,FoldMap.Tile> folds) {}
    private static Frame cached;

    /** Only the camera/player move between simulation ticks. Do not cast a
     * fresh column for every pixel grid cell on each frame of a fast client. */
    private static Quaternionf axes(Vec3 u,Vec3 v,Vec3 n) {
        return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(
                (float)u.x,(float)u.y,(float)u.z,
                (float)v.x,(float)v.y,(float)v.z,
                (float)n.x,(float)n.y,(float)n.z));
    }

    FoldMap.Tile turnAt(BlockPos base) {
        var frame=cached;
        return frame==null || frame.world.get()!=Minecraft.getInstance().level ||
                !support.equals(frame.support) || face!=frame.face?null:frame.folds.get(base);
    }

    private List<Cell> terrain(Minecraft mc,Vec3 u,Vec3 v) {
        long tick=mc.level.getGameTime();
        if (cached!=null && cached.world.get()==mc.level && cached.tick==tick &&
                support.equals(cached.support) && face==cached.face) return cached.tiles;
        var cells=new ArrayList<Cell>(361);
        Vec3 bottom=new Vec3(0,-.499,0);
        SurfaceGrid.Connections links=edge->FoldBridgeRenderer.cut(edge)?null:
                SurfaceMotion.adjacent(mc.level,edge,false);
        var folds=FoldMap.neighbours(support,face,links);
        for (int i=-9;i<=9;i++) for (int j=-9;j<=9;j++) {
            var base=support.offset((int)(u.x*i+v.x*j),(int)(u.y*i+v.y*j),(int)(u.z*i+v.z*j));
            var fold=folds.get(base);
            var block=fold==null?exposed(mc,base):fold.block();
            if (block==null) continue;
            var side=fold==null?face:fold.face();
            int light=fold==null?Math.max(5,15-block.distManhattan(base)*2):13;
            var foot=side.getAxis().isHorizontal()?bottom:Vec3.ZERO;
            var flow=SurfaceFlow.sample(mc.level,new SurfaceGrid.Point(block,side,foot),links);
            Quaternionf turn=fold==null?null:axes(u,v,SurfaceGrid.normal(face))
                    .mul(axes(fold.u(),fold.v(),SurfaceGrid.normal(side)).conjugate());
            cells.add(new Cell(block,(light<<20)|(light<<4),flow,fold,turn));
        }
        cached=new Frame(new WeakReference<>(mc.level),support,face,tick,cells,folds);
        return cells;
    }

    private void film(Minecraft mc,PoseStack stack,MultiBufferSource out,Cell cell,Vec3 c,Vec3 u,Vec3 v,Vec3 n) {
        var flow=cell.flow;
        Direction side=cell.fold==null?face:cell.fold.face();
        var atlas=mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        String fluid=flow.lava()?"lava":"water";
        Vec3 velocity=flow.velocity().normalize();
        boolean moving=velocity.lengthSqr()>.001;
        var sprite=atlas.apply(ResourceLocation.fromNamespaceAndPath("minecraft","block/"+fluid+(moving?"_flow":"_still")));
        int color=flow.lava()?0xffffff:BiomeColors.getAverageWaterColor(mc.level,cell.block.relative(side));
        double across=velocity.dot(u), up=velocity.dot(v);
        var brush=out.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        for (int i=0;i<4;i++) {
            boolean right=i==1 || i==2;
            double h=i<2?0:side.getAxis().isHorizontal()?flow.height():1;
            Vec3 w=c.add(n.scale(.008)).add(u.scale(right?.5:-.5)).add(v.scale(h-.5));
            double x=right?.5:-.5,y=h-.5;
            float texX=(float)(.5+(moving?(-up*x+across*y)*.5:x));
            float texY=(float)(.5+(moving?(across*x+up*y)*.5:-y));
            DayunFlatRenderer.point(brush,stack.last(),(float)w.x,(float)w.y,(float)w.z,
                    sprite.getU0()+(sprite.getU1()-sprite.getU0())*texX,
                    sprite.getV0()+(sprite.getV1()-sprite.getV0())*texY,color,flow.lava()?238:168);
        }
    }

    // The thin terrain directly under the player is unfolded at its actual
    // scale. Map the same rectangles back to block hits in SurfaceCursor.
    private record Detail(WeakReference<net.minecraft.world.level.Level> level,long tick,
                          SurfaceGrid.Point point,List<FoldMap.Tile> tiles) {}
    private static Detail lastDetail;

    static List<FoldMap.Tile> detail(net.minecraft.world.level.Level level,SurfaceGrid.Point point) {
        long now=level.getGameTime();
        if (lastDetail!=null && lastDetail.tick==now && lastDetail.point.equals(point)
                && lastDetail.level.get()==level) return lastDetail.tiles;
        var geometry=com.abovethememe.core.dayun.SurfaceGeometry.of(level,null);
        boolean shaped=geometry.detailed(point.block());
        if (!shaped) for (var direction:Direction.values()) {
            if (geometry.detailed(point.block().relative(direction))) { shaped=true; break; }
        }
        List<FoldMap.Tile> tiles=shaped ? geometry.tiles(point,1.45,
                e->FoldBridgeRenderer.cut(e)?null:SurfaceMotion.adjacent(level,e,false)):List.of();
        lastDetail=new Detail(new WeakReference<>(level),now,point,tiles);
        return tiles;
    }

    private void drawDetail(Minecraft mc,PoseStack stack,MultiBufferSource out,Vec3 u,Vec3 v,Vec3 n) {
        if (frame==null) return;
        var tiles=detail(mc.level,frame.point());
        if (tiles.isEmpty()) return;
        var brush=out.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        for (int k=tiles.size()-1;k>=0;k--) {
            var tile=tiles.get(k);
            var state=mc.level.getBlockState(tile.block());
            if (state.isAir() || state.getRenderShape()==RenderShape.INVISIBLE) continue;
            var sprite=mc.getBlockRenderer().getBlockModel(state).getParticleIcon();
            int light=tile.face()==face?0xffffff:tile.face()==face.getOpposite()?0x999fa7:0xc8cbd1;
            for (int i=0;i<4;i++) {
                double a=tile.x()+tile.halfX()*(i==1||i==2?1:-1);
                double b=tile.y()+tile.halfY()*(i<2?-1:1);
                var at=u.scale(a).add(v.scale(b)).add(n.scale(.016-k*.00003));
                var local=tile.world(a,b,0).subtract(Vec3.atCenterOf(tile.block()));
                float tx=(float)(.5+local.dot(tile.u())),ty=(float)(.5-local.dot(tile.v()));
                DayunFlatRenderer.point(brush,stack.last(),(float)at.x,(float)at.y,(float)at.z,
                        sprite.getU0()+(sprite.getU1()-sprite.getU0())*tx,
                        sprite.getV0()+(sprite.getV1()-sprite.getV0())*ty,light,255);
            }
        }
    }

    /** A real switch on the adjoining face is flattened with its original
     * wall, even if that wall is perpendicular to the camera. Draw only the
     * switch under the paper. Its indicator sits just beyond the shoulder. */
    private void controls(Minecraft mc,PoseStack stack,MultiBufferSource out,Vec3 u,Vec3 v,Vec3 n) {
        if (frame==null) return;
        var tiles=detail(mc.level,frame.point());
        if (tiles.isEmpty()) tiles=FoldMap.tiles(frame.point(),1.06,
                e->FoldBridgeRenderer.cut(e)?null:SurfaceMotion.adjacent(mc.level,e,false));
        java.util.HashSet<BlockPos> used=null;
        for (var tile:tiles) {
            var pos=tile.block().relative(tile.face());
            if (!mc.level.isLoaded(pos)) continue;
            var state=mc.level.getBlockState(pos);
            if (!handle(state)) continue;
            var mount=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE);
            var side=switch (mount) {
                case CEILING -> Direction.DOWN;
                case FLOOR -> Direction.UP;
                case WALL -> state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
            };
            if (side!=tile.face()) continue;
            if (used==null) used=new java.util.HashSet<>();
            if (!used.add(pos)) continue;
            var delta=Vec3.atCenterOf(tile.block()).subtract(tile.center());
            var center=u.scale(tile.x()+delta.dot(tile.u())).add(v.scale(tile.y()+delta.dot(tile.v())));
            var axis=SurfaceGrid.normal(side);
            var rot=axes(u,v,n).mul(axes(tile.u(),tile.v(),axis).conjugate());
            stack.pushPose();
            try {
                stack.translate(center.x,center.y,center.z);
                stack.mulPose(rot);
                block(mc,stack,out,pos,focus.subtract(Vec3.atCenterOf(pos)).add(axis.scale(.095)),0xf000f0,true,1,side);
            } finally { stack.popPose(); }
            boolean on=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED);
            var brush=out.getBuffer(RenderType.entityCutoutNoCull(WHITE));
            var light=center.add(n.scale(.17)).add(u.scale(.415));
            rect(brush,stack.last(),light,u.add(v).scale(.036),v.subtract(u).scale(.036),
                    on?0xc32429:0x342934,on?0xffcb85:0xaf9f87);
        }
    }

    private void projection(Minecraft mc,PoseStack stack,MultiBufferSource out,float partial,
                            Vec3 u,Vec3 v,Vec3 n,SurfaceSpace space) {
        var cap=Flat2dCapabilityProvider.existing(mc.player);
        Vec3 top=frame==null?Flat2dView.surfaceUp(cap):frame.head(), cameraUp=Vec3.directionFromRotation(pitch-90,yaw);
        double roll=Math.atan2(top.cross(cameraUp).dot(n),top.dot(cameraUp));
        stack.mulPose(new Quaternionf().rotationAxis((float)roll,(float)n.x,(float)n.y,(float)n.z));
        // All billboards, the pointer and the live blocks use the same plane.
        // Only a small depth bias orders opaque surfaces, liquids and actors.
        for (var cell:terrain(mc,u,v)) {
            Vec3 c=Vec3.atCenterOf(cell.block);
            if (cell.fold!=null) {
                var tile=cell.fold;
                Vec3 b=Vec3.atCenterOf(support).subtract(focus);
                Vec3 at=b.subtract(n.scale(b.dot(n))).add(u.scale(tile.x())).add(v.scale(tile.y()));
                Vec3 axis=SurfaceGrid.normal(tile.face()),up=FoldMap.vertical(tile.face());
                stack.pushPose();
                try {
                    stack.translate(at.x,at.y,at.z);
                    stack.mulPose(cell.rotation);
                    block(mc,stack,out,cell.block,focus.subtract(c).subtract(axis.scale(.045)),cell.light,
                            true,1,tile.face());
                    if (cell.flow.wet()) film(mc,stack,out,cell,Vec3.ZERO,up.cross(axis),up,axis);
                } finally {
                    stack.popPose();
                }
                continue;
            }
            Vec3 shift=n.scale(focus.subtract(c).dot(n)-.045);
            block(mc,stack,out,cell.block,shift,cell.light,true);
            if (cell.flow.wet())
                film(mc,stack,out,cell,c.add(shift).subtract(focus).add(n.scale(.045)),u,v,n);
        }
        drawDetail(mc,stack,out,u,v,n);
        // Reuse the real severed and stitched banks. Only include edges of
        // the current surface, never a severed floor behind the rendered one.
        var edges=FoldBridgeRenderer.banks();
        if (!edges.isEmpty()) {
            var lines=out.getBuffer(RenderType.lines());
            for (var edge:edges) {
                if (edge.face()!=face || edge.block().get(face.getAxis())!=support.get(face.getAxis())
                        || edge.block().distToCenterSqr(focus)>144) continue;
                Vec3 outward=SurfaceGrid.normal(edge.out());
                Vec3 at=Vec3.atCenterOf(edge.block()).subtract(focus).add(n.scale(.524)).add(outward.scale(.494));
                FoldBridgeRenderer.incision(stack.last(),lines,at,n.cross(outward),outward,edge.dye(),
                        mc.level.getGameTime()%48+partial);
            }
        }
        for (var e:mc.level.getEntities(mc.player,space.column(9))) {
            if (!space.visible(mc.player,e)) continue;
            Vec3 d=e.getPosition(partial).subtract(focus);
            Vec3 off=n.scale(.075-d.dot(n));
            stack.pushPose();
            try {
                stack.translate(off.x+d.x,off.y+d.y,off.z+d.z);
                flatten(stack,.028f,face);
                stack.translate(-d.x,-d.y,-d.z);
                actor(mc,stack,out,e,partial);
            } finally {
                stack.popPose();
            }
        }
        actor(mc,stack,out,mc.player,partial);
        controls(mc,stack,out,u,v,n);
        SurfaceCursor.draw(stack,out,focus,false);
    }

    private static void flatten(PoseStack stack,float z,Direction face) {
        stack.scale(face.getStepX()==0?1:z,face.getStepY()==0?1:z,face.getStepZ()==0?1:z);
    }

    private void actor(Minecraft mc,PoseStack stack,MultiBufferSource out,Entity e,float partial) {
        if (!e.isAlive() || e.isInvisibleTo(mc.player) || e.isSpectator()) return;
        var d=e.getPosition(partial).subtract(focus);
        stack.pushPose();
        try {
            if (section) {
                Vec3 n=SurfaceGrid.normal(face);
                var offset=n.scale(.16);
                stack.translate(offset.x,offset.y,offset.z);
                flatten(stack,.065f,face);
            }
            mc.getEntityRenderDispatcher().render(e,d.x,d.y,d.z,e.getYRot(),partial,stack,out,0xf000f0);
        } finally {
            stack.popPose();
        }
    }

    public void draw(PoseStack stack,MultiBufferSource out,float partial) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null || mc.player!=mc.getCameraEntity()) return;
        Vec3 n=SurfaceGrid.normal(face),v=FoldMap.vertical(face),u=v.cross(n);
        stack.pushPose();
        try {
            float scale=(float)(.105/distance);
            stack.scale(scale,scale,scale);
            stack.translate(-back.x*distance,-back.y*distance,-back.z*distance);
            shade(stack,out);
            if (!section && !around) {
                var space=SurfaceSpace.of(mc.player);
                if (space!=null) {
                    projection(mc,stack,out,partial,u,v,n,frame==null?space:new SurfaceSpace(focus,face));
                    return;
                }
            }
            Vec3 eye=back;
            if (around) {
                var cap=Flat2dCapabilityProvider.existing(mc.player);
                if (cap==null || !SurfaceMotion.wrapping(cap)) return;
                var frame=FoldFrame.sample(mc.player,cap);
                eye=frame.view();
                stack.mulPose(frame.rotation(eye));
                surround(mc,stack,out,eye);
                block(mc,stack,out,support,Vec3.ZERO,0xf000f0,false);
            }
            int x=section?11:8, y=section?7:8;
            Vec3 anchor=Vec3.atCenterOf(support);
            Vec3 shift=section?n.scale(focus.subtract(anchor).dot(n)):Vec3.ZERO;
            if (section) scenery(mc,stack,out,n,u,shift);
            if (!around) for (int i=-x;i<=x;i++) for (int j=-y;j<=y;j++) {
                BlockPos pos=BlockPos.containing(anchor.add(u.scale(i)).add(v.scale(j)));
                int r=Math.max(Math.abs(i),Math.abs(j));
                int light=r>7?0xb000a0:0xf000e0;
                block(mc,stack,out,pos,shift,light,section);
                if (section) liquid(mc,stack,out,pos,n,u,shift);
            }
            if (section) {
                Vec3 span=u.scale(x).add(v.scale(y)).add(n.scale(.5));
                var bounds=new AABB(anchor.subtract(span),anchor.add(span));
                for (var e:mc.level.getEntities(mc.player,bounds))
                    if (e.blockPosition().get(face.getAxis())==support.get(face.getAxis())) actor(mc,stack,out,e,partial);
            }
            actor(mc,stack,out,mc.player,partial);
            if (!around) SurfaceCursor.draw(stack,out,focus,section);
        } finally {
            stack.popPose();
        }
    }
}

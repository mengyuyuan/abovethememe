package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.dayun.FoldMap;
import com.abovethememe.core.dayun.SurfaceSpace;
import com.abovethememe.core.dayun.SurfaceFlow;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.abovethememe.core.dayun.SurfaceGeometry;
import com.abovethememe.network.SurfaceEdges;
import com.abovethememe.entity.DayunFlatEntity;
import com.mojang.math.Axis;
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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;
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

    private record Layer(TextureAtlasSprite sprite,int color) {}
    static final double DISTANCE=8.2;
    private record Cell(FoldMap.Tile tile,List<Layer> layers,SurfaceFlow flow,int creases) {}
    private record Frame(WeakReference<Object> world,long tick,int radius,List<FoldMap.Tile> sheet,List<Cell> cells,
                         Map<BlockPos,List<AABB>> boundary,List<SurfaceEdges.Stroke> cuts) {
        boolean carries(SurfaceGrid.Point point) {
            if (sheet.isEmpty()) return false;
            var root=sheet.get(0);
            if (root.face()!=point.face() || !root.block().equals(point.block())) return false;
            var d=point.world().subtract(root.center());
            return Math.abs(d.dot(SurfaceGrid.normal(point.face())))<1e-5
                    && root.contains(d.dot(root.u()),d.dot(root.v()));
        }
    }
    private static Frame cached;
    static void clear() { cached=null; }

    /** Columns are the local horizontal, vertical and normal axes. */
    private static Quaternionf axes(Vec3 u,Vec3 v,Vec3 n) {
        return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(
                (float)u.x,(float)u.y,(float)u.z,
                (float)v.x,(float)v.y,(float)v.z,
                (float)n.x,(float)n.y,(float)n.z));
    }

    private static int shade(int tint,Direction face) {
        int value=switch (face) {
            case UP -> 255;
            case DOWN -> 165;
            case NORTH,SOUTH -> 224;
            default -> 205;
        };
        return ((tint>>16&255)*value/255<<16)|((tint>>8&255)*value/255<<8)|(tint&255)*value/255;
    }

    // Only the matching side of the block model contributes. A grass block's
    // particle is dirt even when the real, biome-tinted top is in plain sight.
    private static List<Layer> layers(Minecraft mc,FoldMap.Tile tile,RandomSource random) {
        var pos=tile.block();
        var state=mc.level.getBlockState(pos);
        if (state.isAir() || state.getRenderShape()==RenderShape.INVISIBLE) return List.of();
        random.setSeed(pos.asLong());
        var model=mc.getBlockRenderer().getBlockModel(state);
        var side=tile.face();
        var paint=new ArrayList<Layer>(2);
        for (int pass=0;pass<2;pass++) {
            var quads=model.getQuads(state,pass==0?side:null,random);
            for (var quad:quads) {
                if (quad.getDirection()!=side) continue;
                int tint=quad.isTinted()?mc.getBlockColors().getColor(state,mc.level,pos,quad.getTintIndex()):-1;
                var layer=new Layer(quad.getSprite(),shade(tint,side));
                if (!paint.contains(layer)) paint.add(layer);
            }
        }
        if (paint.isEmpty()) paint.add(new Layer(model.getParticleIcon(),shade(-1,side)));
        return paint;
    }

    private static Frame terrain(Minecraft mc,SurfaceGrid.Point point) {
        var level=mc.level;
        long tick=level.getGameTime();
        var last=cached;
        boolean same=last!=null && last.world.get()==level;
        if (same && last.tick==tick && last.carries(point)) return last;
        var geometry=SurfaceGeometry.of(level,null);
        SurfaceGrid.Connections links=edge->FoldBridgeRenderer.cut(edge)?null:SurfaceMotion.neighbor(level,edge);
        var win=mc.getWindow();
        double aspect=win.getWidth()/(double)Math.max(1,win.getHeight());
        double halfHeight=DISTANCE*Math.tan(Math.toRadians(mc.options.fov().get()*.5));
        // Include the diagonals when the character walks at an angle.
        int radius=Math.min(26,Math.max(8,(int)Math.ceil(halfHeight*Math.hypot(1,aspect)+1)));
        var cuts=FoldBridgeRenderer.banks();
        boolean stable=same && last.radius==radius && last.cuts.equals(cuts) && geometry.matches(last.boundary);
        // Within a face, only scroll the projection. Refresh live materials and
        // fluids each tick without running the unfolding search a second time.
        boolean reuse=stable && last.carries(point);
        var tiles=reuse?null:geometry.unfold(point,radius,links,stable?last.sheet:List.of());
        int count=reuse?last.cells.size():tiles.visible().size();
        var cells=new ArrayList<Cell>(count);
        var random=RandomSource.create(42);
        for (int i=0;i<count;i++) {
            var tile=reuse?last.cells.get(i).tile:tiles.visible().get(i);
            var foot=tile.face().getAxis().isHorizontal()?new Vec3(0,-.499,0):Vec3.ZERO;
            var flow=SurfaceFlow.sample(level,new SurfaceGrid.Point(tile.block(),tile.face(),foot),links);
            cells.add(new Cell(tile,layers(mc,tile,random),flow,reuse?last.cells.get(i).creases:geometry.creases(tile)));
        }
        return cached=new Frame(new WeakReference<>(level),tick,radius,reuse?last.sheet:tiles.layout(),cells,
                reuse?last.boundary:geometry.boundary(),cuts);
    }

    // Return coordinates relative to the moving waist, including partial
    // treads. A cut or unconnected part of the backdrop has no block to hit.
    static FoldMap.Tile tileAt(Minecraft mc,SurfaceGrid.Point point,double x,double y) {
        var ground=terrain(mc,point);
        var sheet=ground.sheet;
        if (sheet.isEmpty()) return null;
        var root=sheet.get(0);
        Vec3 d=point.world().subtract(root.center());
        double a=d.dot(root.u()),b=d.dot(root.v());
        for (var cell:ground.cells) if (cell.tile.contains(x+a,y+b)) return cell.tile.shift(-a,-b);
        return null;
    }

    private static void ground(PoseStack stack,MultiBufferSource out,Frame ground) {
        var brush=out.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        for (var cell:ground.cells) {
            var tile=cell.tile;
            Vec3 v=FoldMap.vertical(tile.face()),u=v.cross(SurfaceGrid.normal(tile.face()));
            Vec3 local=tile.center().subtract(Vec3.atCenterOf(tile.block()));
            float z=-.006f;
            for (var layer:cell.layers) {
                var sprite=layer.sprite;
                for (int i=0;i<4;i++) {
                    double dx=tile.halfX()*(i==1||i==2?1:-1),dy=tile.halfY()*(i<2?-1:1);
                    float tx=(float)(.5+local.dot(u)+dx*tile.u().dot(u)+dy*tile.v().dot(u));
                    float ty=(float)(.5-local.dot(v)-dx*tile.u().dot(v)-dy*tile.v().dot(v));
                    DayunFlatRenderer.point(brush,stack.last(),(float)(tile.x()+dx),(float)(tile.y()+dy),z,
                            sprite.getU0()+(sprite.getU1()-sprite.getU0())*tx,
                            sprite.getV0()+(sprite.getV1()-sprite.getV0())*ty,layer.color,255);
                }
                z+=.0001f;
            }
        }
        // Shade the foot of a wall and catch light on a lip. No grid on
        // flat ground and no HUD labels are needed to read the relief.
        var shade=out.getBuffer(RenderType.entityTranslucent(WHITE));
        for (var cell:ground.cells) {
            if (cell.creases==0) continue;
            var t=cell.tile;
            for (int i=0;i<4;i++) {
                if ((cell.creases&(17<<i))==0) continue;
                boolean inner=(cell.creases&(1<<i))!=0;
                int dx=i==0?1:i==1?-1:0,dy=i==2?1:i==3?-1:0;
                double x=t.x()+dx*t.halfX(),y=t.y()+dy*t.halfY();
                double width=Math.min(inner?.14:.065,dx==0?t.halfY():t.halfX());
                for (int k=0;k<4;k++) {
                    int side=k==1||k==2?1:-1;
                    double inset=k<2?0:width;
                    DayunFlatRenderer.point(shade,stack.last(),(float)(x-side*dy*t.halfX()-dx*inset),
                            (float)(y+side*dx*t.halfY()-dy*inset),
                            .001f,.5f,.5f,inner?0x100f17:0xfff8dd,k<2?(inner?85:50):0);
                }
            }
        }
    }

    private void film(Minecraft mc,PoseStack stack,MultiBufferSource out,Cell cell) {
        var flow=cell.flow;
        var tile=cell.tile;
        var atlas=mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        String fluid=flow.lava()?"lava":"water";
        Vec3 velocity=flow.velocity().normalize();
        boolean moving=velocity.lengthSqr()>.001;
        var sprite=atlas.apply(ResourceLocation.fromNamespaceAndPath("minecraft","block/"+fluid+(moving?"_flow":"_still")));
        int color=flow.lava()?0xffffff:BiomeColors.getAverageWaterColor(mc.level,tile.block().relative(tile.face()));
        double across=velocity.dot(tile.u()),up=velocity.dot(tile.v());
        var brush=out.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        for (int i=0;i<4;i++) {
            double x=tile.halfX()*(i==1||i==2?1:-1),y=tile.halfY()*(i<2?-1:1);
            if (tile.face().getAxis().isHorizontal()) {
                double limit=tile.block().getY()+flow.height()-tile.center().y;
                if (tile.u().y!=0) x=tile.u().y*Math.max(-tile.halfX(),Math.min(x*tile.u().y,limit));
                if (tile.v().y!=0) y=tile.v().y*Math.max(-tile.halfY(),Math.min(y*tile.v().y,limit));
            }
            float texX=(float)(.5+(moving?(-up*x+across*y)*.5:x));
            float texY=(float)(.5+(moving?(across*x+up*y)*.5:-y));
            DayunFlatRenderer.point(brush,stack.last(),(float)(tile.x()+x),(float)(tile.y()+y),.008f,
                    sprite.getU0()+(sprite.getU1()-sprite.getU0())*texX,
                    sprite.getV0()+(sprite.getV1()-sprite.getV0())*texY,color,flow.lava()?238:168);
        }
    }

    /** A real switch on the adjoining face is flattened with its original
     * wall, even if that wall is perpendicular to the camera. Draw only the
     * switch under the paper. Its indicator sits just beyond the shoulder. */
    private void controls(Minecraft mc,PoseStack stack,MultiBufferSource out,Vec3 u,Vec3 v,Vec3 n) {
        if (frame==null) return;
        var ground=terrain(mc,frame.point());
        if (ground.sheet.isEmpty()) return;
        var scroll=ground.sheet.get(0).center().subtract(focus);
        java.util.HashSet<BlockPos> used=null;
        for (var cell:ground.cells) {
            var tile=cell.tile;
            if (Math.abs(tile.x())>2.5 || Math.abs(tile.y())>2.5) continue;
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
            var delta=Vec3.atCenterOf(tile.block()).subtract(tile.center());
            if (!tile.contains(tile.x()+delta.dot(tile.u()),tile.y()+delta.dot(tile.v()))) continue;
            if (used==null) used=new java.util.HashSet<>();
            if (!used.add(pos)) continue;
            var center=scroll.add(u.scale(tile.x()+delta.dot(tile.u()))).add(v.scale(tile.y()+delta.dot(tile.v())));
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
        Vec3 top=frame==null?Flat2dView.surfaceUp(cap):frame.head();
        // The player's transported axes always span screen right and up.
        // Blocks, entities, player and cursor all pass through this one transform.
        stack.mulPose(axes(top.cross(n),top,n).conjugate());
        // All billboards, the pointer and the live blocks use the same plane.
        // Only a small depth bias orders opaque surfaces, liquids and actors.
        var point=frame==null?SurfaceMotion.pose(mc.player,cap).point(support,face):frame.point();
        var ground=terrain(mc,point);
        if (!ground.sheet.isEmpty()) {
            var scroll=ground.sheet.get(0).center().subtract(focus);
            stack.pushPose();
            try {
                stack.mulPose(axes(u,v,n));
                stack.translate(scroll.dot(u),scroll.dot(v),0);
                // Lighting belongs to each real face. Walking diagonally
                // must not rotate the sun over the entire unfolded map.
                stack.last().normal().identity();
                ground(stack,out,ground);
                for (var cell:ground.cells) if (cell.flow.wet()) film(mc,stack,out,cell);
            } finally {
                stack.popPose();
            }
        }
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
        for (var e:mc.level.getEntities(mc.player,space.column(ground.radius))) {
            if (e==mc.player.getVehicle()) continue;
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
        if (mc.player.getVehicle() instanceof DayunFlatEntity truck && Flat2dView.driving(truck)) {
            // Keep the roof, cab and seated player in a single screen frame.
            // The actual truck still rotates around the block for observers.
            stack.pushPose();
            try {
                stack.mulPose(axes(top.cross(n),top,n));
                stack.mulPose(Axis.XP.rotationDegrees(90));
                DayunPlane.draw(Direction.UP,truck.screenYaw(),false,false,true,truck.tickCount+partial,stack,out,truck,partial);
                var offset=focus.subtract(truck.getPosition(partial));
                stack.translate(offset.x,offset.y,offset.z);
                actor(mc,stack,out,mc.player,partial);
            } finally {
                stack.popPose();
            }
            return;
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
                var space=frame!=null?new SurfaceSpace(focus,face):SurfaceSpace.of(mc.player);
                if (space!=null) {
                    projection(mc,stack,out,partial,u,v,n,space);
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

package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.BrushTraces.Mark;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Locate the visible writing surface without placing blocks or loading terrain. */
final class InkGround {
    private InkGround() {}

    record Site(Vec3 at, Vec3 along, boolean water) {}
    private static final Vec3 EAST=new Vec3(1,0,0), SOUTH=new Vec3(0,0,1);
    private static final Direction[] FACES={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};

    static Site locate(Mark mark) {
        BlockPos at=mark.pos();
        var world=Minecraft.getInstance().level;
        if(world!=null && world.hasChunkAt(at)) {
            boolean floor=mark.entry().categoryName().equals("EXPLOSION") ||
                    mark.entry().categoryName().equals("DEATH");
            if(!floor && world.getBlockState(at).isAir() && world.getFluidState(at.below()).isEmpty()) {
                // Prefer the wall receiving the stroke; don't bridge unloaded chunk borders.
                for(var face:FACES) {
                    BlockPos beside=at.relative(face);
                    if(!world.hasChunkAt(beside)) continue;
                    var block=world.getBlockState(beside);
                    if(block.isFaceSturdy(world,beside,face.getOpposite()))
                        return new Site(Vec3.atCenterOf(at).add(face.getStepX()*.478,0,face.getStepZ()*.478),
                                face.getStepX()!=0?SOUTH:EAST,false);
                }
            }
            for(int i=0;i<=6;i++) {
                BlockPos pos=at.below(i);
                if(world.isOutsideBuildHeight(pos)) break;
                var block=world.getBlockState(pos);
                var fluid=block.getFluidState();
                if(!fluid.isEmpty() && block.getCollisionShape(world,pos).isEmpty())
                    return new Site(new Vec3(pos.getX()+.5,pos.getY()+fluid.getHeight(world,pos)+.014,pos.getZ()+.5),EAST,true);
                if(block.isAir()) continue;
                var shape=block.getCollisionShape(world,pos);
                if(shape.isEmpty()) continue;
                return new Site(new Vec3(pos.getX()+.5,pos.getY()+shape.max(Direction.Axis.Y)+.016,pos.getZ()+.5),EAST,false);
            }
        }
        return new Site(Vec3.atCenterOf(at),EAST,false);
    }

    static void mark(ThreadCanvas c,Mark m,Site site,Vec3 at,float x,float y,int w,int h,float depth,float a,float age) {
        if (site.water && m.body()<0) {
            float cycle=AnomalyHud.reduced()?.45f:(age*.36f)%1;
            float lastX=0,lastY=0;
            boolean prev=false;
            for(int i=0;i<=20;i++) {
                float angle=i*.3141593f,span=.17f+cycle*.43f;
                var pt=ThreadMesh.project(at.add(span*cos(angle),0,span*sin(angle)),w,h);
                if(pt==null || pt.z<.55f) { prev=false;continue; }
                if(prev) c.line(lastX,lastY,pt.x,pt.y,.75f,JADE,a*.72f*(1-cycle));
                lastX=pt.x;lastY=pt.y;prev=true;
            }
        }
        if(m.body()<0 && !site.water && !m.entry().categoryName().equals("EXPLOSION")) {
            var l=ThreadMesh.project(at.add(site.along.scale(-.34)),w,h);
            var r=ThreadMesh.project(at.add(site.along.scale(.34)),w,h);
            if(l!=null && r!=null && l.z>.55f && r.z>.55f) {
                c.fade(l.x,l.y,x,y,.8f,PALE,0,a*.74f);
                c.fade(x,y,r.x,r.y,.8f,GOLDLIGHT,a*.74f,0);
            }
        }
        boolean burn=m.entry().categoryName().equals("EXPLOSION");
        boolean death=m.entry().categoryName().equals("DEATH");
        if(!burn && !death) return;
        float r=clamp(h*.32f/depth,4,26);
        if(burn) {
            // The arc stays on the floor as the camera turns. Omit spans cut by the near plane.
            float ex=0,ey=0;
            boolean prev=false;
            for(int i=0;i<=21;i++) {
                float f=i*6.283185f/21, rough=hash(m.id()+i%21);
                double radius=.36+.13*rough;
                var point=ThreadMesh.project(at.add(radius*cos(f),0,radius*sin(f)),w,h);
                if(point==null || point.z<.50f) { prev=false; continue; }
                if(prev && rough>.17f) {
                    c.line(ex,ey,point.x,point.y,1.2f+rough*1.45f,0x241b1b,a*.8f);
                    c.fade(ex,ey-.5f,point.x,point.y-.5f,.56f,0xf1ad72,a*.75f,0);
                    if(rough>.66f) c.fade(ex,ey,x,y,.81f,0x2a1a15,a*.77f,0);
                }
                ex=point.x;ey=point.y;prev=true;
            }
        } else {
            float dry=AnomalyHud.reduced()?1:smooth(age/4);
            c.glow(x,y,r,0x2a1924,.48f*a);
            for(int i=0;i<9;i++) {
                float k=hash(m.id()+i*3);
                float dx=(k-.5f)*r*1.5f,dz=hash(i+413)*r*.37f;
                dot(c,x+dx,y+dz-dry*2*k,(.7f+2*k)*(1-dry*.52f),i%3==0?0xc88870:0x422132,a*(1-dry*.39f));
            }
        }
    }
}

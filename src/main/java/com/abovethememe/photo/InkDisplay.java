package com.abovethememe.photo;

import com.abovethememe.client.vfx.DynamicCalligraphyTextCache;
import com.abovethememe.client.vfx.PhotoBrushVfx;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.nbt.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** One playhead, three surfaces. The same elapsed time always generates the same visible particles. */
final class InkDisplay {
    private final CompoundTag packet;
    private final ListTag ink;
    private final double time;
    final Vec3 eye,forward,right,up;
    private final PoseStack pose;
    private final MultiBufferSource out;
    private final boolean world,wall;
    private final double sx,sy,cx,cy;

    private InkDisplay(CompoundTag packet,double time,Vec3 eye,Vec3 forward,Vec3 right,PoseStack pose,
                       MultiBufferSource out,GuiGraphics gui,int cx,int cy) {
        this.packet=packet;
        this.ink=packet.getList(PhotoInk.INK,10);
        this.time=time;
        this.eye=eye;
        this.forward=forward;
        this.right=right;
        this.up=right.cross(forward);
        this.pose=pose;
        this.out=out;
        this.cx=cx;
        this.cy=cy;
        world=packet.getBoolean("Inside");
        wall=!world && gui==null;
        double tangent=Math.max(.1,packet.getDouble("Tangent"));
        sx=(wall?.45:117)/(tangent*Math.max(.1,packet.getDouble("Aspect")));
        sy=(wall?.253125:66)/tangent;
    }
    static void world(CompoundTag packet,double time,Vec3 eye,PoseStack pose,boolean sky) {
        var mc=Minecraft.getInstance();
        var camera=mc.gameRenderer.getMainCamera();
        var buffer=mc.renderBuffers().bufferSource();
        var projection=new InkDisplay(packet,time,eye,Vec3.directionFromRotation(camera.getXRot(),camera.getYRot()),
                Vec3.directionFromRotation(0,camera.getYRot()+90),pose,buffer,null,0,0);
        projection.draw(sky);
        if (!sky) buffer.endBatch();
    }
    static void project(CompoundTag packet,double time,Vec3 eye,Vec3 aim,Vec3 right,PoseStack pose,
                        MultiBufferSource out,GuiGraphics gui,int cx,int cy) {
        if (!packet.contains(PhotoInk.INK) && !packet.contains(PhotoBlade.KEY)) return;
        new InkDisplay(packet,time,eye,aim,right,pose,out,gui,cx,cy).draw(false);
        if (gui!=null) gui.flush();
    }
    static Vec3 at(CompoundTag r) { return new Vec3(r.getDouble("X"),r.getDouble("Y"),r.getDouble("Z")); }
    private static Vec3 delta(CompoundTag r) { return new Vec3(r.getFloat("HX"),r.getFloat("HY"),r.getFloat("HZ")); }
    private double age(CompoundTag r) { return time-r.getInt("T")+r.getInt("Age"); }
    private CompoundTag paired(CompoundTag r,String kind) {
        for (var raw:ink) {
            var next=(CompoundTag)raw;
            if (kind.equals(next.getString("Cue")) && next.getInt("Take")==r.getInt("Take")
                    && Objects.equals(r.get("Author"),next.get("Author")) && next.getLong("Cast")==r.getLong("Cast")
                    && age(next)>=0) return next;
        }
        return null;
    }
    Vec3 body(CompoundTag r,String field,double height,Vec3 fallback) {
        if (!r.hasUUID(field)) return fallback;
        UUID who=r.getUUID(field);
        for (var t:packet.getList("Poses",10)) {
            var row=(CompoundTag)t;
            if (!row.hasUUID("Key") || !row.contains("Moment") || PhotoRide.take(row)!=r.getInt("Take")
                    || !who.equals(PhotoRide.key(row))) continue;
            var e=wall?null:Viewer.figure(row.getUUID("Key"));
            if (e!=null) return e.position().add(0,height*e.getBbHeight(),0);
            return at(row).add(0,height*row.getFloat("Height"),0);
        }
        return fallback;
    }
    private void draw(boolean sky) {
        var fx=world?new PhotoBrushVfx(time):null;
        for (Tag raw:ink) {
            var row=(CompoundTag)raw;
            String phase=row.getString("Cue");
            if (sky && !"Dragon".equals(phase)) continue;
            int span=row.getInt("Span");
            double elapsed=age(row);
            if (time<row.getInt("T") || elapsed<0 ||
                    ("Prison".equals(phase)?time>=row.getInt("Stop"):elapsed>=span)) continue;
            var point=at(row);
            long seed=row.getLong("Pattern");
            float radius=Mth.clamp(row.getFloat("A"),1.5f,6.5f);
            double u=elapsed/span;
            switch (phase) {
                case "Prison","Ripple" -> {
                    if (!row.hasUUID("Actor")) continue;
                    var actor=row.getUUID("Actor");
                    var id=new UUID(actor.getMostSignificantBits()^row.getInt("Take"),actor.getLeastSignificantBits());
                    if ("Prison".equals(phase)) {
                        if (world) fx.cage(id,seed,point,radius,elapsed);
                        else cube(point,radius,elapsed);
                    } else if (world) fx.hit(id,seed,point.add(delta(row)),elapsed);
                    else if (paired(row,"Prison")!=null) ripple(point.add(delta(row)),delta(row),radius,u);
                }
                case "Dragon" -> {
                    var impact=paired(row,"Ground");
                    var target=impact==null?body(row,"Actor",.4,point):at(impact);
                    double since=impact!=null?age(impact):elapsed-34;
                    if (world) fx.dragon(target,seed,elapsed,span,since);
                    else PhotoBrushVfx.projectedDragon(target,(float)(since>=0?.52+since/span:Math.min(.514,u)),seed,this::line);
                }
                case "Ground" -> {
                    float range=Mth.clamp(row.getFloat("A"),8,26);
                    if (world) fx.ground(packet.getUUID("Id"),row.getInt("Take"),point,seed,range,elapsed,span);
                    else ground(point,range,seed,u);
                }
                case "Write" -> write(row,point,elapsed,span);
                case "Ash","SkyAsh","BlockAsh" -> ashes(row,point,u,seed);
                case "Bloom","Rise" -> life(row,point,u,seed);
            }
        }
        if (!sky && packet.contains(PhotoBlade.KEY)) BladeDisplay.draw(this,packet.getList(PhotoBlade.KEY,10),time);
        if (world) fx.draw(pose,eye,sky);
    }
    private static double smooth(double t) {
        t=Mth.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    private Vec3 project(Vec3 p) {
        Vec3 d=p.subtract(eye);
        if (world) return d;
        double z=d.dot(forward);
        if (z<.4) return null;
        double x=d.dot(right)*sx/z,y=d.dot(up)*sy/z;
        if (wall) return Math.abs(x)>.45 || Math.abs(y)>.253125?null:new Vec3(-x,y,-.058);
        return new Vec3(cx+x,cy-y,246);
    }
    private void corner(VertexConsumer v,Vec3 p,int color) {
        PhotoClient.ink(v,pose,(float)p.x,(float)p.y,(float)p.z,color);
    }
    private void quad(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int rgb,double opacity) {
        if (opacity<.005) return;
        a=project(a); b=project(b); c=project(c); d=project(d);
        if (a==null || b==null || c==null || d==null) return;
        int color=(int)Math.round(Math.min(1,opacity)*255)<<24 | (rgb&0xffffff);
        var v=out.getBuffer(RenderType.debugQuads());
        corner(v,a,color); corner(v,b,color); corner(v,c,color); corner(v,d,color);
    }
    void line(Vec3 a,Vec3 b,double width,int rgb,double opacity) {
        var dir=b.subtract(a);
        if (dir.lengthSqr()<1.e-10 || opacity<.005) return;
        var side=dir.cross(a.subtract(eye)).normalize().scale(width);
        quad(a.subtract(side),a.add(side),b.add(side),b.subtract(side),rgb,opacity);
    }
    void mote(Vec3 point,double size,int rgb,double alpha) {
        var x=right.scale(size);
        var y=up.scale(size);
        quad(point.subtract(x).add(y),point.add(x).add(y),point.add(x).subtract(y),point.subtract(x).subtract(y),rgb,alpha);
    }
    private void tex(VertexConsumer v,Vec3 p,float u,float w,int color) {
        PhotoClient.weather(v,pose,(float)p.x,(float)p.y,(float)p.z,u,w,color,LightTexture.FULL_BRIGHT);
    }
    void sheet(net.minecraft.resources.ResourceLocation image,Vec3 at,Vec3 x,Vec3 y,double opacity) {
        var a=project(at.subtract(x).add(y));
        var b=project(at.add(x).add(y));
        var c=project(at.add(x).subtract(y));
        var d=project(at.subtract(x).subtract(y));
        if (a==null || b==null || c==null || d==null) return;
        var v=out.getBuffer(RenderType.entityTranslucent(image));
        int color=(int)Math.round(255*opacity)<<24 | 0xffffff;
        tex(v,a,0,0,color); tex(v,b,1,0,color); tex(v,c,1,1,color); tex(v,d,0,1,color);
    }
    private void label(String text,Vec3 where,Vec3 across,Vec3 vertical,float progress,double alpha) {
        var entry=DynamicCalligraphyTextCache.getOrCreate(text);
        if (entry==null || progress<=0) return;
        var x=across.scale(.52*entry.aspectRatio());
        var y=vertical.scale(.52);
        var left=where.subtract(x); var end=left.add(x.scale(progress*2));
        Vec3 a=project(left.add(y)),b=project(end.add(y)),c=project(end.subtract(y)),d=project(left.subtract(y));
        if (a==null || b==null || c==null || d==null) return;
        int tint=(int)Math.round(255*alpha)<<24 | 0xfff5e1;
        var v=out.getBuffer(RenderType.entityTranslucent(entry.location()));
        var shadow=world?right.scale(.022).subtract(up.scale(.027)).add(forward.scale(.012)):
                wall?new Vec3(-.001,-.001,0):new Vec3(.6,.75,0);
        int ink=(int)Math.round(218*alpha)<<24 | 0x241b2f;
        tex(v,a.add(shadow),0,0,ink); tex(v,b.add(shadow),progress,0,ink);
        tex(v,c.add(shadow),progress,1,ink); tex(v,d.add(shadow),0,1,ink);
        tex(v,a,0,0,tint); tex(v,b,progress,0,tint); tex(v,c,progress,1,tint); tex(v,d,0,1,tint);
        if (progress<1) mote(end.add(y.scale(Math.sin(14*progress)*.28)),.045,0xffdda4,alpha);
    }
    private void write(CompoundTag row,Vec3 p,double elapsed,int span) {
        int ticks=row.getInt("Strokes");
        float progress=(float)Math.min(1,elapsed/ticks);
        double surge=Mth.clamp((elapsed-ticks)/Math.max(1,span-ticks),0,1);
        String label=row.getString("Label");
        boolean sky=label.startsWith("天穹 ");
        var axis=new Vec3(row.getFloat("A"),row.getFloat("B"),row.getFloat("C")).normalize();
        var x=axis.cross(new Vec3(0,1,0)).normalize();
        if (x.lengthSqr()<.5) x=right;
        var y=x.cross(axis).normalize();
        var start=p.add(axis.scale(sky?21.85:.7)).add(y.scale(sky?2.4:1.85));
        if (eye.subtract(start).dot(axis)>0) x=x.scale(-1);
        double walk=sky?0:smooth((surge-.22)/.78);
        var end=body(row,"Actor",.55,start.add(axis.scale(3.8)));
        var center=start.lerp(end,walk).add(y.scale(Math.sin(Math.PI*walk)*.38));
        double size=(sky?4.6:label.isBlank()?.88:1.45)*(1-.52*walk);
        double opacity=1-smooth((surge-.45)/.55);
        if (!label.isBlank()) label(label,center,x.scale(size),y.scale(size),progress,opacity);
        else {
            var tip=PhotoBrushVfx.script(row.getString("Rune"),center,x.scale(size),y.scale(size),progress,opacity,this::line);
            if (progress<1) mote(tip,.042,0xffedc7,.95);
        }
    }

    private void ashes(CompoundTag row,Vec3 p,double u,long seed) {
        boolean sky="SkyAsh".equals(row.getString("Cue")),block="BlockAsh".equals(row.getString("Cue"));
        Vec3 source=block || sky?p:body(row,"Actor",0,p);
        Vec3 tip=p.add(delta(row));
        if (row.hasUUID("Author")) {
            var author=body(row,"Author",.72,null);
            if (author!=null) tip=author.add(p.subtract(author).normalize().scale(.73));
        }
        double w=sky?42:block?1:Mth.clamp(row.getFloat("A"),.35,10);
        double h=sky?5:block?1:Mth.clamp(row.getFloat("B"),.45,16);
        if (block) source=p.add(0,-.5,0);
        int count=world && eye.distanceToSqr(p)<64*64?(sky?220:block?58:126):32;
        var random=new Random(seed);
        for (int i=0;i<count;i++) {
            double x=random.nextDouble()-.5,y=random.nextDouble(),z=random.nextDouble()-.5;
            double curve=random.nextDouble()*2-1;
            double v=(u-(1-y)*.5-random.nextDouble()*.08)/.41;
            if (v<0 || v>1) continue;
            var point=source.add(w*x,y*h,w*z);
            double arc=Math.sin(Math.PI*v);
            var pos=point.lerp(tip,v*v).add(arc*curve,arc*(.72+Math.abs(curve)),arc*Math.cos(7*curve));
            double s=(sky?.07:.014)*(1+Math.abs(curve))*(1-.65*v);
            if (i%5==0) mote(pos,s*1.6,0xffdfac,arc*.51);
            mote(pos,s,i%3==0?0xffeddb:0x332e38,Math.min(1,arc*4));
            if (v>.54) line(pos,pos.lerp(tip,.12),s*.46,0xe8d6bf,arc*.66);
        }
    }
    private void life(CompoundTag row,Vec3 base,double u,long seed) {
        boolean rise="Rise".equals(row.getString("Cue"));
        Vec3 center=rise?body(row,"Actor",0,base):base;
        double w=Mth.clamp(row.getFloat("A"),.4,4),h=Mth.clamp(row.getFloat("B"),.6,5);
        double alpha=(1-smooth((u-.72)/.28))*smooth(u*9);
        var random=new Random(seed);
        int stems=world && eye.distanceToSqr(base)<32*32?11:5;
        for (int i=0;i<stems;i++) {
            double a=i*2.39996,offset=random.nextDouble(),reach=smooth(u*1.85-offset*.7);
            double x=Math.cos(a),z=Math.sin(a);
            double rad=w*(.42+offset*.23);
            var dir=new Vec3(x,0,z);
            var side=new Vec3(-z,0,x);
            var start=center.add(dir.scale(rad)).add(0,.025,0);
            if (!rise) {
                Vec3 previous=start;
                for (int j=1;j<=8;j++) {
                    double s=reach*j/8;
                    Vec3 point=start.add(side.scale(Math.sin(s*3.5+a)*s*.32))
                            .add(dir.scale(s*s*.33)).add(0,h*(.4+offset*.52)*s,0);
                    line(previous,point,.016*(1-.6*s),0x5fce76,alpha);
                    if (j%2==0 && s>.16) {
                        Vec3 leaf=side.scale((j%4==0?1:-1)*s*.29);
                        Vec3 middle=point.add(leaf.scale(.52)).add(0,s*.08,0);
                        quad(point,middle.add(0,.064*s,0),point.add(leaf).add(0,.16*s,0),
                                middle.add(0,-.052*s,0),j%4==0?0xb5f16b:0x48e898,alpha*.91);
                    }
                    previous=point;
                }
                mote(previous,.023,0xd7ffa7,alpha*reach);
            }
            for (int j=0;j<5;j++) {
                double t=(u*(rise?1.5:1)+offset+j*.2)%1;
                var at=center.add(dir.scale(rad*(1-.42*t))).add(side.scale(Math.sin(t*7+a)*.14)).add(0,t*h*1.3,0);
                double k=alpha*Math.sin(t*Math.PI);
                mote(at,.034,0x6bffac,k*.36);
                mote(at,.012,0xe4ffc8,k);
            }
        }
        if (rise) {
            var point=center.add(0,h*u,0);
            ring(point,new Vec3(1,0,0),new Vec3(0,0,1),w*.68,.015,0x9fffbc,alpha);
        }
    }
    private void ring(Vec3 point,Vec3 x,Vec3 y,double radius,double width,int color,double alpha) {
        Vec3 last=point.add(x.scale(radius));
        for (int i=1;i<=36;i++) {
            double theta=i*Math.PI/18;
            Vec3 next=point.add(x.scale(Math.cos(theta)*radius)).add(y.scale(Math.sin(theta)*radius));
            line(last,next,width,color,alpha);
            last=next;
        }
    }
    private void cube(Vec3 point,double radius,double age) {
        Vec3 center=point.add(0,radius,0);
        double edge=radius+Math.pow(1-Math.min(age/7.6,1),3)*4.2;
        for (int k=0;k<8;k++) {
            var a=center.add((k&1)==0?-edge:edge,(k&2)==0?-edge:edge,(k&4)==0?-edge:edge);
            for (int axis=1;axis<=4;axis*=2) if ((k&axis)==0) {
                var b=a.add(axis==1?edge*2:0,axis==2?edge*2:0,axis==4?edge*2:0);
                line(a,b,.04,0x9974fc,.38);
                line(a,b,.015,0xe4dbff,.94);
            }
        }
    }
    private void ripple(Vec3 point,Vec3 hit,double radius,double u) {
        boolean faceX=Math.abs(hit.x)>radius-.02,faceZ=Math.abs(hit.z)>radius-.02;
        var x=faceX?new Vec3(0,0,1):new Vec3(1,0,0);
        var y=faceX || faceZ?new Vec3(0,1,0):new Vec3(0,0,1);
        ring(point,x,y,Math.sqrt(u)*radius*.74,.031,0xe2ceff,1-u);
    }
    private void ground(Vec3 at,float radius,long seed,double u) {
        var random=new Random(seed);
        for (int i=0;i<10;i++) {
            double angle=(i+random.nextDouble()*.45)*Math.PI/5;
            Vec3 old=at;
            for (int k=0;k<32 && k<42*u;k++) {
                double a=angle+(random.nextDouble()-.5)*1.4;
                Vec3 next=old.add(Math.cos(a)*radius/32,0,Math.sin(a)*radius/32);
                line(old,next,.042,0x5e87ff,1-u);
                line(old,next,.019,0xd1faff,1-u);
                old=next;
            }
        }
    }
}

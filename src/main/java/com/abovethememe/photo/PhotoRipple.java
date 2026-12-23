package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** Marks on the emulsion and their larger counterparts on the inside. */
final class PhotoRipple {
    private static final Minecraft mc=Minecraft.getInstance();
    static void hear(CompoundTag n,CompoundTag last) {
        if (mc.player==null || !n.getBoolean("Inside") || n.getBoolean("Lost")) return;
        if (n.contains("TouchAge") && (!last.contains("TouchAge") || n.getInt("TouchAge")<last.getInt("TouchAge")))
            mc.player.playSound(SoundEvents.WOODEN_TRAPDOOR_CLOSE,.41f,n.contains("Shake")?.54f:.77f);
        if (n.getBoolean("Inverted")!=last.getBoolean("Inverted"))
            mc.player.playSound(SoundEvents.BOOK_PAGE_TURN,.58f,.55f);
        if (n.getBoolean("Soaked") && (!last.getBoolean("Soaked") || mc.player.tickCount%18<2))
            mc.player.playSound(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER,.45f,.86f+mc.player.getRandom().nextFloat()*.36f);
    }

    private static void vertex(VertexConsumer v,PoseStack pose,Vec3 p,int color) {
        PhotoClient.ink(v,pose,(float)p.x,(float)p.y,(float)p.z,color);
    }
    private static void band(VertexConsumer v,PoseStack pose,Vec3 from,Vec3 to,Vec3 width,int color,int end) {
        vertex(v,pose,from.subtract(width),color);
        vertex(v,pose,from.add(width),color);
        vertex(v,pose,to.add(width),end);
        vertex(v,pose,to.subtract(width),end);
    }
    private static void ring(VertexConsumer v,PoseStack pose,Vec3 center,double radius,double width,int color,boolean flat) {
        if (radius<=width) return;
        Vec3 last=new Vec3(1,0,0);
        for (int i=1;i<=40;i++) {
            double r=i*Math.PI/20;
            Vec3 next=flat?new Vec3(Math.cos(r),0,Math.sin(r)):new Vec3(Math.cos(r),Math.sin(r),0);
            vertex(v,pose,center.add(last.scale(radius-width)),color);
            vertex(v,pose,center.add(last.scale(radius)),color);
            vertex(v,pose,center.add(next.scale(radius)),color);
            vertex(v,pose,center.add(next.scale(radius-width)),color);
            last=next;
        }
    }
    private static double fraction(double a) { return a-Math.floor(a); }

    static void paper(CompoundTag n,PoseStack pose,MultiBufferSource out,double seconds) {
        var v=out.getBuffer(RenderType.debugQuads());
        PhotoClient.strip(v,pose,-.468f,-.268f,-.45f,.268f,236,255);
        PhotoClient.strip(v,pose,.45f,-.268f,.468f,.268f,239,255);
        PhotoClient.strip(v,pose,-.45f,.253f,.45f,.268f,242,255);
        PhotoClient.strip(v,pose,-.468f,-.309f,.468f,-.253f,236,255);
        if (n==null) return;
        int pulse=n.getInt("Dent");
        if (pulse>0) {
            double t=(12-pulse)/12.0;
            ring(v,pose,new Vec3(0,-.04,-.068),.02+.17*t,.005,(int)(230*(1-t))<<24|0xfff0b9,false);
        }
        if (n.getBoolean("Creased")) {
            band(v,pose,new Vec3(0,-.309,-.075),new Vec3(0,.268,-.075),new Vec3(.007,0,0),0xaf54483c,0x71635849);
            band(v,pose,new Vec3(.005,-.309,-.077),new Vec3(.005,.268,-.077),new Vec3(.003,0,0),0xfff9efd9,0xd8fff5d4);
        }
        var sky=PhotoSky.sample(n,n.getInt("Time"));
        if (!n.getBoolean("Soaked") && (sky==null || sky.rain()<.15 || n.getInt(PhotoWeather.GRID)!=1)) return;
        for (int i=0;i<6;i++) {
            double t=fraction(seconds*(.58+i*.076)+i*.43);
            double x=.86*(fraction(i*.618+.2)-.5);
            double y=-.31-.29*t*t*t;
            var pt=new Vec3(x,y,-.018);
            band(v,pose,pt,pt.add(0,.01+.041*t*t,0),new Vec3(.0034,0,0),0xe0b5eaff,0x18c5f7ff);
            band(v,pose,pt,pt.add(0,.008,0),new Vec3(.0015,0,0),0xcfffffff,0x4effffff);
        }
    }

    private static Vec3 at(CompoundTag n,String prefix,Vec3 eye) {
        return new Vec3(n.getDouble(prefix+"X"),n.getDouble(prefix+"Y"),n.getDouble(prefix+"Z")).subtract(eye);
    }

    // Only the face and hat on the already known player skin. No webcam, game
    // capture, equipment, inventory or textures sent over the connection.
    static void peek(CompoundTag n,PoseStack pose,Vec3 eye) {
        if (!n.hasUUID("Peeking") || !n.contains("EdgeX") || n.getBoolean("Lost") || PhotoView.active()) return;
        var center=at(n,"Edge",eye).add(0,1.33,0);
        if (center.lengthSqr()>900) return;
        var face=PhotoClient.face(n.getUUID("Peeking"));
        if (face==null) return;
        var out=mc.renderBuffers().bufferSource();
        var layer=RenderType.entityTranslucent(face);
        var v=out.getBuffer(layer);
        float yaw=n.getFloat("EdgeYaw");
        double side=center.dot(Vec3.directionFromRotation(0,yaw+90));
        double sign=center.dot(Vec3.directionFromRotation(0,yaw))<0?-1:1;
        pose.pushPose();
        try {
            pose.translate(center.x,center.y,center.z);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            // A glass-like reflection close to the paper, with the outer hat
            // slightly in front. The looker moves relative to the return image.
            float shift=(float)(.075*Math.tanh(side*.35));
            float offset=(float)(.15*Math.sin(Math.toRadians(n.getFloat("PeekPitch")))+.024*Math.sin(mc.player.tickCount*.07));
            for (int layerIndex=0;layerIndex<2;layerIndex++) {
                float z=(float)(-sign*(.018+.006*layerIndex));
                float scale=1+layerIndex*.055f;
                float u=(8+layerIndex*32)/64f;
                for (int i=0;i<4;i++) {
                    boolean low=i<2,west=i==0 || i==3;
                    float x=(float)((west?1:-1)*.71*scale*sign)+shift;
                    float y=(low?-.46f:.46f);
                    PhotoClient.weather(v,pose,x,y,z,u+(west?0:.125f),(.1875f-(y+offset)*.083f/scale),
                            layerIndex==0?0xe2fff4e1:0xf4fffdf1,0xf000f0);
                }
            }
        } finally { pose.popPose(); }
        out.endBatch(layer);
    }

    static void studio(CompoundTag n,PoseStack pose,Vec3 eye,MultiBufferSource out,float partial) {
        if (!n.getBoolean("Inside") || n.getBoolean("Lost") || mc.player==null ||
                !n.contains("TapX") && !n.contains("FoldLX") && !n.contains("InkAX") && !n.getBoolean("Soaked")
                && !n.getBoolean("Inverted")) return;
        var layer=RenderType.debugQuads();
        var v=out.getBuffer(layer);
        double t=mc.player.tickCount+partial;
        float yaw=mc.gameRenderer.getMainCamera().getYRot();
        Vec3 right=Vec3.directionFromRotation(0,yaw+90);
        if (n.contains("TapX")) {
            double age=Math.min(24,n.getInt("TouchAge")+Viewer.sinceClock());
            var pos=at(n,"Tap",eye);
            pose.pushPose();
            pose.translate(pos.x,pos.y,pos.z);
            pose.mulPose(Axis.YP.rotationDegrees(-n.getFloat("EdgeYaw")));
            for (int i=0;i<3;i++) {
                double phase=(age-3*i)/24;
                if (phase<0) continue;
                int alpha=(int)(210*(1-phase));
                ring(v,pose,Vec3.ZERO,4*Math.sqrt(phase),.038*(1-phase),alpha<<24|0xffefc2,false);
            }
            pose.popPose();
        }
        if (n.contains("InkAX")) {
            var a=at(n,"InkA",eye);
            var b=at(n,"InkB",eye);
            Vec3 line=b.subtract(a);
            Vec3 side=line.cross(a).normalize();
            if (side.lengthSqr()<.01) side=right;
            for (int i=0;i<24;i++) {
                double x=i/24.0;
                var p=a.add(line.scale(x));
                var q=a.add(line.scale(x+1.0/24));
                double size=.025+.23*Math.pow(1-x,.63);
                band(v,pose,p,q,side.scale(size),0xed16111a,0xed100f14);
                double sweep=.018*Math.sin(i*.63+t*.036);
                var fringe=side.scale(size+.025+sweep);
                band(v,pose,p.add(fringe),q.add(fringe),side.scale(.013),0x976d4e41,0xb5cfaa71);
                if (i%7==0) band(v,pose,p,p.add(0,-.22-.34*fraction(i*.77+t*.021),0),
                        right.scale(.02),0xc2180c11,0x3012000e);
            }
        }
        if (n.contains("FoldLX")) for (String key:new String[]{"FoldL","FoldR"}) {
            Vec3 center=at(n,key,eye).add(0,.04,0);
            ring(v,pose,center,.97,.045,0xd2f6e6be,true);
            for (int i=0;i<3;i++) {
                double k=fraction(t*.013+i/3.0);
                ring(v,pose,center.add(0,k*1.9,0),.85-.6*k,.019,(int)(155*(1-k))<<24|0xffefd6,true);
            }
            var tip=center.add(0,2.1,0);
            band(v,pose,center,tip,right.scale(.023),0xbdc8a774,0x25fffcec);
        }
        if (n.getBoolean("Soaked") || n.getBoolean("Inverted")) {
            boolean wet=n.getBoolean("Soaked");
            boolean inverted=n.getBoolean("Inverted");
            // The leak is local to this photograph and doesn't touch global weather.
            for (int i=0;i<(wet?105:34);i++) {
                double x=14*(fraction(i*.754877+.42-eye.x/14)-.5);
                double z=14*(fraction(i*.56984+.37-eye.z/14)-.5);
                double life=fraction(i*.1479+t*(wet?.031:.006)*(1+.37*fraction(i*.36)));
                double y=9*fraction((inverted?life:1-life)-eye.y/9)-3;
                var p=new Vec3(x,y,z);
                band(v,pose,p,p.add(0,(inverted?-1:1)*(wet?.31:.08),0),
                        right.scale(wet?.012:.018),wet?0xbec2e7fc:0xbffff1cb,wet?0x149bcfff:0x21ffddbc);
            }
        }
        mc.renderBuffers().bufferSource().endBatch(layer);
    }
}

package com.abovethememe.client.egg;

import com.abovethememe.client.aimu.AimuLayer;
import com.abovethememe.network.EggMouthPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Only the two physical eggs are visible. A turn of the head carries the shell with it. */
public final class EggMouth {
    private static final Map<UUID,Integer> HELD = new HashMap<>();
    private static final RenderType SHELL = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath("abovethememe","textures/misc/white.png"));
    private static final int SIDES = 16, RINGS = 10;
    private record Point(float x,float y,float z,float nx,float ny,float nz,int r,int g,int b) {}
    private static final Point[] MESH = mesh();
    private EggMouth() {}

    public static void accept(EggMouthPacket packet) {
        if (packet.held()) HELD.put(packet.uuid(),packet.entityId());
        else HELD.remove(packet.uuid(),packet.entityId());
    }
    public static void forget(Entity e) { HELD.remove(e.getUUID(),e.getId()); }
    public static void clear() { HELD.clear(); }
    public static boolean has(Entity e) {
        var id = HELD.get(e.getUUID());
        return id != null && id == e.getId();
    }

    private static Point[] mesh() {
        Point[] shell = new Point[SIDES*RINGS*4];
        int cursor=0;
        for (int i=0;i<RINGS;i++) for (int j=0;j<SIDES;j++) {
            for (int corner=0;corner<4;corner++) {
                double a = Math.PI*((i+(corner==1 || corner==2 ? 1 : 0))/(double)RINGS-.5);
                double b = 2*Math.PI*((j+(corner>=2 ? 1 : 0))%SIDES)/SIDES;
                float y=(float)Math.sin(a), r=(float)Math.cos(a);
                float x=r*(float)Math.sin(b), z=-r*(float)Math.cos(b);
                float w=1+.16f*y;
                float light=Mth.clamp(.83f-.13f*y-.11f*z-.035f*x,0,1);
                shell[cursor++]=new Point(x*w,y,z*w,x,y,z,Math.round(255*light),Math.round(239*light),
                        Math.round(202*light));
            }
        }
        return shell;
    }

    public static void render(PoseStack.Pose pose, MultiBufferSource buffers, ModelPart.Cube face,
                              int light, float age) {
        float w=face.maxX-face.minX, h=face.maxY-face.minY;
        float scale=Mth.clamp(Math.min(w,h)/8f,.48f,1.25f);
        float breath=Mth.sin(age*.16f);
        float x=(face.minX+face.maxX)*.5f, y=face.maxY-h*.18f+.055f*breath*scale;
        float z=face.minZ-.54f*scale;
        var out=buffers.getBuffer(SHELL);
        for (Point p : MESH) {
            AimuLayer.shellVertex(out,pose,x+(1.23f*p.x+.13f*p.y)*scale,y+1.54f*p.y*scale,
                    z+(1.26f*p.z-.25f*p.y)*scale,light,p.r,p.g,p.b,p.nx,p.ny,p.nz);
        }
    }
}

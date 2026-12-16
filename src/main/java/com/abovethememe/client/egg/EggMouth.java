package com.abovethememe.client.egg;

import com.abovethememe.client.aimu.AimuLayer;
import com.abovethememe.network.EggMouthPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The shell settles behind the lips as the lower face fills out. */
public final class EggMouth {
    private record Bite(int id, long start) {}
    private static final Map<UUID,Bite> HELD = new HashMap<>();
    private static final RenderType SHELL = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath("abovethememe","textures/misc/white.png"));
    private static final int SIDES = 16, RINGS = 10;
    private record Point(float x,float y,float z,float nx,float ny,float nz,int r,int g,int b) {}
    private static final Point[] MESH = mesh();
    private EggMouth() {}

    public static void accept(EggMouthPacket packet) {
        Bite bite = HELD.get(packet.uuid());
        boolean same = bite != null && bite.id == packet.entityId();
        if (!packet.held()) {
            if (same) HELD.remove(packet.uuid());
        } else if (!same) {
            var level = Minecraft.getInstance().level;
            HELD.put(packet.uuid(),new Bite(packet.entityId(),level == null ? 0 : level.getGameTime()));
        }
    }
    public static void forget(Entity e) { if (has(e)) HELD.remove(e.getUUID()); }
    public static void clear() { HELD.clear(); }
    public static boolean has(Entity e) {
        var replay=com.abovethememe.photo.Viewer.gesture(e);
        if (replay!=null) return replay.held();
        Bite bite = HELD.get(e.getUUID());
        return bite != null && bite.id == e.getId();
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

    // Shared world time keeps the same cheek visible to different observers, including late arrivals.
    // Rest against one side, then roll across in about two thirds of a second.
    private static float roll(float ticks) {
        float phase = ticks*(Mth.PI/40f);
        float s = Mth.clamp(Mth.sin(phase)*2,-1,1);
        return s*(1.5f-.5f*s*s);
    }

    public static void render(PoseStack stack, MultiBufferSource buffers, ModelPart.Cube head,
                              ModelPart.Cube lip, ModelPart hat, ResourceLocation skin, Entity owner,
                              int light, float age, float partial) {
        var replay=com.abovethememe.photo.Viewer.gesture(owner);
        float ticks,opening;
        if (replay!=null) {
            if (!replay.held()) return;
            opening=replay.bite();
            ticks=replay.roll();
            age=replay.breath();
        } else {
            Bite bite = HELD.get(owner.getUUID());
            if (bite == null || bite.id != owner.getId()) return;
            opening=owner.level().getGameTime()-bite.start+partial;
            ticks=Math.floorMod(owner.level().getGameTime()+owner.getId()*23L,80)+partial;
        }
        float t = Mth.clamp(opening/6f,0,1);
        float held = t*t*(3-2*t);
        float breath = Mth.sin(age*.15f);
        float scale = Mth.clamp(Math.min(head.maxX-head.minX,head.maxY-head.minY)/8f,.38f,1.25f);
        float roll = held*roll(ticks);
        float puff = scale*(1+.036f*breath);
        var pose = stack.last();
        var face = buffers.getBuffer(RenderType.entityCutoutNoCull(skin));
        CheekMesh.draw(head,face,pose,roll,puff,light);
        if (hat != null && hat.visible && !hat.skipDraw && !hat.isEmpty()) {
            // The hat follows the same head pivot. Its inflated cube has its own UV island.
            hat.visit(stack,(ignored,path,index,box) -> {
                if (index==0 && path.isEmpty()) CheekMesh.draw(box,face,pose,roll,puff,light);
            });
        }
        float lipScale = Math.min(scale,Math.min(lip.maxX-lip.minX,lip.maxY-lip.minY)*.25f);
        float x = (lip.minX+lip.maxX)*.5f;
        float tucked = roll*roll;
        float y = lip.maxY-(lip.maxY-lip.minY)*.186f+(.018f*breath+.058f*(held-tucked))*lipScale;
        float z = lip.minZ-(lip==head ? .075f*tucked*puff : 0)-.034f*lipScale;
        var out = buffers.getBuffer(SHELL);
        // A dark seam under the visible sliver of shell keeps the lips readable in profile.
        for (Point p : MESH) {
            AimuLayer.skinVertex(out,pose,x+(.28f*roll+(.99f-.16f*tucked)*p.x)*lipScale,
                    y+(.36f-.105f*tucked)*p.y*lipScale,
                    z+.17f*p.z*lipScale,.5f,.5f,light,76,44,38,p.nx,p.ny,p.nz);
        }
        float open = 1-held;
        // The visible arc follows the same path as the swelling. More shell shows at the centre.
        float sin = Mth.sin(roll*1.42f), cos = Mth.cos(roll*1.42f);
        float width = (.77f+.45f*open-.36f*tucked)*lipScale;
        float height = (.27f+1.21f*open-.115f*tucked)*lipScale;
        for (Point p : MESH) {
            AimuLayer.skinVertex(out,pose,x+.62f*roll*lipScale+width*(cos*p.x-sin*p.y),
                    y+height*(sin*p.x+cos*p.y),
                    z+((.27f+.99f*open-.07f*tucked)*p.z-.04f-.49f*open)*lipScale,
                    .5f,.5f,light,p.r,p.g,p.b,cos*p.nx-sin*p.ny,sin*p.nx+cos*p.ny,p.nz);
        }
    }
}

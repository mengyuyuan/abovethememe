package com.abovethememe.client.vfx;

import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.client.vfx.CalligraphyLightningVfx.*;
import static com.abovethememe.client.vfx.CalligraphyConceptualVfx.*;

/** Render immutable film samples with the original shaders. Never enqueue effects on the live clock. */
public final class PhotoBrushVfx {
    private record Strike(UUID photo,int take,long seed,Vec3 point) {}
    private static final Map<Strike,GroundCurrent> paths=new LinkedHashMap<>(8,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Strike,GroundCurrent> eldest) { return size()>12; }
    };
    public static void clear() { paths.clear(); }
    private final List<DragonVfx> dragons=new ArrayList<>();
    private final List<GroundSnakesVfx> currents=new ArrayList<>();
    private final List<VoidPrisonVfx> cages=new ArrayList<>();
    private final List<PrisonImpactRipple> impacts=new ArrayList<>();
    private final long now;
    public PhotoBrushVfx(double frame) { now=120000000L+Math.round(frame*50); }
    private long start(double age) { return now-Math.round(age*50); }
    public void cage(UUID id,long pattern,Vec3 at,float radius,double age) {
        cages.add(new VoidPrisonVfx(id,-1,at.x,at.y,at.z,radius,radius*2,pattern,start(age)));
    }
    public void hit(UUID id,long pattern,Vec3 where,double age) {
        impacts.add(new PrisonImpactRipple(id,pattern,where,start(age),950L));
    }
    public void dragon(Vec3 at,long pattern,double age,int duration,double impactAge) {
        var d=new DragonVfx(-1,at.x,at.y,at.z,pattern,start(age),duration*50L);
        if (impactAge>=0) d.impactMs=start(impactAge);
        dragons.add(d);
    }
    public void ground(UUID photo,int take,Vec3 at,long pattern,float radius,double age,int duration) {
        var path=paths.computeIfAbsent(new Strike(photo,take,pattern,at),k->new GroundCurrent());
        currents.add(new GroundSnakesVfx(at.x,at.y,at.z,radius,pattern,start(age),duration*50L,path));
    }
    public void draw(PoseStack pose,Vec3 eye,boolean sky) {
        if (sky?dragons.isEmpty():dragons.isEmpty() && currents.isEmpty() && cages.isEmpty()) return;
        var mc=Minecraft.getInstance();
        CalligraphyVfxTextures.ensureInitialized();
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        try {
            if (sky) CalligraphyLightningVfx.sky(mc,pose,eye,now,dragons.get(0));
            else {
                CalligraphyLightningVfx.render(mc,pose,eye,0,now,dragons,currents);
                if (!cages.isEmpty()) renderVoidPrisonCubes(mc,pose,eye,now,cages,impacts);
            }
        } finally {
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    @FunctionalInterface public interface Line {
        void draw(Vec3 a,Vec3 b,double width,int rgb,double alpha);
    }
    // Use the identical spine and branching geometry even on a small print.
    public static void projectedDragon(Vec3 at,float phase,long pattern,Line emit) {
        if (phase<0 || phase>=.78f) return;
        var span=computeSpineParams(phase);
        Vec3 start=at.add(9,27,-7);
        Vec3[] spine=new Vec3[33];
        for (int i=0;i<=32;i++) spine[i]=evalDragonDive(start,at,Mth.lerp(i/32f,span[0],span[1]),phase,pattern);
        ThunderDragon.draw(spine,phase,pattern,true,(a,b,w0,w1,color,power)->
                emit.draw(a,b,Math.max(.025,(w0+w1)*.5),color,power*Mth.clamp((.78-phase)*4,0,1)));
    }
    public static Vec3 script(String rune,Vec3 center,Vec3 right,Vec3 up,float fraction,double opacity,Line emit) {
        var spell=switch(rune) {
            case "电" -> AuthorCalligraphySpell.LIGHTNING;
            case "生" -> AuthorCalligraphySpell.LIFE;
            case "囚" -> AuthorCalligraphySpell.IMPRISON;
            default -> AuthorCalligraphySpell.DEATH;
        };
        var script=CalligraphyScript.forWriting(spell,"");
        var tip=center;
        for (var stroke:script.strokes) {
            float progress=stroke.fraction(fraction);
            if (progress<=0) break;
            var pts=stroke.pts;
            tip=center.add(right.scale(pts[0][0])).add(up.scale(pts[0][1]));
            for (int i=1;i<pts.length && stroke.u[i-1]<progress;i++) {
                var end=center.add(right.scale(pts[i][0])).add(up.scale(pts[i][1]));
                if (stroke.u[i]>progress) end=tip.lerp(end,(progress-stroke.u[i-1])/Math.max(1e-6,stroke.u[i]-stroke.u[i-1]));
                double w=right.length()*Math.hypot(stroke.nx[i],stroke.ny[i]);
                emit.draw(tip,end,w*1.7,spell.primaryGlowColor(),opacity*.27);
                emit.draw(tip,end,w*.8,0xfff4da,opacity);
                tip=end;
            }
        }
        return tip;
    }
}

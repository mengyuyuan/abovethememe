package com.abovethememe.client.longji;

import com.abovethememe.entity.SpineProjection;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import static com.abovethememe.core.longji.SpineForm.*;

/** Client-only framing. F5 is always a free view and no player angle or saved option is changed. */
public final class SpineLens {
    public record Shot(Vec3 point,float yaw,float pitch) {}
    private static final Set<SpineProjection> CASTS=Collections.newSetFromMap(new WeakHashMap<>());

    private SpineLens() {}
    static void track(SpineProjection e) { CASTS.add(e); }
    static void untrack(SpineProjection e) { CASTS.remove(e); }

    static SpineProjection find(Entity player) {
        if(player.getVehicle() instanceof com.abovethememe.entity.DragonCarriage) return null;
        if(player.getVehicle() instanceof SpineProjection seat) return seat;
        SpineProjection best=null;
        for(var e:CASTS) {
            if(e.level()!=player.level() || e.isRemoved() || e.bearerId()!=player.getId()
                    || e.age()<0 || e.age()>=e.form().duration || e.form()==NINE || e.form()==STOMP || e.form()==PUNCH) continue;
            if(best==null || e.form()==DRAGON) best=e;
        }
        return best;
    }

    public static Shot coach(Entity player,boolean front,float partial) {
        if(!(player.getVehicle() instanceof com.abovethememe.entity.DragonCarriage cart)) return null;
        var f=cart.motion().frame(partial);
        // The boom trails the bend. The orbit remains relative to free look, never to locked input.
        float yaw=player.getViewYRot(partial)+(front?219:0)-(float)(f.lean()*(front?11.1:14.6));
        float pitch=net.minecraft.util.Mth.clamp((front?-1:1)*player.getViewXRot(partial)
                +(front?29:16)-(float)(f.pace()*3.8+f.lift()*2.7),-76,82);
        Vec3 eye=player.getEyePosition(partial);
        float heading=net.minecraft.util.Mth.rotLerp(partial,cart.yRotO,cart.getYRot());
        Vec3 focus=eye.add(Vec3.directionFromRotation(0,heading).scale(front?8.08+1.07*f.pace():2.27))
                .add(0,(front?.27:.54)-.24*f.lift(),0);
        double distance=(front?17.66:10.87)+f.pace()*(front?2.34:1.38)+.91*f.surge();
        Vec3 pos=focus.subtract(Vec3.directionFromRotation(pitch,yaw).scale(distance));
        var wall=player.level().clip(new ClipContext(eye,pos,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,player));
        if(wall.getType()!=HitResult.Type.MISS) {
            Vec3 back=wall.getLocation().subtract(eye);
            if(back.lengthSqr()<.49) return null;
            pos=eye.add(back.scale(1-.21/back.length()));
            yaw=(float)Math.toDegrees(Math.atan2(back.x,-back.z));
            pitch=(float)Math.toDegrees(Math.atan2(back.y,back.horizontalDistance()));
        }
        return new Shot(pos,yaw,pitch);
    }

    public static Shot shot(Entity player,boolean third,float partial) {
        if(third) return null;
        SpineProjection e=find(player);
        if(e==null) return null;
        Vec3 v=e.vector();
        float angle=(float)Math.atan2(v.x,v.z);
        double t=e.age()+partial;
        Vec3 eye=player.getEyePosition(partial);
        Vec3 pos,look;
        double blend;
        if(e.form()==NINE) {
            double lift=e.lift(t);
            double heart=lift+hip(t)+.87+.24*mass(t);
            double wide=smooth(t,29,104), close=smooth(t,139,148)*(1-smooth(t,154,164));
            double side=smooth(t,154,173);
            double orbit=(-.98+1.74*smooth(t,4,76)-1.03*smooth(t,79,128))*(1-side);
            double fov=Minecraft.getInstance().options.fov().get();
            double scale=Math.max(.73,Math.min(1.56,.665/Math.tan(Math.toRadians(fov*.5))));
            // Keep both flanks of the formation in portrait and small-window modes, too.
            var window=Minecraft.getInstance().getWindow();
            double aspect=window.getWidth()/(double)Math.max(1,window.getHeight());
            scale*=Math.max(1,Math.min(1.7,1.67/aspect));
            Vec3 orbitPos=new Vec3(orbit+.69*close,heart-.43-.5*wide+1.04*close,
                    scale*(3.26+4.59*wide-5.34*close));
            pos=orbitPos.lerp(new Vec3(11.06*scale,7.02+v.y*.54,10.87+e.advance(t)*.58),side);
            look=new Vec3(0,heart-.28+1.36*wide-.81*close,-.92*wide+.92*close)
                    .lerp(new Vec3(0,2.55+v.y*.64,5.61+e.advance(t)*.54),side);
            blend=1-smooth(t,189,207);
        } else if(e.form()==FUSE) {
            angle=(float)Math.toRadians(-player.getViewYRot(partial));
            double orbit=smooth(t,0,31);
            pos=new Vec3(1.23-2.09*orbit,1.35+.18*orbit,-1.59-.87*orbit);
            look=new Vec3(0,1.09+.22*orbit,0);
            blend=smooth(t,0,5)*(1-smooth(t,28,34));
        } else {
            double rise=smooth(t,0,14), out=smooth(t,RELEASE-3,IMPACT);
            double length=v.horizontalDistance();
            double flight=travel(t);
            // Face the snout during the coil, then turn with the launch. Never sit inside the tail.
            pos=new Vec3(-3.67-1.19*rise-2.86*out,1.39+.44*rise+v.y*.28*out,
                    4.96+1.03*rise+(length*.34-5.99)*out);
            look=new Vec3(.44*rise,1.03*rise,.02+.54*rise)
                    .lerp(new Vec3(0,v.y*Math.max(0,flight-.12),length*Math.max(0,flight-.12)),
                            smooth(t,RELEASE-4,RELEASE+2));
            blend=1-smooth(t,IMPACT+2,DRAGON.duration-1);
        }
        if(blend<.035) return null;
        Vec3 base=e.form()==FUSE?player.getPosition(partial):e.position();
        Vec3 requested=eye.lerp(base.add(pos.yRot(angle)),blend);
        var block=player.level().clip(new ClipContext(eye,requested,ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,player));
        if(block.getType()!=HitResult.Type.MISS) {
            Vec3 back=block.getLocation().subtract(eye);
            if(back.lengthSqr()<.49) return null;
            requested=eye.add(back.scale(1-.21/back.length()));
        }
        Vec3 focus=base.add(look.yRot(angle));
        Vec3 dir=focus.subtract(requested).normalize();
        if(blend<1) dir=player.getViewVector(partial).lerp(dir,blend).normalize();
        return new Shot(requested,(float)Math.toDegrees(Math.atan2(-dir.x,dir.z)),
                (float)-Math.toDegrees(Math.atan2(dir.y,dir.horizontalDistance())));
    }
}

package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.ConceptSight;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.network.ConceptSlashPacket.*;

/** Geometry is a pure function of the film clock. No live slash queue, item use or dropped entities. */
final class BladeDisplay {
    private static final ResourceLocation PAPER=ResourceLocation.tryParse("abovethememe:textures/item/json_trait_paper.png");
    static void draw(InkDisplay screen,ListTag list,double time) {
        boolean blade=ConceptSight.canSee(Minecraft.getInstance().player);
        for (var raw:list) {
            var row=(CompoundTag)raw;
            var age=time-row.getInt("T")+row.getInt("Age");
            if (time<row.getInt("T") || age>=PhotoBlade.SPAN || age<0) continue;
            var at=InkDisplay.at(row);
            var delta=new Vec3(row.getFloat("DX"),row.getFloat("DY"),row.getFloat("DZ"));
            var dir=new Vec3(row.getFloat("FX"),row.getFloat("FY"),row.getFloat("FZ"));
            if ("Arc".equals(row.getString("Cue"))) {
                int kind=row.getInt("Style");
                if (!blade && kind==STYLE_RULE_SEVER) continue;
                double life=switch (kind) {
                    case STYLE_WORLD_LAW_CUT -> 21;
                    case STYLE_TIME_FREEZE, STYLE_SPACE_FOLD -> 16.4;
                    case STYLE_BISECT_EXECUTION, STYLE_RULE_SEVER -> 14.4;
                    default -> 12;
                };
                if (age<life) slash(screen,at,dir,delta,row.getFloat("Radius")*.56,row.getInt("Color"),age/life);
            } else if (blade) transfer(screen,row,at,delta,dir,age/PhotoBlade.SPAN);
        }
    }
    private static void slash(InkDisplay g,Vec3 at,Vec3 forward,Vec3 normal,double size,int tint,double t) {
        var tangent=normal.cross(forward).normalize();
        if (tangent.lengthSqr()<.5) tangent=g.right;
        var bow=tangent.cross(normal).normalize().scale(.35*size);
        var axis=tangent.scale(size);
        var prior=at.subtract(axis).subtract(bow);
        double edge=Math.min(1,.04+t*4);
        double fade=Math.min(1,(1-t)*1.8);
        for (int i=1;i<=36;i++) {
            double u=2*Math.min(i/36.,edge)-1;
            var p=at.add(axis.scale(u)).subtract(bow.scale(u*u));
            double width=.028*size*(1-u*u+.03)*fade;
            g.line(prior,p,width*3,tint,fade*.17);
            g.line(prior,p,width,tint,fade*.78);
            g.line(prior,p,width*.3,0xf7ffff,fade);
            if (i%3==0) g.mote(p.add(normal.scale(size*.14*t*Math.sin(46*i))),width*.74,tint,fade);
            prior=p;
            if (i/36.>=edge) break;
        }
    }
    private static Vec3 point(Vec3 a,Vec3 b,double t,double lift) {
        double u=t*t*(3-2*t);
        return a.lerp(b,u).add(0,Math.sin(Math.PI*u)*lift,0);
    }
    private static void transfer(InkDisplay g,CompoundTag row,Vec3 at,Vec3 delta,Vec3 local,double t) {
        int host=row.getInt("Host");
        boolean applying="Graft".equals(row.getString("Cue"));
        boolean drop=row.getInt("Route")==PhotoBlade.FLOOR;
        var target=host==PhotoBlade.TARGET || host==PhotoBlade.SELF?g.body(row,"Actor",.56,at):at;
        var holder=drop?null:g.body(row,"Author",.56,null);
        var hand=holder==null?at.add(delta):holder.add(local);
        var a=applying?hand:target;
        var b=applying?target:hand;
        int tint=applying?0xffcb73:0x7ceaff;
        double lift=Math.min(1.25,.4+a.distanceTo(b)*.14);
        // Drops already have a recorded trajectory. Show the seam without inventing a second paper.
        if (!drop) {
            var tip=point(a,b,t,lift);
            var next=tip;
            for (int i=1;i<=9;i++) {
                var p=point(a,b,Math.max(0,t-i*.022),lift);
                double w=1-i*.1;
                g.line(p,next,.024*w,tint,w*.58);
                if (i%2==0) g.mote(p.add(g.up.scale(.12*Math.sin(16*t+i))),.019*w,0xfff9ea,w);
                next=p;
            }
            double opacity=Mth.clamp(Math.min(t,1-t)*8,0,1);
            double angle=Math.sin(6.28*t)*.52;
            double size=(.09+Math.sin(Math.PI*t)*.18)*opacity;
            var x=g.right.scale(Math.cos(angle)).add(g.up.scale(Math.sin(angle))).scale(size);
            var y=g.up.scale(Math.cos(angle)).subtract(g.right.scale(Math.sin(angle))).scale(size);
            g.sheet(PAPER,tip,x,y,opacity);
        }
        double pulse=applying?(t-.62)/.38:t/.48;
        if (pulse<0 || pulse>=1) return;
        var normal=target.subtract(g.eye).normalize();
        var left=g.right.add(g.up.scale(.52)).normalize();
        double scale=host==PhotoBlade.BLOCK?.83:.59;
        slash(g,target.subtract(normal.scale(.46)),normal,normal.cross(left),scale,tint,pulse);
        for (int i=0;i<12;i++) {
            double spread=scale*.38*(applying?1-pulse:pulse);
            var pos=target.add(left.scale(scale*Math.sin(4*i))).add(g.up.scale(spread*Math.cos(8*i)));
            g.mote(pos.subtract(normal.scale(.47)),.018,tint,Math.sin(Math.PI*pulse));
        }
    }
}

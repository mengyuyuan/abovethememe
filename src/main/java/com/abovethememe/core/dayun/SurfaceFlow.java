package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.IFlat2dCapability;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.dayun.SurfaceGrid.*;

/** Intersection of live fluid with an exposed face. The flow is a vector in the
 * face, carried around a lip exactly like a walking direction. No extra blocks,
 * source duplication or frozen neighbours in the ordinary three-dimensional level. */
public record SurfaceFlow(FluidState fluid,Vec3 velocity,double height) {
    public static final SurfaceFlow DRY=new SurfaceFlow(null,Vec3.ZERO,0);
    private static final Direction[] SIDES=Direction.values();
    public boolean wet() { return fluid!=null; }
    public boolean lava() { return wet() && fluid.is(FluidTags.LAVA); }

    static Vec3 tangent(Vec3 v,Direction face) {
        Vec3 n=normal(face);
        return v.subtract(n.scale(v.dot(n)));
    }

    private static SurfaceFlow direct(Level level,Point at) {
        var air=at.block().relative(at.face());
        if (!level.isLoaded(air)) return DRY;
        var state=level.getFluidState(air);
        if (state.isEmpty() || !(state.is(FluidTags.WATER) || state.is(FluidTags.LAVA))) return DRY;
        double h=state.getHeight(level,air);
        if (at.world().y-air.getY()>h+.001) return DRY;
        Vec3 v=tangent(state.getFlow(level,air),at.face());
        if (at.face().getAxis().isHorizontal() && !state.isSource() && v.y>=0
                && !Flat2dSurfaceMatrix.isAttachableSurface(level,air.below())) v=v.add(0,-.78,0);
        return new SurfaceFlow(state,v.lengthSqr()>1?v.normalize():v,h);
    }

    public static SurfaceFlow at(Level level,Point p) {
        return sample(level,p,edge->SurfaceMotion.adjacent(level,edge,false));
    }

    public static SurfaceFlow sample(Level level,Point p,Connections links) {
        var here=direct(level,p);
        if (here.wet()) {
            Vec3 v=here.velocity;
            if (v.lengthSqr()<1e-10) return here;
            for (var d:SIDES) {
                if (d.getAxis()==p.face().getAxis()) continue;
                Vec3 u=normal(d);
                double out=v.dot(u);
                if (out>0 && links.through(new Edge(p.block(),p.face(),d))==null)
                    v=v.subtract(u.scale(out));
            }
            return new SurfaceFlow(here.fluid,v,here.height);
        }
        // A river leaving the edge can be separated from the next face by
        // air. Carry a thin film around the turn, including the underside.
        var contact=p.block().relative(p.face());
        if (!level.isLoaded(contact)) return DRY;
        boolean empty=level.getFluidState(contact).isEmpty();
        for (var d:SIDES) {
            if (d.getAxis()==p.face().getAxis()) continue;
            // At a concave corner, both faces share the same fluid cell.
            // At a convex lip the supplying cell lies directly beside the block.
            // Do not resolve four block shapes and seams for every dry tile.
            var candidate=p.block().relative(d);
            if (!level.isLoaded(candidate) || empty && level.getFluidState(candidate).isEmpty()) continue;
            var back=links.through(new Edge(p.block(),p.face(),d));
            if (back==null || back.face()==p.face()) continue;
            var upstream=direct(level,new Point(back.block(),back.face(),normal(back.out()).scale(.499)));
            if (!upstream.wet() || upstream.velocity.dot(normal(back.out()))<.05) continue;
            var v=turn(upstream.velocity,back.face(),p.face());
            return new SurfaceFlow(upstream.fluid,v.scale(.78),1);
        }
        return DRY;
    }

    static void carry(ServerPlayer p,IFlat2dCapability cap) {
        if (!SurfaceMotion.controlled(p) || SurfaceMotion.wrapping(cap) || SurfaceMotion.buried(p,cap)) return;
        var flow=at(p.serverLevel(),SurfaceRoute.onFace(p,cap));
        if (!flow.wet()) return;
        if (flow.lava()) {
            if (cap.getCharTicks()==0) {
                cap.setCharTicks(30);
                p.lavaHurt();
            }
        } else {
            cap.setWetTicks(Math.max(cap.getWetTicks(),12));
            p.clearFire();
        }
        Vec3 drift=flow.drift();
        if (drift.lengthSqr()>1e-8) SurfaceMotion.advance(p.serverLevel(),p,cap,drift);
    }

    public Vec3 drift() { return velocity.scale(lava()?.027:.069); }
}

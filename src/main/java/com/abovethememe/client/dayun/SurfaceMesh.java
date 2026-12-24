package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.client.gui.TraitSeverScreen;
import com.abovethememe.client.slice.ClippingMultiBufferSource;
import com.abovethememe.core.dayun.FoldMap;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.util.SutherlandHodgmanClipper.ClipVertex;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Cut the original animated quads at voxel creases. No replacement skin, no
 * extra render of the player. Work in local coordinates until the last step.
 */
public final class SurfaceMesh implements AutoCloseable {
    private static final ThreadLocal<SurfaceMesh> CURRENT=new ThreadLocal<>();
    private final SurfaceMesh outer;
    private final LivingEntity actor;
    private final Matrix4f base;
    private Matrix4f inverse;
    private final Vec3 origin;
    private final SurfaceWindow plane;
    private final List<FoldMap.Tile> tiles;
    private final float sin,cos,width;
    private final Vector3f scratch=new Vector3f();

    private SurfaceMesh(AbstractClientPlayer p,IFlat2dCapability cap,float partial,PoseStack stack) {
        outer=CURRENT.get();
        actor=p;
        base=new Matrix4f(stack.last().pose());
        origin=p.getPosition(partial).add(0,p.isCrouching()?-.125:0,0);
        plane=Flat2dView.projecting(p,cap)?Flat2dView.window():null;
        var frame=plane!=null && plane.frame()!=null?plane.frame():FoldFrame.sample(p,cap);
        var fold=frame.pose();
        var pivot=frame.point();
        sin=(float)Math.sin(fold.angle());
        cos=(float)Math.cos(fold.angle());
        width=p.isShiftKeyDown()?.24f:1f;
        tiles=com.abovethememe.core.dayun.SurfaceGeometry.skin(p.level(),pivot,1.38,edge -> FoldBridgeRenderer.cut(edge)? null
                :SurfaceMotion.adjacent(p.level(),edge,fold.around()),fold.around());
        CURRENT.set(this);
    }

    public static SurfaceMesh open(LivingEntity actor,float partial,PoseStack stack) {
        if (!(actor instanceof AbstractClientPlayer p) || p.isPassenger() || p.isSpectator()
                || TraitSeverScreen.isRenderingEntityPreview() || com.abovethememe.photo.Viewer.paperPose(p)!=null)
            return null;
        var cap=Flat2dCapabilityProvider.existing(p);
        if (cap==null || !cap.is2d() || cap.getSurfaceMode()!=IFlat2dCapability.SurfaceMode.SURFACE_CLING
                || cap.inSection() || cap.getAttachedBlockPos().distToCenterSqr(p.position())>16) return null;
        return new SurfaceMesh(p,cap,partial,stack);
    }

    public MultiBufferSource wrap(MultiBufferSource out) {
        return type -> ClippingMultiBufferSource.fold(out.getBuffer(type),type,this);
    }

    /** Called just before the vanilla -1.501 model-origin translation. */
    public static boolean capture(LivingEntity living,PoseStack stack) {
        var mesh=CURRENT.get();
        if (mesh==null || mesh.actor!=living) return false;
        mesh.inverse=new Matrix4f(stack.last().pose()).invert();
        if (!mesh.inverse.isFinite()) mesh.inverse=null;
        return mesh.inverse!=null;
    }

    @Override public void close() {
        if (outer==null) CURRENT.remove(); else CURRENT.set(outer);
    }

    private static ClipVertex move(ClipVertex c,float x,float y,float z,float nx,float ny,float nz) {
        return new ClipVertex(x,y,z,c.u(),c.v(),c.r(),c.g(),c.b(),c.a(),c.light(),nx,ny,nz,false);
    }

    private ClipVertex local(ClipVertex c) {
        var q=inverse.transformPosition(scratch.set(c.x(),c.y(),c.z()));
        float u=q.x*.9375f*width, v=(-q.y-1.001f)*.9375f;
        // Layer separation is only a depth bias for the game's skin, armour and held equipment.
        return move(c,cos*u+sin*v,cos*v-sin*u,Math.min(.045f,Math.max(.003f,.019f-q.z*.026f)),0,0,0);
    }

    private ClipVertex project(ClipVertex c,FoldMap.Tile tile,Vector3f n) {
        // The biased skin on two perpendicular faces must meet at a common
        // point. Extend a convex fold or trim a concave one by the same bias.
        if (plane!=null) {
            // Only the owner sees the unfolded chart. Each triangle has
            // already been clipped at the very same seams used in 3D.
            Vec3 axis=SurfaceGrid.normal(plane.face()),v=FoldMap.vertical(plane.face());
            Vec3 w=plane.focus().subtract(origin).add(v.cross(axis).scale(c.x()))
                    .add(v.scale(c.y())).add(axis.scale(c.z()+.10));
            var q=base.transformPosition(scratch.set((float)w.x,(float)w.y,(float)w.z));
            return move(c,q.x,q.y,q.z,n.x,n.y,n.z);
        }
        Vec3 w=tile.world(c.x(),c.y(),c.z()).subtract(origin);
        double dx=c.x()-tile.x(),dy=c.y()-tile.y();
        if (Math.abs(dx)>=tile.halfX()-1e-6 || Math.abs(dy)>=tile.halfY()-1e-6) {
            for (var next:tiles) {
                if (next.face()==tile.face()) continue;
                if (!next.contains(c.x(),c.y())) continue;
                if (next.world(c.x(),c.y(),0).distanceToSqr(tile.world(c.x(),c.y(),0))>1e-8) continue;
                w=w.add(SurfaceGrid.normal(next.face()).scale(c.z()));
            }
        }
        var q=base.transformPosition(scratch.set((float)w.x,(float)w.y,(float)w.z));
        return move(c,q.x,q.y,q.z,n.x,n.y,n.z);
    }

    private static float axis(ClipVertex v,boolean x) { return x?v.x():v.y(); }

    private static int clip(ClipVertex[] from,int size,ClipVertex[] to,boolean x,float at,int sign) {
        if (size==0) return 0;
        int count=0;
        ClipVertex last=from[size-1];
        float a=(axis(last,x)-at)*sign;
        for (int i=0;i<size;i++) {
            ClipVertex next=from[i];
            float b=(axis(next,x)-at)*sign;
            if ((a<0)!=(b<0)) to[count++]=last.lerp(next,a/(a-b),false);
            if (b>=0) to[count++]=next;
            last=next;
            a=b;
        }
        return count;
    }

    private final ClipVertex[] a=new ClipVertex[12], b=new ClipVertex[12], quad=new ClipVertex[4];

    public List<ClipVertex[]> map(ClipVertex[] input) {
        if (inverse==null) return java.util.Collections.singletonList(input);
        float xmin=Float.MAX_VALUE,ymin=Float.MAX_VALUE,xmax=-Float.MAX_VALUE,ymax=-Float.MAX_VALUE;
        for (int i=0;i<4;i++) {
            ClipVertex c=quad[i]=local(input[i]);
            xmin=Math.min(xmin,c.x()); xmax=Math.max(xmax,c.x());
            ymin=Math.min(ymin,c.y()); ymax=Math.max(ymax,c.y());
        }
        var out=new ArrayList<ClipVertex[]>(2);
        for (var tile:tiles) {
            float x=(float)tile.x(), y=(float)tile.y(),rx=(float)tile.halfX(),ry=(float)tile.halfY();
            if (xmax<x-rx || xmin>x+rx || ymax<y-ry || ymin>y+ry) continue;
            int k=clip(quad,4,b,true,x-rx,1);
            k=clip(b,k,a,true,x+rx,-1);
            k=clip(a,k,b,false,y-ry,1);
            k=clip(b,k,a,false,y+ry,-1);
            if (k<3) continue;
            Vec3 normal=SurfaceGrid.normal(tile.face());
            var n=base.transformDirection(new Vector3f((float)normal.x,(float)normal.y,(float)normal.z)).normalize();
            for (int i=0;i<k;i++) b[i]=project(a[i],tile,n);
            for (int i=1;i+1<k;i+=2)
                out.add(new ClipVertex[]{b[0],b[i],b[i+1],b[Math.min(i+2,k-1)]});
        }
        return out;
    }
}

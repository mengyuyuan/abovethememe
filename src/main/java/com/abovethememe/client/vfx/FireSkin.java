package com.abovethememe.client.vfx;

import com.abovethememe.client.vfx.CalligraphyEntityDissolveRenderer.CapturedBucket;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.authorbrush.FireContact;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Ignition point, char front and released embers all ride the live captured quads. */
final class FireSkin extends SurfaceMesh {
    private record Patch(int cols, int rows, float[] times) {}
    private record Part(ResourceLocation texture, CapturedBucket mesh, Patch[] patches) {}
    private final List<Part> parts = new ArrayList<>();
    private final int seed;
    private final FireContact contact;
    private final Vector3f[] flakes = new Vector3f[32];
    private final boolean[] hot = new boolean[flakes.length];
    private Vec3 spark;
    private float progress, carried;
    private int crossed, budget, sparkPart, sparkQuad, sparkNode;

    FireSkin(FireContact contact, long seed) {
        this.contact = contact;
        this.seed = (int)(seed ^ (seed>>>32));
        for (int i=0;i<flakes.length;i++) flakes[i]=new Vector3f();
    }

    Vec3 spark(LivingEntity target) {
        return spark != null ? spark : contact.offset(target.getBbWidth(),target.getBbHeight(),target.yBodyRot);
    }

    private boolean matches(Map<ResourceLocation,List<CapturedBucket>> groups) {
        int i=0;
        for (var group:groups.entrySet()) for (var b:group.getValue()) {
            if (i>=parts.size()) return false;
            var part=parts.get(i++);
            if (!part.texture.equals(group.getKey()) || part.patches.length!=b.quadCount) return false;
        }
        return i==parts.size();
    }

    private void attach(Map<ResourceLocation,List<CapturedBucket>> groups, ResourceLocation body,
                        LivingEntity target, Matrix4f inverse, float density) {
        parts.clear();
        int faces=0;
        for (var list:groups.values()) for (var b:list) faces+=b.quadCount;
        int limit = Math.min(14,(int)Math.sqrt(Math.max(1,5800/Math.max(1,faces))));
        float rate = density<.65f ? 10 : 17;
        float size = Math.max(target.getBbHeight(),target.getBbWidth());
        var graph = new FireSpread(Math.max(.012f,Math.min(1/rate,size*.029f)));
        var samples = new ArrayList<FireSpread.Node[]>();
        Vec3 aim = spark(target);
        FireSpread.Node first = null;
        double best = Double.POSITIVE_INFINITY;
        for (var group:groups.entrySet()) for (var b:group.getValue()) {
            var part = new Part(group.getKey(),new CapturedBucket(b.renderType),new Patch[b.quadCount]);
            // Prefer the actual body over a shield, cape, or a held tool.
            boolean primary = group.getKey().equals(body);
            for (int q=0;q<b.quadCount;q++) {
                pose(b,q*4,inverse);
                int cols = Math.max(1,Math.min(limit,Math.round(local[0].distance(local[1])*rate)));
                int rows = Math.max(1,Math.min(limit,Math.round(local[0].distance(local[3])*rate)));
                var nodes = new FireSpread.Node[(cols+1)*(rows+1)];
                samples.add(nodes);
                part.patches[q]=new Patch(cols,rows,new float[nodes.length]);
                var a=local[0]; var c=local[1]; var d=local[2]; var e=local[3];
                for (int row=0;row<=rows;row++) for (int col=0;col<=cols;col++) {
                    float u=col/(float)cols, v=row/(float)rows;
                    int j=row*(cols+1)+col;
                    float x=mix(a.x,c.x,d.x,e.x,u,v), y=mix(a.y,c.y,d.y,e.y,u,v), z=mix(a.z,c.z,d.z,e.z,u,v);
                    var node=nodes[j]=graph.add(x,y,z);
                    if (col>0) node.link(nodes[j-1]);
                    if (row>0) {
                        node.link(nodes[j-cols-1]);
                        if (col>0) node.link(nodes[j-cols-2]);
                        if (col<cols) node.link(nodes[j-cols]);
                    }
                    double cost=aim.distanceToSqr(x,y,z)+(primary?0:size*size*.09);
                    if (cost<best) {
                        first=node;
                        best=cost;
                        sparkPart=parts.size(); sparkQuad=q; sparkNode=j;
                    }
                }
            }
            parts.add(part);
        }
        if (first==null) return;
        graph.solve(first,seed,size);
        int index=0;
        for (Part part:parts) for (Patch patch:part.patches) {
            var nodes=samples.get(index++);
            for (int i=0;i<nodes.length;i++) patch.times[i]=nodes[i].onset;
        }
    }

    void apply(Map<ResourceLocation,List<CapturedBucket>> groups, ResourceLocation body, LivingEntity target,
               Matrix4f inverse, float p, double x, double y, double z, boolean compatibility) {
        float density=ClientConfig.getVfxDensityMultiplier();
        if (!matches(groups)) attach(groups,body,target,inverse,density);
        float delta=Math.max(0,p-progress);
        carried=Math.min(flakes.length,carried+delta*870*density);
        budget=delta<.16f ? (int)carried : 0;
        carried-=(int)carried;
        crossed=0;
        int index=0;
        for (var list:groups.values()) for (int i=0;i<list.size();i++,index++) {
            var b=list.get(i);
            var part=parts.get(index);
            var out=part.mesh;
            out.quadCount=0;
            for (int q=0;q<b.quadCount;q++) {
                pose(b,q*4,inverse);
                expand(b,out,q*4,part.patches[q],p,index==sparkPart && q==sparkQuad,compatibility);
            }
            list.set(i,out);
        }
        progress=Math.max(p,progress);
        for (int i=0;i<Math.min(crossed,budget);i++) {
            var point=flakes[i];
            CalligraphyConceptualVfx.spawnFireAshFlake(x+point.x,y+point.y,z+point.z,hot[i]);
        }
    }

    private void expand(CapturedBucket b, CapturedBucket out, int base, Patch patch, float p,
                        boolean origin, boolean compatibility) {
        int stride=patch.cols+1;
        for (int j=0;j<patch.times.length;j++) {
            float t=patch.times[j];
            boolean ignite=progress<t && p>=t;
            boolean shed=progress<t+FireSpread.ASH && p>=t+FireSpread.ASH;
            boolean center=origin && j==sparkNode;
            if (!center && (budget==0 || !(ignite || shed))) continue;
            float u=(j%stride)/(float)patch.cols, v=(j/stride)/(float)patch.rows;
            var a=local[0]; var c=local[1]; var d=local[2]; var e=local[3];
            float x=mix(a.x,c.x,d.x,e.x,u,v), y=mix(a.y,c.y,d.y,e.y,u,v), z=mix(a.z,c.z,d.z,e.z,u,v);
            if (center) spark=new Vec3(x,y,z);
            if (budget==0 || !(ignite || shed)) continue;
            int k=++crossed<=budget ? crossed-1 : (int)(noise(seed+crossed)*crossed);
            if (k<budget) {
                flakes[k].set(x,y,z);
                hot[k]=ignite;
            }
        }
        for (int row=0;row<patch.rows;row++) for (int col=0;col<patch.cols;col++) {
            for (int i=0;i<4;i++) {
                int a=col+(i==1 || i==2 ? 1 : 0), c=row+(i>=2 ? 1 : 0);
                append(b,out,base,i,a/(float)patch.cols,c/(float)patch.rows,patch.times[c*stride+a],compatibility);
            }
            out.quadCount++;
        }
    }
}

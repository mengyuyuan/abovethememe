package com.abovethememe.client.vfx;

import com.abovethememe.client.vfx.CalligraphyEntityDissolveRenderer.CapturedBucket;
import com.abovethememe.config.ClientConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Surface history for one wind inscription. Patches are attached to model UVs, never to the camera. */
final class WindSkin {
    private final WindExposure field;
    private final int seed;
    private final Vector3f[] local = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
    private final Vector3f normal = new Vector3f();
    private final List<Part> parts = new ArrayList<>();
    private final float[] moteX = new float[32], moteY = new float[32], moteZ = new float[32];
    private final int[] moteLayer = new int[32];
    private int crossed, budget;
    private float progress;
    private float carried;

    private static final class Part {
        final ResourceLocation texture;
        final CapturedBucket mesh;
        final Patch[] patches;

        Part(ResourceLocation texture, CapturedBucket original) {
            this.texture = texture;
            mesh = new CapturedBucket(original.renderType);
            patches = new Patch[original.quadCount];
        }
    }

    private static final class Patch {
        final int cols, rows;
        final float[] lag, threshold;

        Patch(int cols, int rows, int key) {
            this.cols = cols;
            this.rows = rows;
            lag = new float[(cols+1)*(rows+1)];
            threshold = new float[lag.length];
            for (int i=0;i<lag.length;i++) {
                threshold[i] = .074f + .104f*noise(key+i);
            }
        }
    }

    WindSkin(float dx, float dz, long seed) {
        this.field = new WindExposure(dx,dz);
        this.seed = (int)(seed^(seed>>>32));
    }

    private static float noise(int key) {
        key = (key ^ (key>>>16))*0x7feb352d;
        key = (key ^ (key>>>15))*0x846ca68b;
        return ((key ^ (key>>>16))>>>8)*0x1p-24f;
    }

    private void pose(CapturedBucket b, int base, Matrix4f inverse) {
        for (int i=0;i<4;i++) {
            int p=base+i;
            inverse.transformPosition(local[i].set(b.px[p],b.py[p],b.pz[p]));
        }
    }

    void apply(Map<ResourceLocation,List<CapturedBucket>> groups, ResourceLocation body,
               LivingEntity target, Matrix4f inverse, float p, double x, double y, double z,
               float width, float height, boolean compatibility) {
        float density = ClientConfig.getVfxDensityMultiplier();
        // Use elapsed time, including fractional frames. Multiple render passes
        // never multiply the emissions on a high-refresh monitor.
        carried = Math.min(moteX.length,carried+Math.max(0,p-progress)*1000*density);
        budget = (int)carried;
        carried -= budget;
        crossed = 0;
        field.reset(width,height);
        float r = Math.min(3,width*.85f+.28f);
        AABB box = new AABB(x-r,y-.12,z-r,x+r,y+Math.min(6,height*1.23),z+r)
                .expandTowards(-field.dx*2.6,0,-field.dz*2.6);
        for (var shape : target.level().getBlockCollisions(null,box)) {
            shape.forAllBoxes((x0,y0,z0,x1,y1,z1) -> field.obstacle(
                    (float)(x0-x),(float)(y0-y),(float)(z0-z),
                    (float)(x1-x),(float)(y1-y),(float)(z1-z)));
        }

        boolean shieldMesh = false;
        int faces = 0;
        var primary = groups.containsKey(body) ? body : groups.keySet().iterator().next();
        for (var group : groups.entrySet()) {
            boolean shield = group.getKey().getPath().contains("shield");
            for (CapturedBucket b : group.getValue()) {
                faces += b.quadCount;
                b.windBody = primary.equals(group.getKey()) && !shield;
                b.windShield = shield;
                if (!b.windBody && !(shield && target.isBlocking())) continue;
                for (int q=0;q<b.quadCount;q++) {
                    pose(b,4*q,inverse);
                    field.project(local,shield);
                    shieldMesh |= shield;
                }
            }
        }
        if (target.isBlocking() && !shieldMesh) {
            var look = target.getLookAngle();
            boolean left = (target.getMainArm()==HumanoidArm.LEFT) == (target.getUsedItemHand()==InteractionHand.MAIN_HAND);
            field.blockingPlane((float)look.x,(float)look.z,left);
        }

        // Limit the work even for modded models with thousands of original faces.
        int maxSide = Math.min(12,(int)Math.sqrt(Math.max(1,5600/Math.max(faces,1))));
        float rate = density<.65f ? 10 : 16;
        int partIndex = 0;
        float delta = Math.max(0,p-progress);
        for (var group : groups.entrySet()) {
            var buckets = group.getValue();
            for (int i=0;i<buckets.size();i++,partIndex++) {
                var source = buckets.get(i);
                if (partIndex>=parts.size()) parts.add(null);
                Part part = parts.get(partIndex);
                if (part==null || !part.texture.equals(group.getKey()) || part.patches.length!=source.quadCount) {
                    part = new Part(group.getKey(),source);
                    parts.set(partIndex,part);
                }
                var out=part.mesh;
                out.quadCount=0;
                out.windBody=source.windBody;
                out.windShield=source.windShield;
                for (int q=0;q<source.quadCount;q++) {
                    int base = q*4;
                    pose(source,base,inverse);
                    inverse.transformDirection(normal.set(source.pnx[base],source.pny[base],source.pnz[base]));
                    if (normal.lengthSquared()>.000001f) normal.normalize();
                    var patch = part.patches[q];
                    if (patch==null) {
                        int cols = Math.max(1, Math.min(maxSide,Math.round(local[0].distance(local[1])*rate)));
                        int rows = Math.max(1, Math.min(maxSide,Math.round(local[0].distance(local[3])*rate)));
                        patch = part.patches[q] = new Patch(cols,rows,seed+partIndex*3449+q*173);
                    }
                    expand(source,out,base,patch,delta,p,compatibility);
                }
                buckets.set(i,out);
            }
        }
        progress = Math.max(progress,p);
        for (int i=0;i<Math.min(budget,crossed);i++) {
            CalligraphyConceptualVfx.spawnWindFleshShred(x+moteX[i],y+moteY[i],z+moteZ[i],
                    field.dx,0,field.dz,moteLayer[i]);
        }
    }

    private void expand(CapturedBucket b, CapturedBucket out, int base, Patch patch, float dt, float p, boolean compatibility) {
        int stride = patch.cols+1;
        for (int row=0;row<=patch.rows;row++) for (int col=0;col<=patch.cols;col++) {
            float u = col/(float)patch.cols, v = row/(float)patch.rows;
            var a=local[0]; var c=local[1]; var d=local[2]; var e=local[3];
            float x = mix(a.x,c.x,d.x,e.x,u,v);
            float y = mix(a.y,c.y,d.y,e.y,u,v);
            float z = mix(a.z,c.z,d.z,e.z,u,v);
            int j = col+row*stride;
            float old = patch.threshold[j]+patch.lag[j];
            if (progress<old) {
                patch.lag[j] = WindExposure.delay(patch.lag[j],dt,field.sheltered(x,y,z,normal.x,normal.z));
            }
            float start = patch.threshold[j]+patch.lag[j];
            if (budget>0 && out.windBody && dt>0 && dt<.16f) {
                int layer = WindExposure.layer(p,start);
                if (layer>WindExposure.layer(progress,old)) {
                    // A reservoir avoids spending the whole particle budget on the first limb.
                    int k = ++crossed<=budget ? crossed-1 : (int)(noise(seed+crossed)*crossed);
                    if (k<budget) {
                        moteX[k]=x; moteY[k]=y; moteZ[k]=z; moteLayer[k]=layer-1;
                    }
                }
            }
        }
        for (int row=0;row<patch.rows;row++) for (int col=0;col<patch.cols;col++) {
            for (int i=0;i<4;i++) {
                int a = col + (i==1 || i==2 ? 1 : 0), c = row + (i>=2 ? 1 : 0);
                int k = c*stride+a;
                float u = a/(float)patch.cols, v = c/(float)patch.rows;
                float t = patch.threshold[k]+patch.lag[k];
                if (out.windShield) t = .68f+t*.57f;
                out.appendVertex(i,sample(b.px,base,u,v),sample(b.py,base,u,v),sample(b.pz,base,u,v),
                        sample(b.pr,base,u,v),sample(b.pg,base,u,v),sample(b.pb,base,u,v),sample(b.pa,base,u,v),
                        sample(b.pu,base,u,v),sample(b.pv,base,u,v),b.pl[base+i],
                        sample(b.pnx,base,u,v),sample(b.pny,base,u,v),sample(b.pnz,base,u,v));
                if (out.windEdge==null || out.windEdge.length<out.px.length)
                    out.windEdge=out.windEdge==null ? new float[out.px.length] : java.util.Arrays.copyOf(out.windEdge,out.px.length);
                int index = 4*out.quadCount+i;
                out.windEdge[index]=t;
                // Each interior face gets the full procedural texture. A small
                // patch of the original skin atlas would stretch into a flat tint.
                if (compatibility && out.windBody) {
                    if (out.tissueUv==null) out.tissueUv=new int[out.px.length];
                    if (index>=out.tissueUv.length) out.tissueUv=java.util.Arrays.copyOf(out.tissueUv,out.px.length);
                    out.tissueUv[index]=(Math.round(65535*u)<<16) | Math.round(65535*v);
                }
            }
            out.quadCount++;
        }
    }

    private static float mix(float a,float b,float c,float d,float u,float v) {
        return (a+u*(b-a))*(1-v)+(d+u*(c-d))*v;
    }

    private static float sample(float[] data,int base,float u,float v) {
        return mix(data[base],data[base+1],data[base+2],data[base+3],u,v);
    }

    private static int sample(int[] data,int base,float u,float v) {
        return Math.round(mix(data[base],data[base+1],data[base+2],data[base+3],u,v));
    }
}

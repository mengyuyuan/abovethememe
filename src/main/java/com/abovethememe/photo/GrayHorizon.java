package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** A height field shared across tile boundaries. A real column always wins over the relief.
 * Mesh coordinates stay local even for a print far from the origin of the studio. */
final class GrayHorizon {
    private static final int COARSE=4;
    private final int size,half;
    private static GrayHorizon cached;
    private final int x0,z0,ground;
    private final long[] area;
    private final CompoundTag rim;
    private final int[] peaks;
    private final int centerX,centerZ;
    private final FloatArrayList mesh=new FloatArrayList();
    private static final int[] DX={0,1,0,-1},DZ={-1,0,1,0};
    private static final int[] PAPER={117,138,79,75,102,183,143,124};

    static void clear() { cached=null; }

    static void render(PoseStack stack,Vec3 eye,CompoundTag clock) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || !clock.contains("Area") || !clock.contains("Rim")) return;
        int cx=mc.player.blockPosition().getX()>>4,cz=mc.player.blockPosition().getZ()>>4;
        if (clock.contains("ViewCell")) {
            cx=ChunkPos.getX(clock.getLong("ViewCell"));
            cz=ChunkPos.getZ(clock.getLong("ViewCell"));
        }
        var area=clock.getLongArray("Area");
        var rim=clock.getCompound("Rim");
        if (cached==null || cached.rim!=rim || !Arrays.equals(cached.area,area))
            cached=new GrayHorizon(cx,cz,clock.getInt("Horizon"),area,rim);
        var buffer=mc.renderBuffers().bufferSource();
        var layer=RenderType.debugQuads();
        var v=buffer.getBuffer(layer);
        stack.pushPose();
        stack.translate(cached.x0-eye.x,-eye.y,cached.z0-eye.z);
        var data=cached.mesh.elements();
        float shade=PhotoSky.horizonLight();
        for (int i=0;i<cached.mesh.size();i+=4) {
            int value=(int)data[i+3];
            if (value>=0) PhotoClient.vertex(v,stack,data[i],data[i+1],data[i+2],(int)(shade*value));
            else {
                int rgb=-value;
                int dim=(int)(shade*(rgb>>16))<<16 | (int)(shade*(rgb>>8&255))<<8 | (int)(shade*(rgb&255));
                PhotoClient.ink(v,stack,data[i],data[i+1],data[i+2],0xff000000|dim);
            }
        }
        stack.popPose();
        buffer.endBatch(layer);
    }

    GrayHorizon(int cx,int cz,int ground,long[] area,CompoundTag rim) {
        // Push the distant backdrop behind every visible column. The detailed
        // outline still uses the original local sample, never a larger capture.
        int radius=5;
        for (long key:area) radius=Math.max(radius,Math.max(Math.abs(ChunkPos.getX(key)-cx),Math.abs(ChunkPos.getZ(key)-cz)));
        radius=Math.min(radius,32);
        size=(2*radius+1)*16;
        half=size/2;
        this.x0=(cx-radius)*16;
        this.z0=(cz-radius)*16;
        this.ground=ground;
        this.rim=rim;
        this.area=area;
        peaks=rim.getIntArray("Skyline");
        var center=BlockPos.of(rim.getLong("Center"));
        centerX=center.getX()-x0;
        centerZ=center.getZ()-z0;
        var real=new HashSet<Long>();
        for (long key:area) real.add(key);
        var field=new int[size*size];
        var loaded=new boolean[size*size];
        var measured=new boolean[size*size];
        for (int z=0;z<size;z+=16) for (int x=0;x<size;x+=16) {
            long key=ChunkPos.asLong((x0+x)>>4,(z0+z)>>4);
            var cells=rim.getIntArray(Long.toString(key));
            boolean valid=PhotoRelief.valid(cells),solid=real.contains(key);
            for (int i=0;i<256;i++) {
                int at=x+(i&15)+(z+(i>>4))*size;
                loaded[at]=solid;
                measured[at]=valid;
                field[at]=valid?PhotoRelief.sample(cells,i&15,i>>4):(ground-Scene.LOW)<<3;
            }
        }
        extend(field,measured);
        for (int z=0;z<size;z++) for (int x=0;x<size;x++) {
            int i=z*size+x;
            if (loaded[i]) continue;
            int cell=field[i],kind=cell&7;
            float y=floor(cell);
            int noise=hash(x+x0,z+z0);
            int paper=PAPER[kind]+(noise&15)-7;
            if (kind==PhotoRelief.WATER) paper=99+((noise>>8)&7);
            else if (kind==PhotoRelief.LEAVES && (cell>>>12)>=3) paper=94+(noise&7);
            if (!measured[i]) paper=120;
            float fog=Math.min(.92f,(float)Math.hypot(x-half,z-half)/124);
            int shade=(int)(paper+(210-paper)*fog);
            // Fade the terrain itself too. A viewer still in colour sees a fringe,
            // rather than one straight grey line at a chunk boundary.
            float colour=fringe(loaded,x,z);
            int step=measured[i] || colour>=0?1:COARSE;
            if (x%step==0 && z%step==0) {
                int tint=switch (kind) {
                    case PhotoRelief.WATER -> 0x466da3;
                    case PhotoRelief.LEAVES -> 0x46622c;
                    case PhotoRelief.ROOF,PhotoRelief.WOOD -> 0x715139;
                    case 0 -> 0x648340;
                    default -> 0;
                };
                if (colour>0 && tint!=0) {
                    int rgb=0;
                    for (int bit=0;bit<=16;bit+=8) {
                        int channel=(int)blend(shade,(tint>>bit&255)+(noise&15)-7,colour);
                        rgb|=channel<<bit;
                    }
                    top(x,z,x+1,z+1,y,-rgb);
                } else top(x,z,x+step,z+step,y,shade);
                if (kind==PhotoRelief.WATER && fog<.48f) {
                    // A frozen reflection, independent of time and player motion.
                    for (int line=0;line<4;line++) {
                        int bits=hash(x+x0,4*(z+z0)+line);
                        float left=x+(bits&7)/16f,near=z+line*.25f+((bits>>5)&3)/24f;
                        float end=Math.min(x+1,left+.19f+((bits>>10)&7)*.065f);
                        top(left,near,end,near+.065f,y+.012f,shade+((bits>>19)&1)*28-12);
                        if ((bits&8)==0) top(left+.1f,near+.065f,end,near+.11f,y+.012f,shade+47);
                    }
                }
                if (kind==PhotoRelief.ROAD) {
                    top(x+.045f,z+.045f,x+.955f,z+.955f,y+.008f,shade+10);
                    float u=x+.125f+((noise>>7)&7)/16f,w=z+.125f+((noise>>10)&7)/16f;
                    top(u,w,u+.25f,w+.11f,y+.012f,shade-4);
                }
            }

            // Close the underside of a crown, leaving an opening to see the ground beneath.
            int gap=cell>>>12;
            float crown=PhotoRelief.top(cell);
            float under=crown-Math.min(3,gap-1);
            if (gap>=3) {
                top(x,z,x+1,z+1,crown,shade);
                if (fog<.36f) {
                    float u=x+((noise>>7)&7)/12f,w=z+((noise>>11)&7)/12f;
                    top(u,w,u+.36f,w+.26f,crown+.012f,shade+15);
                }
                top(x,z,x+1,z+1,under,shade-32);
            }
            for (int side=0;side<4;side++) {
                int u=x+DX[side],w=z+DZ[side];
                if (u<0 || w<0 || u>=size || w>=size) continue;
                int n=w*size+u;
                int wall=shade-(side%2==0?14:25);
                if (loaded[n]) {
                    // Only a boundary against a real column needs an underground curtain.
                    // Offset into the grey side so exposed coloured dirt never z-fights it.
                    float edge=Math.max(y,floor(field[n]));
                    side(x,z,side,Scene.LOW-2,edge,wall,.012f);
                } else if (floor(field[n])<y) {
                    side(x,z,side,floor(field[n]),y,wall,0);
                }
                if (gap>=3) {
                    boolean leaf=!loaded[n] && (field[n]>>>12)>=3;
                    float high=leaf?PhotoRelief.top(field[n]):under;
                    float low=leaf?high-Math.min(3,(field[n]>>>12)-1):under;
                    side(x,z,side,Math.max(under,high),crown,wall,0);
                    if (leaf) side(x,z,side,under,Math.min(low,crown),wall,0);
                }
            }
        }
        mountains(field);
    }

    private float fringe(boolean[] real,int x,int z) {
        int a=(x&15)<8?-8:8,b=(z&15)<8?-8:8;
        double u=8-Math.abs((x&15)-7.5),v=8-Math.abs((z&15)-7.5);
        boolean side=x+a>=0 && x+a<size,end=z+b>=0 && z+b<size;
        if (!side || !real[z*size+x+a]) u=8;
        if (!end || !real[(z+b)*size+x]) v=8;
        double distance=Math.min(u,v);
        if (side && end && real[(z+b)*size+x+a])
            distance=Math.min(distance,Math.hypot(8-Math.abs((x&15)-7.5),8-Math.abs((z&15)-7.5)));
        else if (distance==8) return -1;
        return 1-PhotoFade.ease(distance,0,8);
    }
    private static int hash(int x,int z) {
        int v=x*73428767^z*912931;
        return (v^(v>>>15))*1597334677;
    }
    private static float floor(int cell) {
        return PhotoMargin.height(cell);
    }
    private float band(double x,double z,int row,float fallback) {
        if (peaks.length!=PhotoRelief.RAYS*PhotoRelief.BANDS) return fallback;
        double a=Math.atan2(z-centerZ,x-centerX)*PhotoRelief.RAYS/(2*Math.PI)+PhotoRelief.RAYS;
        int ray=(int)a;
        float sum=0,weight=0;
        for (int i=-1;i<=2;i++) {
            int height=peaks[row*PhotoRelief.RAYS+(ray+i)%PhotoRelief.RAYS];
            if (height<=0 || height>Scene.HIGH-Scene.LOW) continue;
            float k=2-Math.abs((float)(ray+i-a));
            sum+=k*(height+Scene.LOW);
            weight+=k;
        }
        return weight==0?fallback:sum/weight;
    }

    // Extend from the closest measured ground. Distant relief converges on the three
    // angular bands, with no borrowing from the world the viewer happens to be in.
    private void extend(int[] cells,boolean[] measured) {
        int width=size/COARSE;
        int[] distance=new int[width*width],queue=new int[distance.length];
        float[] base=new float[distance.length];
        Arrays.fill(distance,-1);
        Arrays.fill(base,ground);
        int count=0;
        for (int k=0;k<distance.length;k++) {
            int at=k%width*COARSE+k/width*COARSE*size;
            if (!measured[at]) continue;
            float sum=0;
            for (int j=0;j<COARSE;j++) for (int i=0;i<COARSE;i++) sum+=floor(cells[at+j*size+i]);
            base[k]=sum/(COARSE*COARSE);
            queue[count++]=k;
            distance[k]=0;
        }
        for (int head=0;head<count;head++) {
            int k=queue[head];
            for (int d=0;d<4;d++) {
                int x=k%width+DX[d],z=k/width+DZ[d],n=z*width+x;
                if (x<0 || z<0 || x>=width || z>=width || distance[n]>=0) continue;
                distance[n]=distance[k]+1;
                base[n]=base[k];
                queue[count++]=n;
            }
        }
        for (int k=0;k<distance.length;k++) {
            if (distance[k]==0) continue;
            int x=k%width*COARSE,z=k/width*COARSE;
            double r=Math.hypot(x-centerX,z-centerZ);
            float a=band(x,z,0,base[k]),b=band(x,z,1,a),c=band(x,z,2,b);
            float mid=blend(a,b,(r-38)/36);
            float line=blend(mid,c,(r-74)/58);
            base[k]=blend(base[k],line,Math.max(0,distance[k]-1)/6.0);
        }
        // Smooth only the extrapolated heights. Recorded riverbanks and roads keep their steps.
        for (int pass=0;pass<3;pass++) {
            float[] prev=base.clone();
            for (int k=0;k<base.length;k++) {
                if (distance[k]==0) continue;
                float total=prev[k]*2;
                int n=2;
                for (int d=0;d<4;d++) {
                    int x=k%width+DX[d],z=k/width+DZ[d];
                    if (x>=0 && z>=0 && x<width && z<width) { total+=prev[z*width+x]; n++; }
                }
                base[k]=total/n;
            }
        }
        for (int k=0;k<distance.length;k++) if (distance[k]!=0) {
            int at=k%width*COARSE+k/width*COARSE*size;
            // Preserve the distant mountain line. The first two unmeasured rings
            // meet the same plain used by the virtual walking surface.
            int sample=(Math.round(blend(ground,base[k],(distance[k]-8)/6.0))-Scene.LOW)<<3;
            for (int j=0;j<COARSE;j++) Arrays.fill(cells,at+j*size,at+j*size+COARSE,sample);
        }
    }
    private static float blend(float a,float b,double f) {
        return a+(b-a)*(float)Math.min(1,Math.max(0,f));
    }

    // Continuous strips, sharing their outer vertices including the four diagonal joins.
    private void mountains(int[] field) {
        for (int side=0;side<4;side++) {
            float lastA=0,lastB=0,lastEdge=0;
            for (int i=0;i<=size;i++) {
                int x=side==0?i:side==1?size:side==2?size-i:0;
                int z=side==0?0:side==1?i:side==2?size:size-i;
                int dx=DZ[side],dz=-DX[side];
                int u=Math.min(x,size-1),v=Math.min(z,size-1);
                float edge=floor(field[u+v*size]);
                float a=band(x,z,2,edge),b=blend(a,ground,.42);
                if (i>0) {
                    int ix=Math.min(x+Math.min(0,dx),size-1),iz=Math.min(z+Math.min(0,dz),size-1);
                    float h=floor(field[iz*size+ix]);
                    strip(x+dx,z+dz,x,z,1,h,h,186,1.55f,lastA,a,202);
                    strip(x+dx,z+dz,x,z,1.55f,lastA,a,202,2.7f,lastB,b,215);
                    strip(x+dx,z+dz,x,z,2.7f,lastB,b,215,7,ground,ground,220);
                    // Stitch the end of each step to the same strip vertex.
                    if (lastEdge!=h) {
                        point(x+dx,h,z+dz,172); point(x+dx,lastEdge,z+dz,178);
                        point(scale(x+dx,1.55f),lastA,scale(z+dz,1.55f),202);
                        point(scale(x+dx,1.55f),lastA,scale(z+dz,1.55f),202);
                    }
                    if (edge!=h) {
                        point(x,h,z,172); point(x,edge,z,178);
                        point(scale(x,1.55f),a,scale(z,1.55f),202);
                        point(scale(x,1.55f),a,scale(z,1.55f),202);
                    }
                }
                lastA=a; lastB=b; lastEdge=edge;
            }
        }
    }
    private float scale(int x,float factor) { return half+(x-half)*factor; }
    private void strip(int x,int z,int u,int v,float inner,float a,float b,int in,float outer,float c,float d,int out) {
        point(scale(x,inner),a,scale(z,inner),in);
        point(scale(u,inner),b,scale(v,inner),in);
        point(scale(u,outer),d,scale(v,outer),out);
        point(scale(x,outer),c,scale(z,outer),out);
    }
    private void top(float x,float z,float u,float v,float h,int shade) {
        point(x,h,z,shade); point(x,h,v,shade); point(u,h,v,shade); point(u,h,z,shade);
    }
    private void side(int x,int z,int side,float bottom,float y,int shade,float inset) {
        if (bottom>=y) return;
        float a=x+(side==1 || side==2?1:0)-DX[side]*inset;
        float b=z+(side>=2?1:0)-DZ[side]*inset;
        float u=a-DZ[side],v=b+DX[side];
        point(a,y,b,shade); point(u,y,v,shade);
        point(u,bottom,v,shade-18); point(a,bottom,b,shade-18);
    }
    private void point(float x,float y,float z,int shade) {
        mesh.add(x); mesh.add(y); mesh.add(z);
        // Negative entries store a packed 24-bit tint in the same-sized mesh.
        mesh.add(shade < -255?shade:Math.max(0,Math.min(255,shade)));
    }
}

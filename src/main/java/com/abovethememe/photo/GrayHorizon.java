package com.abovethememe.photo;

import java.util.HashSet;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Compact relief only. Support old four-by-four silhouettes and newer two-block samples. */
final class GrayHorizon {
    static void render(PoseStack stack,Vec3 eye,CompoundTag clock) {
        if (!clock.contains("Area")) return;
        var mc=Minecraft.getInstance();
        var known=new HashSet<Long>();
        for (long key:clock.getLongArray("Area")) known.add(key);
        int x=mc.player.blockPosition().getX()>>4, z=mc.player.blockPosition().getZ()>>4;
        var buffer=mc.renderBuffers().bufferSource();
        var v=buffer.getBuffer(RenderType.debugQuads());
        int ground=clock.getInt("Horizon");
        var rim=clock.getCompound("Rim");
        for (int i=-8;i<=8;i++) for (int j=-8;j<=8;j++) {
            int cx=x+i,cz=z+j;
            if (known.contains(ChunkPos.asLong(cx,cz))) continue;
            float a=(float)(cx*16-eye.x), b=(float)(cz*16-eye.z);
            int distance=Math.max(Math.abs(i),Math.abs(j));
            int shade=Math.min(192,110+11*distance);
            int[] heights=rim.getIntArray(Long.toString(ChunkPos.asLong(cx,cz)));
            int row=heights.length==64?8:heights.length==16?4:1,edge=16/row;
            for (int k=0;k<row*row;k++) {
                int code=row==8?heights[k]&7:0;
                int h=row==8?Scene.LOW+(heights[k]>>3):row==4?heights[k]:ground;
                h=Math.max(Scene.LOW,Math.min(Scene.HIGH,h));
                if (row==1 && distance>2) h+=(int)((Math.cos(cx*.31+cz*.4)+Math.sin(cz*.48))*Math.min(6,distance-2));
                float y=(float)(h-eye.y);
                float u=a+edge*(k%row),w=b+edge*(k/row);
                int texture=Math.floorMod(cx*19+cz*37+k*27,9);
                int tone=switch(code) {
                    case 1->shade+21;
                    case 2->shade-23+texture;
                    case 3->shade-28;
                    case 4->shade-10+texture;
                    default->shade+texture;
                };
                PhotoClient.vertex(v,stack,u,y,w,tone);
                PhotoClient.vertex(v,stack,u,y,w+edge,tone);
                PhotoClient.vertex(v,stack,u+edge,y,w+edge,tone);
                PhotoClient.vertex(v,stack,u+edge,y,w,tone);
                for (int side=0;side<4;side++) {
                    int n=switch(side) {
                        case 0->k<row?-1:k-row;
                        case 1->k%row==row-1?-1:k+1;
                        case 2->k+row>=row*row?-1:k+row;
                        default->k%row==0?-1:k-1;
                    };
                    int next=n<0?Scene.LOW-8:row==8?Scene.LOW+(heights[n]>>3):heights[n];
                    if (next>=h) continue;
                    float bottom=(float)(next-eye.y);
                    float x0=u+(side==1 || side==2?edge:0), z0=w+(side>=2?edge:0);
                    float x1=u+(side<2?edge:0), z1=w+(side==1 || side==2?edge:0);
                    int wall=tone-15-(side&1)*12;
                    PhotoClient.vertex(v,stack,x0,y,z0,wall);
                    PhotoClient.vertex(v,stack,x1,y,z1,wall);
                    PhotoClient.vertex(v,stack,x1,bottom,z1,wall-22);
                    PhotoClient.vertex(v,stack,x0,bottom,z0,wall-22);
                }
            }
        }
        buffer.endBatch(RenderType.debugQuads());
    }
}

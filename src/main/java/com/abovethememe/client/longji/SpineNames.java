package com.abovethememe.client.longji;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import static com.abovethememe.core.longji.SpineForm.*;

/** Brush-lettered labels are attached to the apparition for observers, and to the frame for the wearer. */
final class SpineNames {
    private SpineNames() {}
    private static final ResourceLocation[] NAMES=new ResourceLocation[COUNT];
    static {
        for(int i=0;i<COUNT;i++) NAMES[i]=ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,
                "textures/entity/longji/name_"+i+".png");
    }

    private static double visibility(double t,int i) {
        double age=t-reveal(i);
        return smooth(age,0,2.4)*(1-smooth(age,i==8?27:21,i==8?33:27));
    }

    static void hud(GuiGraphics g,double t) {
        int w=g.guiWidth(), h=g.guiHeight();
        for(int i=0;i<COUNT;i++) {
            double a=visibility(t,i);
            if(a<.01) continue;
            int size=(int)(Math.min(w*.41,Math.max(144,w*.28))*(.94+.06*a));
            int side=i%2==0?-1:1;
            int x=(int)((side<0?w*.025:w*.975-size)+side*(1-a)*size*.19);
            int y=(int)(h*(i==8?.13:.105)+h*.021*(1-a));
            RenderSystem.enableBlend();
            g.setColor(1,1,1,(float)a);
            g.blit(NAMES[i],x,y,size,(int)(size*.275),0f,0f,640,176,640,176);
            g.setColor(1,1,1,1);
            RenderSystem.disableBlend();
        }
    }

    static void world(PoseStack stack,MultiBufferSource buffers,Vector3f eye,double t) {
        for(int i=0;i<COUNT;i++) {
            double a=visibility(t,i);
            if(a<.01) continue;
            var origin=Procession.location(t,i);
            origin.y+=(float)((i==8?7.94:4.85)+.33*a);
            Vector3f normal=eye.sub(origin,new Vector3f());
            if(normal.lengthSquared()<1) continue;
            normal.normalize();
            Vector3f right=new Vector3f(normal.z,0,-normal.x);
            if(right.lengthSquared()<1e-5f) right.set(1,0,0);
            right.normalize();
            Vector3f up=normal.cross(right,new Vector3f());
            float width=(float)((i==8?5.91:4.35)*(.83+.17*a));
            var out=SpineRenderer.vertices(stack,buffers.getBuffer(RenderType.entityTranslucentEmissive(NAMES[i],false)));
            for(int j=0;j<4;j++) {
                float u=(j==1 || j==2)?1:0, v=j<2?1:0;
                Vector3f pt=new Vector3f(origin).fma((u-.5f)*width,right).fma((.5f-v)*width*.275f,up);
                out.emit(pt.x,pt.y,pt.z,255,255,255,(int)(255*a),u,v,normal.x,normal.y,normal.z);
            }
        }
    }
}

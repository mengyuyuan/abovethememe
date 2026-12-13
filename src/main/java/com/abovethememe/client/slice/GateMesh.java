package com.abovethememe.client.slice;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Two-sided aperture. Geometry uses the same vertical ellipse as server contact tests. */
final class GateMesh {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(
            AboveTheMemeMod.MOD_ID,"textures/misc/white.png");
    private static final int N = 64;
    private final PoseStack.Pose pose;
    private final MultiBufferSource buffers;
    private final AbstractClientPlayer player;
    private final float time, side;
    private final int red, green, blue;

    GateMesh(PoseStack.Pose pose, MultiBufferSource buffers, AbstractClientPlayer p, int kind, float time, float side) {
        this.pose=pose; this.buffers=buffers; this.player=p; this.time=time; this.side=side;
        red = kind <= 2 ? 175 : 55;
        green = kind <= 2 ? 68 : 232;
        blue = kind == 4 ? 177 : 255;
    }

    void draw(ResourceLocation skin, boolean slim) {
        var field = buffers.getBuffer(RenderType.entityTranslucent(WHITE,false));
        for (int s=0; s<N; s++) {
            float a = Mth.TWO_PI*s/N, b = Mth.TWO_PI*(s+1)/N;
            arc(field,a,b,0,.66f,-.018f,0,46,246,250);
            arc(field,a,b,.66f,1,-.018f,46,185,250,255);
        }

        var face = buffers.getBuffer(RenderType.entityTranslucent(skin,false));
        for (int i=0; i<9; i++) {
            float inner = i/9f, outer = (i+1)/9f;
            for (int s=0; s<N; s++) {
                float a = Mth.TWO_PI*s/N, b = Mth.TWO_PI*(s+1)/N;
                SkinPattern patch = i<6 ? SkinPattern.FACE : SkinPattern.cloth(Mth.cos((a+b)*.5f),Mth.sin((a+b)*.5f));
                for (int pass=0; pass<=1; pass++) {
                    boolean overlay = pass==1;
                    if (!patch.visible(player,overlay)) continue;
                    skinPoint(face,patch,a,inner,overlay,slim);
                    skinPoint(face,patch,b,inner,overlay,slim);
                    skinPoint(face,patch,b,outer,overlay,slim);
                    skinPoint(face,patch,a,outer,overlay,slim);
                }
            }
        }

        var light = buffers.getBuffer(RenderType.entityTranslucent(WHITE,false));
        for (int s=0; s<N; s++) {
            float a=Mth.TWO_PI*s/N, b=Mth.TWO_PI*(s+1)/N;
            arc(light,a,b,.72f,.974f,.035f,48,224,0,120);
            arc(light,a,b,.974f,1.012f,.035f,235,413,200,252);
            arc(light,a,b,1.012f,1.16f,.035f,273,88,172,0);
            for (int j=0; j<3; j++) {
                float angle = a + time*(.017f+.006f*j) + 2.07f*j;
                float extent = .82f+.11f*j+.035f*Mth.sin(a*3+time*.042f);
                int alpha = Math.round(177*Mth.clamp(Mth.sin(2*a+j),0,1));
                arc(light,angle,angle+b-a,extent,extent+.013f,.048f,330,432,0,alpha);
            }
        }
        for (int i=0;i<58;i++) {
            float t = time*(.004f+.001f*(i%5)) + i*.618034f;
            float f = t-Mth.floor(t), a = i*2.4f + f*1.72f;
            float r = 1.11f-f*f*.95f;
            int alpha = Math.round(236*Mth.sin(f*Mth.PI));
            arc(light,a,a+.008f+.009f*(i%3),r,r+.009f,.062f,394,510,alpha,alpha);
        }
    }

    private void skinPoint(VertexConsumer vc, SkinPattern patch, float a, float r, boolean outer, boolean slim) {
        float x=Mth.cos(a), y=Mth.sin(a);
        float spin = .045f*Mth.sin(3*a+time*.12f)*r + 1.7f*(float)Math.pow(Math.max(0,r-.52f),2);
        float across,down;
        if (patch == SkinPattern.FACE) {
            float k=.81f*r;
            across = .5f + k*x + .015f*Mth.sin(y*r*9+time*.09f);
            down = .5f + k*y + .013f*Mth.sin(x*r*11-time*.13f);
        } else {
            across=patch.wrap(x,y);
            down=r*3-2;
        }
        int shade=(int)(240-45*r*r+14*Mth.sin(a*4-12*r+time*.14f));
        int alpha=(int)(227-100*r*r);
        point(vc,a+spin,r,outer?.016f:.004f,patch.u(outer,slim,across),patch.v(outer,down),
                shade*(510+red)/765,shade*(510+green)/765,shade*(510+blue)/765,alpha);
    }

    private void arc(VertexConsumer vc, float a, float b, float r0, float r1, float z, int l0, int l1, int a0, int a1) {
        glow(vc,a,r0,z,l0,a0); glow(vc,b,r0,z,l0,a0);
        glow(vc,b,r1,z,l1,a1); glow(vc,a,r1,z,l1,a1);
    }

    private void glow(VertexConsumer vc, float a, float r, float z, int light, int alpha) {
        float k=light/255f;
        int hot=Math.max(0,light-255);
        point(vc,a,r,z,.5f,.5f,Math.min(255,(int)(red*k)+hot),Math.min(255,(int)(green*k)+hot),
                Math.min(255,(int)(blue*k)+hot),alpha);
    }

    private void point(VertexConsumer vc, float a, float radius, float z, float u, float v, int r, int g, int b, int alpha) {
        float w = radius*(1+.018f*Mth.sin(a*6+time*.13f)+.012f*Mth.sin(a*11-time*.18f));
        GateRenderer.vertex(vc,pose,.90f*side*w*Mth.cos(a),1.19f-1.17f*w*Mth.sin(a),
                side*(z+.06f*w*w),u,v,r,g,b,alpha);
    }
}

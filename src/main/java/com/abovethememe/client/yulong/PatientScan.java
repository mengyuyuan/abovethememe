package com.abovethememe.client.yulong;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/** Light volumes, in scanner units. Never spawn a patient or a truck to show a file. */
final class PatientScan {
    private PatientScan() {}
    static final int ITEM=-1, DOUBLE=-2, LORRY=-3;
    private static final int LIGHT=0xa3ffed, GLASS=0x4ce8df, AMBER=0xffc461;
    private static final int[] FACES={0,1,3,2, 5,4,6,7, 4,0,2,6, 1,5,7,3, 2,3,7,6, 4,5,1,0};

    private static void box(PoseStack s,VertexConsumer v,float x,float y,float z,
                            float w,float h,float d,int color,int alpha) {
        float l=x-w*.5f, back=z-d*.5f;
        for (int i=0;i<FACES.length;i++) {
            int k=FACES[i];
            StationDisplay.pixel(s,v,l+(k&1)*w,y+((k>>1)&1)*h,back+((k>>2)&1)*d,color,
                    i>=16?alpha:i>=8?alpha*2/3:alpha*4/5);
        }
    }

    static void draw(PoseStack s,VertexConsumer v,int kind,float time) {
        s.pushPose();
        s.translate(0,.09f,0);
        s.mulPose(Axis.YP.rotationDegrees(24+39*Mth.sin(time*.053f)));
        s.scale(.022f,.022f,.022f);
        if (kind==LORRY) {
            s.translate(0,8,0);
            s.mulPose(Axis.YP.rotationDegrees(47));
            box(s,v,0,4,-5,12,10,21,GLASS,95);
            box(s,v,0,3,11,12,10,10,GLASS,126);
            box(s,v,0,9,16,11,3,1,LIGHT,162);
            for (int side=-1;side<=1;side+=2) {
                box(s,v,side*4,5,16,3,1,1,AMBER,224);
                for(int i=0;i<3;i++) box(s,v,side*6,0,i==2?11:-11+i*6,2,5,5,LIGHT,142);
            }
            box(s,v,0,7+6*Mth.sin(time*.14f),0,14,.32f,33,LIGHT,109);
        } else {
            float drift=kind==DOUBLE?Math.max(0,Mth.sin(time*.118f)-.61f)*6:0;
            if(drift>.04f) person(s,v,0,drift,AMBER,58);
            person(s,v,Math.max(0,kind)*.01f,0,GLASS,126);
            box(s,v,0,16+15*Mth.sin(time*.13f),0,19,.32f,11,LIGHT,148);
        }
        s.popPose();
    }

    private static void person(PoseStack s,VertexConsumer v,float pct,float x,int color,int alpha) {
        box(s,v,x,12,0,8,11.6f,4,color,alpha);
        box(s,v,x,24,0,8,8,8,LIGHT,alpha);
        for (int side=-1;side<=1;side+=2) {
            box(s,v,x+side*2,0,0,3.6f,11.5f,4,color,alpha);
            box(s,v,x+side*6.5f,12,0,3.7f,11.6f,4,color,alpha);
            box(s,v,x+side*2,27,4,1.8f,.81f,.3f,LIGHT,alpha+44);
            if(pct>0) {
                box(s,v,x+side*2.7f,32,0,1.23f,pct*5,1.7f,AMBER,154);
                box(s,v,x+side*2,0,0,3.9f,pct*4,4.3f,AMBER,132);
            }
        }
        if(pct>0) box(s,v,x,24,4+1.6f*pct,5,3.5f,3.2f*pct,AMBER,135);
    }
}

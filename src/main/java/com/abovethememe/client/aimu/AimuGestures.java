package com.abovethememe.client.aimu;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import static com.abovethememe.client.aimu.AimuPose.blend;

/** Three frontal challenges. The fourth, an over-the-shoulder look, turns away. */
final class AimuGestures {
    private AimuGestures() {}

    private static float beat(float tick,float center,float width) {
        float t=Mth.clamp(1-Math.abs(tick-center)/width,0,1);
        return t*t*(3-2*t);
    }

    static void perform(PlayerModel<?> m,int id,float tick,float turn,float lean,float glance,
                        float side,float step,float walking) {
        float call=beat(tick,19,6)+beat(tick,30,6);
        float answer=beat(tick,22,5)+beat(tick,33,5);
        float sway=Mth.sin((tick-15)*.27f)*glance;
        float pitch, twist, nod, tilt;
        switch (id) {
            case 1 -> { // A high double beckon, leaning toward the witness.
                pitch=.21f*lean+.08f*call;
                twist=.26f*side*lean;
                nod=-.18f*lean+.15f*answer;
                tilt=.14f*side*glance;
            }
            case 2 -> { // Alternate hands. The shoulders react just after each tap.
                pitch=.09f*lean-.13f*answer;
                twist=side*.29f*sway;
                nod=.26f*call-.20f*answer;
                tilt=-.07f*side*sway;
            }
            default -> { // Open both arms, lift the chin, stamp a foot.
                pitch=-.14f*lean+.19f*beat(tick,32,5);
                twist=.17f*side*sway;
                nod=-.34f*glance+.21f*beat(tick,33,4);
                tilt=-.17f*side*glance;
            }
        }
        float st=Mth.sin(twist), ct=Mth.cos(twist), sp=Mth.sin(pitch), cp=Mth.cos(pitch);
        float x=-12*sp*st, y=12-12*cp, z=-12*sp*ct;
        blend(m.body,turn,x,y,z,pitch,twist,0);
        blend(m.head,turn,x,y,z,nod,-.08f*side*sway,tilt);
        for (int sign=-1;sign<=1;sign+=2) {
            boolean lead=sign==side;
            float lift=Math.max(0,sign*step);
            if (id==3 && lead) lift+=1.8f*beat(tick,26,5);
            blend(sign<0?m.rightLeg:m.leftLeg,turn*(1-walking),1.9f*sign,12-lift,0,
                    -.25f*lift,-.12f*sign*lean,-.075f*sign*lean);
            float rx=.16f*step*sign,ry=twist,rz=-sign*.12f;
            if (id==1 && lead) {
                rx-=1.63f*lean+.88f*call;
                ry-=sign*.26f*glance;
                rz-=sign*(.31f*lean+.25f*sway);
            } else if (id==2) {
                float tap=beat(tick,lead?19:30,7);
                rx-=.55f*lean+.73f*tap;
                ry+=sign*.59f*tap;
                rz+=sign*(.66f*tap-.25f*lean);
            } else if (id==3) {
                rx-=.38f*lean;
                rz-=sign*(1.13f*lean+.23f*sway+.21f*call);
            } else {
                rx+=.38f*lean;
                rz-=sign*.21f*lean;
            }
            float reach=5*sign;
            blend(sign<0?m.rightArm:m.leftArm,turn,x+reach*ct+2*sp*st,y+2*cp,
                    z-reach*st+2*sp*ct,rx,ry,rz);
        }
    }
}

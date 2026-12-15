package com.abovethememe.client.dayun;

import com.abovethememe.port.Meshes;

import com.abovethememe.core.dayun.DayunMotion;
import com.abovethememe.entity.DayunTruckEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Local +Z faces forward. Coordinates in blocks. All hinges rotate around the parent part,
 * except the wrist and ankle links, which close between two independently moving joints. */
final class DayunRig {
    private static final int CAB=0, GLASS=1, FRAME=2, STEEL=3, GRILLE=4, BEAM=5, STRIPE=6, HUB=7,
            TREAD=8, BADGE=9, BED=10, DOOR=11, BLUE=12, STOP=13, OPTIC=14, PLATE=15;
    private static final float[][] UV=new float[16][4];
    private final int lampLight;
    private static final float[] COS=new float[25], SIN=new float[25];
    static {
        for(int i=0;i<16;i++) {
            float u=(i%4)*.25f,v=(i/4)*.25f;
            UV[i]=new float[]{u+.001f,v+.001f,u+.249f,v+.249f};
        }
        for(int i=0;i<COS.length;i++) {
            COS[i]=Mth.cos(i*Mth.TWO_PI/24); SIN[i]=Mth.sin(i*Mth.TWO_PI/24);
        }
    }

    private final PoseStack p;
    private final VertexConsumer out;
    private final DayunTruckEntity truck;
    private final int light;
    private final float age, phase, open, raise, stand, arms, step, speed, spin;
    private final float up, down, recovery, crouch, impact, sway, bob, armourPitch;
    private final boolean detail;

    DayunRig(PoseStack p,VertexConsumer out,int light,DayunTruckEntity entity,float partial,float phase) {
        this.p=p;
        this.out=out;
        this.light=light;
        this.truck=entity;
        this.phase=phase;
        long quiet=com.abovethememe.photo.Finger.remaining(entity,5);
        lampLight=quiet>12?light:0xf000f0;
        age=quiet>0?entity.getStateTicks():entity.tickCount+partial;
        open=ease(.02f,.45f);
        raise=ease(.08f,.86f);
        stand=ease(.17f,.93f);
        arms=ease(.25f,.94f);
        if (quiet>0) partial=0;
        step=entity.stridePhase(partial);
        speed=entity.strideWeight(partial)*stand;
        spin=entity.getDayunState()==DayunTruckEntity.STATE_TRUCK_CHARGE ? entity.wheelRotation(partial):0;
        var strike=DayunMotion.pose(entity.smashTime(partial));
        recovery=strike.recover();
        up=strike.lift()*(1-recovery);
        down=strike.swing()*(1-recovery);
        impact=down*(1-strike.hold());
        crouch=.46f*down+.14f*impact-.12f*up+.12f*Mth.sin(up*Mth.PI);
        sway=Mth.sin(step)*speed;
        bob=-.075f*Math.abs(Mth.sin(step))*speed+.032f*Mth.sin(age*.15f)*stand;
        armourPitch=8*speed-14*up+47*down+6*impact;
        var viewer=net.minecraft.client.Minecraft.getInstance().getCameraEntity();
        detail=viewer==null || viewer.distanceToSqr(entity)<38*38;
    }

    private float ease(float start,float end) { return DayunMotion.smooth((phase-start)/(end-start)); }
    private static float mix(float t,float a,float b) {return Mth.lerp(t,a,b);}
    private void at(float x,float y,float z) {p.pushPose();p.translate(x,y,z);}
    private void pop() {p.popPose();}
    private void rx(float a) {p.mulPose(Axis.XP.rotationDegrees(a));}
    private void ry(float a) {p.mulPose(Axis.YP.rotationDegrees(a));}
    private void rz(float a) {p.mulPose(Axis.ZP.rotationDegrees(a));}

    private void box(int tile,float x,float y,float z,float w,float h,float d) {
        box(tile,x,y,z,w,h,d,light);
    }
    private void box(int tile,float x,float y,float z,float w,float h,float d,int illumination) {
        DayunTruckRenderer.drawUvBox(out,p.last(),x-w*.5f,y-h*.5f,z-d*.5f,x+w*.5f,y+h*.5f,z+d*.5f,
                UV[tile],255,illumination);
    }

    private void brace(int tile,float x,float y,float z,float tx,float ty,float tz,float w,float d) {
        float dx=tx-x,dy=ty-y,dz=tz-z;
        float length=Mth.sqrt(dx*dx+dy*dy+dz*dz);
        if (length<.002f) return;
        at((x+tx)*.5f,(y+ty)*.5f,(z+tz)*.5f);
        p.mulPose(new Quaternionf().rotationTo(0,1,0,dx/length,dy/length,dz/length));
        box(tile,0,0,0,w,length,d);
        pop();
    }

    private void vertex(Matrix4f m,Matrix3f n,float x,float y,float z,int tile,float u,float v,
                        float nx,float ny,float nz,int shade) {
        float[] uv=UV[tile];
        Meshes.normal(Meshes.vertex(out, m,x,y,z).setColor(shade,shade,shade,255).setUv(mix(u,uv[0],uv[2]),mix(v,uv[1],uv[3]))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),n,nx,ny,nz);
    }

    /** Tyres, drive hubs and hinge bearings share radial UVs. */
    private void wheel(float x,float y,float z,float radius,float thickness,float roll,boolean tyre) {
        at(x,y,z);
        rx(roll);
        Matrix4f m=p.last().pose();
        Matrix3f n=p.last().normal();
        float half=thickness*.5f;
        int inc=detail && tyre?1:2;
        for(int i=0;i<24;i+=inc) {
            int j=i+inc;
            float a=COS[i],b=SIN[i],c=COS[j],d=SIN[j];
            float v0=(i%6)/6f,v1=(i%6+inc)/6f;
            int rim=tyre?TREAD:STEEL;
            vertex(m,n,-half,a*radius,b*radius,rim,0,v0,0,a,b,240);
            vertex(m,n,-half,c*radius,d*radius,rim,0,v1,0,c,d,240);
            vertex(m,n,half,c*radius,d*radius,rim,1,v1,0,c,d,240);
            vertex(m,n,half,a*radius,b*radius,rim,1,v0,0,a,b,240);
            for(int side=-1;side<=1;side+=2) {
                float xx=side*half;
                vertex(m,n,xx,0,0,HUB,.5f,.5f,side,0,0,245);
                vertex(m,n,xx,a*radius,b*radius,HUB,.5f+b*.494f,.5f-a*.494f,side,0,0,245);
                vertex(m,n,xx,c*radius,d*radius,HUB,.5f+d*.494f,.5f-c*.494f,side,0,0,245);
                vertex(m,n,xx,0,0,HUB,.5f,.5f,side,0,0,245);
            }
        }
        if (tyre && detail) {
            for(int side=-1;side<=1;side+=2)
                box(STEEL,side*(half+.014f),0,0,.032f,radius*.22f,radius*.22f);
        }
        pop();
    }

    void render() {
        float heave=.065f*Mth.sin(Mth.PI*raise);
        float torsoY=mix(raise,1.60f,2.59f)+heave+bob-crouch;
        float torsoZ=mix(raise,1.73f,.07f)+down*.47f;
        at(sway*.085f,torsoY,torsoZ);
        ry(-sway*7f);
        rx(armourPitch);
        cab();
        head();
        pop();
        spine(torsoY,torsoZ);
        for(int s=-1;s<=1;s+=2) {
            cargo(s,torsoY,torsoZ);
            leg(s);
            arm(s,torsoY,torsoZ);
        }
    }

    private void cab() {
        float slim=1-.245f*raise;
        p.pushPose();
        p.scale(slim,1-.355f*raise,1-.27f*raise);
        box(CAB,0,.06f,-.04f,2.28f,1.94f,1.73f);
        box(FRAME,0,-.65f,-.04f,2.31f,.32f,1.8f);
        // Raked screen, inset centre post, metal sun visor and two real wipers.
        at(0,.47f,.865f);
        rx(-8);
        box(FRAME,0,0,0,2.18f,.86f,.088f);
        for(int side=-1;side<=1;side+=2) {
            box(GLASS,.529f*side,0,.047f,1.026f,.765f,.024f);
            if (detail) {
                brace(FRAME,.32f*side,-.37f,.071f,.70f*side,-.24f,.071f,.034f,.03f);
                brace(FRAME,.20f*side,-.31f,.088f,.91f*side,-.22f,.088f,.027f,.032f);
            }
        }
        pop();
        box(CAB,0,1.012f,-.015f,2.33f,.19f,1.84f);
        box(CAB,0,1.17f,-.23f,2.12f,.19f,1.30f);
        box(FRAME,0,.904f,.936f,2.28f,.075f,.29f);
        box(CAB,0,-.158f,.872f,2.29f,.35f,.18f);
        box(BADGE,0,-.14f,.975f,.55f,.273f,.027f);
        box(FRAME,0,-.545f,.9f,1.58f,.48f,.22f);
        box(GRILLE,0,-.552f,1.02f,1.51f,.43f,.03f);
        for(int i=0;i<4;i++) {
            float y=-.382f-i*.105f;
            box(STEEL,0,y,1.046f,1.48f-.08f*i,.038f,.064f);
        }
        box(BLUE,0,-.942f,.836f,2.38f,.37f,.49f);
        box(STEEL,0,-1.12f,.97f,2.32f,.078f,.245f);
        box(GRILLE,0,-.95f,1.095f,1.27f,.23f,.026f);
        box(PLATE,0,-.95f,1.12f,.53f,.167f,.043f);
        for(int s=-1;s<=1;s+=2) {
            box(FRAME,s*.981f,-.533f,.934f,.445f,.454f,.19f);
            box(BEAM,s*.977f,-.534f,1.048f,.383f,.303f,.075f,lampLight);
            box(STRIPE,s*.9f,-.936f,1.092f,.42f,.118f,.026f);
            box(CAB,s*1.107f,-.015f,.03f,.111f,1.743f,1.565f);
            box(FRAME,s*1.169f,.49f,.177f,.023f,.79f,1.15f);
            box(GLASS,s*1.185f,.505f,.175f,.021f,.685f,1.05f);
            box(DOOR,s*1.184f,-.35f,.165f,.036f,.683f,1.03f);
            box(STEEL,s*1.221f,-.015f,-.209f,.065f,.044f,.22f);
            box(FRAME,s*.907f,-.143f,.971f,.378f,.074f,.027f);
            for(int i=0;i<3;i++)
                box(STOP,s*(.58f+.202f*i),1.06f,.92f,.121f,.059f,.058f,lampLight);
            at(s*1.15f,.70f,.698f);
            ry(s*74*open);
            box(FRAME,s*.126f,0,0,.33f,.044f,.055f);
            box(FRAME,s*.278f,-.19f,0,.189f,.405f,.123f);
            box(GLASS,s*.278f,-.17f,-.07f,.154f,.326f,.034f);
            pop();
            if (detail) {
                box(STEEL,s*1.18f,-.854f,.611f,.17f,.06f,.41f);
                box(FRAME,s*1.187f,.5f,-.56f,.052f,.73f,.1f);
                for(int j=0;j<3;j++) box(FRAME,s*1.172f,.585f-j*.11f,-.705f,.034f,.062f,.205f);
            }
        }
        pop();
    }

    private void head() {
        float emerge=ease(.43f,.86f);
        if (emerge<.01f) return;
        at(0,.32f+emerge*.84f,.012f);
        rx(-armourPitch*.65f);
        ry(sway*10);
        box(FRAME,0,-.324f,0,.45f,.32f,.463f);
        box(BLUE,0,0,0,.772f,.69f,.693f);
        box(FRAME,0,.035f,.348f,.689f,.386f,.105f);
        box(STEEL,0,-.176f,.443f,.442f,.288f,.113f);
        box(GRILLE,0,-.128f,.513f,.338f,.203f,.045f);
        box(CAB,0,.303f,-.012f,.813f,.14f,.724f);
        box(STEEL,0,.346f,-.015f,.165f,.12f,.802f);
        for(int s=-1;s<=1;s+=2) {
            at(s*.166f,.113f,.413f);
            rz(s*12);
            box(OPTIC,0,0,0,.272f,.083f,.05f,lampLight);
            box(CAB,0,.10f,0,.356f,.092f,.099f);
            pop();
            box(CAB,s*.357f,-.13f,.294f,.137f,.343f,.17f);
            if (detail) {
                wheel(s*.511f,.035f,.024f,.149f,.09f,s*30,false);
                brace(STEEL,s*.275f,-.27f,.395f,s*.353f,-.047f,.423f,.06f,.066f);
                box(OPTIC,s*.178f,.115f,.452f,.167f,.046f,.029f,lampLight);
            }
            box(BLUE,s*.45f,.007f,-.017f,.135f,.459f,.453f);
            box(STEEL,s*.467f,.29f,-.09f,.105f,.59f,.152f);
            box(OPTIC,s*.468f,.52f,-.008f,.072f,.108f,.043f,lampLight);
        }
        pop();
    }

    private void spine(float y,float z) {
        float hipY=1.46f-.62f*crouch+bob;
        float frameY=mix(stand,.72f,hipY);
        at(0,frameY,mix(stand,-.29f,0));
        box(BLUE,0,.02f,0,1.47f,.34f,mix(stand,4.98f,.903f));
        box(FRAME,0,.27f,0,1.005f,.345f,mix(stand,3.68f,.78f));
        box(CAB,0,-.08f,mix(stand,-.8f,.45f),.85f,.264f,.221f);
        if (stand>.25f) {
            box(STEEL,0,-.071f,.563f,.492f,.177f,.034f);
            box(GRILLE,0,-.071f,.604f,.399f,.113f,.041f);
            box(OPTIC,0,-.066f,.631f,.242f,.062f,.022f,lampLight);
        }
        for (int s=-1;s<=1;s+=2) {
            box(FRAME,.626f*s,-.18f,0,.2f,.237f,mix(stand,5.03f,.613f));
            box(STEEL,s*.912f,0,-.12f,.318f,.41f,mix(stand,1.235f,.483f));
            for(int k=-1;k<=1;k+=2)
                box(FRAME,s*.919f,0,-.12f+k*.33f*(1-.5f*stand),.33f,.423f,.064f);
        }
        pop();
        if (raise>.01f) {
            for (int s=-1;s<=1;s+=2) {
                brace(FRAME,s*.36f,frameY,0,s*.37f,y,z,.29f,.32f);
                brace(STEEL,s*.54f,frameY,-.135f,s*.653f,y,z-.30f,.121f,.131f);
            }
        }
    }

    // The empty dump body opens along the centre seam. Its flanks fold up into the shoulder guards.
    private void cargo(int s,float y,float z) {
        float spread=Mth.sin(raise*Mth.PI);
        at(s*mix(raise,1.101f,1.04f)+s*.28f*spread,
                mix(raise,1.715f,y+.31f),mix(raise,-1.228f,z-.796f));
        rx(mix(raise,0,72)+armourPitch*.45f);
        rz(s*open*-22);
        ry(-s*open*16);
        p.scale(1,1-.39f*raise,1-.49f*raise);
        box(BED,0,0,0,.13f,1.47f,3.795f);
        for(int k=-1;k<=1;k+=2) {
            box(CAB,0,.713f*k,0,.207f,.117f,3.87f);
            box(FRAME,0,.65f*k,0,.213f,.04f,3.864f);
        }
        for(int i=-3;i<=3;i++) box(CAB,s*.086f,0,.607f*i,.095f,1.41f,.118f);
        box(STRIPE,.144f*s,-.526f,0,.022f,.117f,3.65f);
        for(int i=-3;i<4;i++)
            box(STOP,s*.149f,-.72f,.572f*i,.052f,.093f,.173f,lampLight);
        // Fold each half gate and its step with the same pivot.
        at(0,0,-1.849f);
        ry(s*75*raise);
        box(CAB,-s*.553f,0,0,1.105f,1.456f,.117f);
        box(BED,-s*.566f,0,-.066f,.994f,1.24f,.042f);
        box(FRAME,-s*.567f,-.808f,0,1.134f,.208f,.21f);
        box(STOP,-s*.328f,-.808f,-.113f,.412f,.157f,.061f,lampLight);
        box(STRIPE,-s*.801f,-.782f,-.115f,.378f,.09f,.029f);
        pop();
        pop();
        // Floors hinge inwards to reveal a pair of exhaust towers.
        at(s*.52f,mix(raise,.972f,y+.044f),mix(raise,-1.23f,z-.781f));
        rx(87*raise);
        box(FRAME,0,0,0,1.12f,.123f,mix(raise,3.85f,1.61f));
        box(GRILLE,0,-.086f,0,.89f,.082f,mix(raise,3.62f,1.37f));
        pop();
        at(s*mix(raise,.92f,.74f),mix(raise,1.748f,y+.37f),mix(raise,.75f,z-.39f));
        rx(-12*raise);
        box(STEEL,0,0,0,.148f,1.836f,.148f);
        box(FRAME,0,.974f,0,.194f,.212f,.188f);
        for(int i=0;i<3;i++) box(BLUE,0,.164f+i*.234f,0,.16f,.059f,.165f);
        pop();
    }

    private void leg(int s) {
        float travel=s*Mth.cos(step)*speed;
        float lift=Math.max(0,-s*Mth.sin(step))*speed;
        float footX=s*(.547f+.15f*down);
        float footY=.234f+.33f*lift;
        float footZ=travel*.756f+.135f*s*up;
        float hipY=1.46f-.62f*crouch+bob;
        float kneeZ=.189f+footZ*.53f+.28f*lift+.18f*down;
        float kneeY=(hipY+footY)*.5f+.034f;
        float x=mix(stand,s*.484f,footX);
        float y=mix(stand,.54f,footY);
        float z=mix(stand,-2.334f,footZ);
        float kx=mix(stand,s*.484f,footX*.94f);
        float ky=mix(stand,.54f,kneeY);
        float kz=mix(stand,-1.057f,kneeZ);
        brace(BLUE,kx,ky,kz,s*.416f,mix(stand,.686f,hipY),mix(stand,-.39f,0),.442f,.438f);
        brace(FRAME,x,y,z,kx,ky,kz,.503f,.478f);
        brace(STEEL,x-.204f*s,y,z+.126f,kx-.198f*s,ky,kz+.168f,.122f,.115f);
        box(CAB,kx,ky,kz+.196f*stand,.495f,.29f,.253f);
        if (detail && stand>.4f) {
            box(STRIPE,kx,ky-.043f,kz+.197f*stand+.13f,.34f,.062f,.01f);
            brace(STEEL,x+s*.194f,y,z+.18f,kx+.183f*s,ky,kz+.144f,.079f,.079f);
        }
        at(x,y,z);
        rx(15*lift);
        box(BLUE,0,0,.178f*stand,.677f,.352f,.67f+.19f*stand);
        box(FRAME,0,-.151f,.197f*stand,.729f,.136f,.88f+.13f*stand);
        box(STEEL,0,-.017f,.652f*stand,.63f,.088f,.148f);
        if (detail) for(int i=-1;i<=1;i++)
            box(FRAME,.167f*i,.051f,.653f*stand,.048f,.19f,.142f);
        pop();
        // Tandem axles split into the outside of the shin and the knee. Keep the tyres grounded.
        float r=.54f-.208f*stand;
        for (int i=0;i<2;i++) {
            float wz=(i==0?z:kz)-stand*.234f;
            float wy=(i==0?y:ky)+stand*(i==0?.19f:.178f);
            float wx=mix(stand,1.02f,.905f)*s;
            wheel(wx,wy,wz,r,.393f-.147f*stand,spin+stand*36,true);
            if (detail && stand<.75f) {
                brace(FRAME,wx,wy,wz,s*.53f,wy,wz,.16f,.16f);
                box(FRAME,wx,wy-.056f,wz-.598f,.39f,.616f,.058f);
            }
            box(BLUE,wx,wy+r+.04f,wz,.446f-.139f*stand,.085f,2.04f*r);
        }
    }

    private void arm(int s,float torsoY,float torsoZ) {
        float shoulderX=s*(1.112f+.168f*up)+sway*.085f;
        float shoulderY=torsoY+.376f+.08f*up;
        float shoulderZ=torsoZ-.082f+.164f*down;
        float early=Mth.sin(up*Mth.PI);
        float drive=truck.getSmashReach();
        float rise=truck.getSmashRise();
        float arc=Mth.sin(Mth.PI*down)*(1-recovery);
        float hx=mix(up,s*1.305f,s*.884f);
        hx=mix(down,hx,s*DayunMotion.FIST_OFFSET);
        float hy=mix(up,1.47f+.17f*s*sway+bob,4.585f)+.22f*early;
        float hz=mix(up,.468f-.60f*s*Mth.cos(step)*speed,.26f)+early*1.34f;
        hy=mix(down,hy,rise+.378f)+arc*.364f;
        hz=mix(down,hz,drive)+arc*1.43f;
        float elbowX=s*(1.442f+.121f*up+.27f*early);
        float elbowY=mix(up,2.13f+bob,3.85f)-.144f*early;
        float elbowZ=mix(up,-.045f-.368f*s*Mth.cos(step)*speed,-.50f);
        elbowY=mix(down,elbowY,(shoulderY+hy)*.5f+.046f)+arc*.469f;
        elbowZ=mix(down,elbowZ,(shoulderZ+hz)*.5f-.246f)+arc*.632f;
        float flap=Mth.sin(arms*Mth.PI);
        float x=mix(arms,s*.72f,hx)+s*flap*.46f;
        float y=mix(arms,.632f,hy);
        float z=mix(arms,1.0f,hz);
        float ex=mix(arms,s*.746f,elbowX)+s*.36f*flap;
        float ey=mix(arms,.718f,elbowY);
        float ez=mix(arms,.36f,elbowZ);
        float sx=mix(arms,s*.80f,shoulderX);
        float sy=mix(arms,.81f,shoulderY);
        float sz=mix(arms,.057f,shoulderZ);
        brace(BLUE,sx,sy,sz,ex,ey,ez,.426f,.435f);
        brace(STEEL,sx+s*.136f,sy,sz+.236f,ex+s*.106f,ey,ez+.224f,.122f,.143f);
        brace(FRAME,ex,ey,ez,x,y,z,.446f,.424f);
        brace(STEEL,ex-.196f*s,ey,ez,x-.157f*s,y,z,.123f,.112f);
        brace(CAB,ex+s*.087f,ey,ez+.026f,mix(.69f,ex,x)+s*.084f,mix(.69f,ey,y),mix(.69f,ez,z),.497f,.51f);
        if (arms>.04f) {
            wheel(ex,ey,ez,.266f,.59f,up*120,false);
            at(sx,sy,sz);
            rz(s*(6+19*up));
            box(CAB,0,0,0,.667f,.569f,.809f);
            box(STEEL,0,.221f,0,.709f,.103f,.841f);
            box(STRIPE,0,-.112f,.409f,.523f,.098f,.049f);
            pop();
        }
        // Front axle swings out to the forearm. Its hub remains visible when the fists meet.
        float wx=mix(arms,s*1.093f,mix(.457f,ex,x)+s*.528f)+flap*s*.548f;
        float wy=mix(arms,.535f,mix(.457f,ey,y));
        float wz=mix(arms,1.489f,mix(.457f,ez,z));
        wheel(wx,wy,wz,.524f-.166f*arms,.318f-.047f*arms,spin+up*134,true);
        if (arms<.8f) {
            at(wx,wy,wz);
            rx(arms*80);
            float cover=1-DayunMotion.smooth(arms/.8f);
            p.scale(cover,cover,cover);
            for (int k=-2;k<=2;k++) {
                at(s*.091f,0,0);
                rx(25*k);
                box(FRAME,0,.565f,0,.238f,.084f,.275f);
                box(STEEL,s*.117f,.575f,0,.032f,.033f,.251f);
                pop();
            }
            pop();
        }
        if (detail && arms>.6f) {
            brace(STEEL,mix(.45f,ex,x),wy,wz,wx,wy,wz,.208f,.205f);
            brace(STEEL,ex+s*.265f,ey,ez+.224f,x+s*.224f,y+.072f,z+.267f,.075f,.075f);
            brace(BLUE,ex+s*.265f,ey,ez+.224f,mix(.512f,ex,x)+s*.246f,
                    mix(.512f,ey,y),mix(.512f,ez,z)+.246f,.123f,.119f);
        }
        at(x,y,z);
        rx(12*arms-105*up+93*down);
        rz(s*8*up*(1-down));
        box(BLUE,0,0,0,.578f,.562f,.546f);
        box(STEEL,0,-.236f,0,.613f,.108f,.634f);
        for(int i=-1;i<=1;i++) {
            box(FRAME,i*.213f,-.083f,.232f,.192f,.497f,.297f);
            box(STEEL,i*.213f,-.185f,.386f,.174f,.175f,.043f);
            box(BLUE,i*.213f,-.317f,.096f,.192f,.12f,.485f);
        }
        box(FRAME,-s*.298f,.08f,.092f,.207f,.256f,.374f);
        pop();
    }
}

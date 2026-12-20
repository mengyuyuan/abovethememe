package com.abovethememe.client.longji;

import com.abovethememe.core.longji.CarriageMotion.Frame;
import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;

/** Bronze burial coach. Pivot about the seated hips so the driver stays on the saddle. */
final class CarriageHull {
    private static final int BLACK=0x121324, VERDIGRIS=0x15353c, EDGE=0xb27735, RED=0x96222a;
    private CarriageHull() {}

    static Cuboids draw(Cuboids root,Frame f,boolean giant,SpineScene.Detail detail) {
        boolean near=detail==SpineScene.Detail.CLOSE;
        double drive=f.pace(),beat=f.phase(),rise=f.lift();
        double pitch=-5.8*f.surge()-8.2*rise+5.7*f.land()+.97*Math.sin(beat-1);
        double roll=7.4*f.lean()+.82*Math.cos(beat*.53);
        double deck=(giant?2.065:1.465)+.041*Math.sin(beat*.82)-.21*f.land();
        Cuboids p=root.at("coach",0,deck,0).roll(roll).pitch(pitch).size(giant?1.04:.83).at(0,0,-1.72);
        int hot=mix(0x52e3ce,0xffdf79,.22+.67*drive+.47*f.surge());
        // Tapered foot, recessed reliquary, overhanging lid and the nine vertebrae.
        p.box(0,-.74,0,3.15,.96,4.84,BLACK,BRONZE);
        for(int i=0;i<4;i++) {
            double w=2.83+.21*i;
            p.box(0,-1.42+i*.102,0,w,.122,4.47+i*.195,i==1||i==3?EDGE:BLACK,i%2==1?METAL:BRONZE);
        }
        p.light(0,-1.493,0,2.58,.047,4.28,hot);
        p.box(0,-.235,0,3.61,.19,5.11,VERDIGRIS,BRONZE);
        p.box(0,-.112,0,3.74,.094,5.17,GOLD,METAL);
        p.box(0,-.045,0,3.51,.094,4.99,BLACK,BRONZE);
        p.box(0,.013,1.64,2.56,.094,1.54,0x651d28,PLATE);
        p.box(0,.098,-.85,2.96,.18,3.36,VERDIGRIS,BRONZE);
        p.box(0,.217,-.85,2.71,.093,3.16,BLACK,BRONZE);
        p.light(0,.278,-.86,.051,.047,3.17,hot);
        for(int j=0;j<9;j++) {
            double u=j/8., z=-2.22+2.71*u;
            double power=Math.pow(.5+.5*Math.cos(beat*1.7-j*.72),4);
            Cuboids joint=p.at("backbone",0,.298,z);
            joint.box(0,0,0,.316,.088,.216,EDGE,BRONZE);
            joint.light(0,.056,0,.21,.043,.105,mix(0xa55b2b,0xfff7b5,power+.25));
            for(int s=-1;s<=1;s+=2) {
                double length=.51+.62*Math.sin(.21+u*2.83);
                joint.at(s*.1,.026,0).yaw(-s*15).box(s*length*.5,0,0,length,.082,.095,
                        power>.68?hot:EDGE,power>.68?LIGHT:METAL);
            }
        }
        for(int s=-1;s<=1;s+=2) {
            p.box(s*1.603,-.681,0,.107,.737,4.93,VERDIGRIS,BRONZE);
            p.box(s*1.672,-.673,0,.056,.476,4.65,EDGE,INLAY);
            p.box(0,-.68,s*2.46,3.25,.713,.144,VERDIGRIS,BRONZE);
            p.box(0,-.68,s*2.55,3.16,.419,.076,EDGE,INLAY);
            for(int end=-1;end<=1;end+=2) {
                double y=-.682+end*.342;
                p.box(s*1.69,y,0,.096,.103,5.07,GOLD,METAL);
                p.box(0,y,s*2.57,3.48,.106,.088,GOLD,METAL);
                p.light(s*1.747,y+.071,0,.055,.031,5.03,hot);
                p.light(0,y+.071,s*2.622,3.42,.03,.044,hot);
                Cuboids ward=p.at("ward",s*1.57,-.63,end*2.427);
                ward.box(0,0,0,.349,1.285,.37,EDGE,BRONZE);
                ward.box(0,.611,0,.455,.218,.458,GOLD,METAL);
                ward.box(0,.792,0,.296,.176,.297,ENAMEL,GLYPH);
                if(near) ward.box(0,0,end*.191,.244,.502,.044,GOLD,GLYPH);
            }
            Cuboids seal=p.at("seal_lock",0,-.655,s*2.631).roll(45);
            seal.box(0,0,0,.849,.849,.147,BLACK,BRONZE);
            seal.box(0,0,s*.092,.712,.712,.09,GOLD,GLYPH);
            seal.light(0,0,s*.156,.193,.193,.061,hot);
            // Paired swept crown rails with long, independently hinged lappets.
            for(int k=0;k<3;k++) {
                var fin=p.at("pinion",s*(1.49+.099*k),-.44+.219*k,-1.69-.26*k)
                        .yaw(-s*(19+5*k)).pitch(13+k*11);
                double length=1.53+.34*k;
                fin.box(0,0,-length*.5,.246,.39,length,BLACK,BRONZE);
                fin.box(s*.136,.039,-length*.5,.061,.185,length,EDGE,INLAY);
                fin.box(0,.195,-length*.51,.302,.062,length*1.04,GOLD,METAL);
                fin.light(0,.085,-length,.229,.186,.138,hot);
            }
            if(detail==SpineScene.Detail.FAR) continue;
            for(int k=0;k<2;k++) {
                var skeg=p.at("skeg",s*(1.397+.16*k),-1.365+.144*k,-.118).pitch(-2);
                skeg.box(0,0,0,.161,.174,5.4,BLACK,BRONZE);
                skeg.light(0,-.074,0,.131,.062,5.412,hot);
            }
            for(int k=0;k<3;k++) {
                Cuboids clip=p.at("ward",s*1.728,-.669,k*1.76-1.76);
                clip.box(0,0,0,.211,.943,.212,BLACK,BRONZE);
                clip.at(s*.138,0,0).pitch(45).box(0,0,0,.113,.478,.478,GOLD,GLYPH);
            }
            streamer(p,s,f,near);
        }
        if(near) for(int j=-4;j<=4;j++) {
            var stud=p.at("inlay",j*.297,-.184,2.612).roll(45);
            stud.box(0,0,0,.162,.162,.067,GOLD,METAL);
            stud.light(0,0,.041,.109,.109,.058,Procession.kind(j+4).trim);
        }
        return p;
    }

    private static void streamer(Cuboids p,int side,Frame f,boolean close) {
        var pole=p.at("silk",side*1.808,.48,-2.667);
        pole.box(0,0,0,.099,1.13,.11,EDGE,BRONZE);
        pole.at(0,.56,0).roll(45).box(0,0,0,.243,.243,.177,GOLD,GLYPH);
        int steps=close?12:6;
        var a=new Vector3f();
        for(int i=1;i<=steps;i++) {
            double q=i/(double)steps, wave=f.phase()*1.61-q*6.8+side*.65;
            double x=side*(.52*q+q*.24*Math.cos(wave))+.96*q*q*f.lean();
            double y=q*(-1.22+1.26*f.pace()-.68*f.lift()+.36*Math.sin(wave));
            double z=-q*(1.31+2.39*f.pace());
            Vector3f b=new Vector3f((float)x,(float)y,(float)z);
            Cuboids cloth=pole.span("silk",a,b).roll(11*Math.sin(wave+.7));
            double depth=a.distance(b)+.041, height=.53*(1-.76*ease(q,.62,1));
            cloth.box(0,0,0,.046,height,depth,i%2==0?RED:0x7e1828,HAIR);
            cloth.box(0,height*.41,0,.054,.045,depth,GOLD,METAL);
            if(close && i<6) cloth.box(0,-.04,0,.053,height*.64,depth*.83,0xdd9844,GLYPH);
            a=b;
        }
    }
}

package com.abovethememe.client.longji;

import org.joml.Vector3f;

import static com.abovethememe.client.longji.Cuboids.*;
import static com.abovethememe.client.longji.SpineScene.Detail;

/** Nine moving harnesses. The front rank bends into a turn before the rear of the train,
 * and the inside row shortens its stride while the outside row stretches. */
public final class CarriageScene {
    private CarriageScene() {}
    private static final String[] REINS={"rein0","rein1","rein2","rein3","rein4","rein5","rein6","rein7","rein8"};

    public static void draw(Cuboids.Sink sink,double t,double pace,double turn,boolean giant,Detail detail) {
        Cuboids root=new Cuboids(sink);
        boolean near=detail==Detail.CLOSE;
        double s=giant?1.04:.83;
        double deck=giant?2.065:1.465;
        var coffin=root.at("coach",0,deck,-1.12*s).roll(3.5*turn).pitch(1.3*pace).size(s);
        Procession.coffin(coffin,t+220,0,.64+.36*pace,near);
        double pull=.25+.74*pace;
        Vector3f[] leaders=new Vector3f[2];
        for(int i=0;i<9;i++) {
            int side=i==8?0:i%2==0?-1:1;
            int rank=i/2;
            double phase=t*.34-1.6*rank+.89*side;
            double stride=1+turn*side*.28;
            double step=pace*stride*Math.sin(phase);
            double along=3.46+rank*2.63+.51*pace+.38*step+.52*turn*side;
            double bend=turn*along*along*.015;
            double x=side*(2.46+rank*1.31+.15*Math.sin(.09*t+rank)) - bend;
            double y=(i==8?3.83:.17+.47*rank)+.12*Math.sin(phase*.42)
                    +.33*pace*Math.abs(Math.cos(phase))+.22*turn*side;
            var kind=Procession.kind(i);
            var dragon=root.at("runner",x,y,along)
                    .yaw(7*side-(7+rank*5)*turn+3.8*step).pitch(5+pace*18+5*step)
                    .roll(4*step+turn*13).size(i==8?.069:.053);
            double effort=.24+.41*pace+(.095+.232*pace)*Math.cos(phase);
            var anchors=DragonRig.draw(dragon,kind,new DragonRig.Pose(t+i*5.67,effort,
                    .84+.16*pace,.86+.14*pace,0,DragonRig.Stance.TOWING,near && rank<2),detail==Detail.FAR);
            if(rank==3) leaders[(side+1)/2]=anchors.buckle();
            var start=coffin.point(side*(1.64-.187*rank),-.48+.088*rank,1.59);
            if(i==8) {
                // The leader is harnessed to the high pair. Keep the driver's sightline clear.
                for(int k=-1;k<=1;k+=2)
                    Procession.chain(root,REINS[i],leaders[(k+1)/2],
                            anchors.palm(-k),.38,pull,t+270,detail);
            } else {
                Procession.chain(root,REINS[i],start,anchors.buckle(),.36+.095*rank,pull,t+270,detail);
            }
            if(pace>.04 && detail!=Detail.FAR) {
                var tail=root.at("slip",x,y+.22,along).yaw(-19*turn);
                for(int k=-1;k<=1;k+=2) {
                    double w=.019+.019*pace;
                    tail.at(k*.25,.08,0).pitch(-7).light(0,.02,-.8*pace,w,w,1.84*pace,
                            k<0?kind.trim:0xffde99);
                }
            }
        }
        if(pace>.05) for(int side=-1;side<=1;side+=2) {
            var skid=coffin.at("slip",side*1.35,-1.47,-.75).yaw(-9*turn);
            for(int n=0;n<(near?12:4);n++) {
                double u=(t*.09+n*.61803)%1, w=.044*(1-u);
                skid.at(side*(.27*Math.sin(33*n)+.51*u),.47*u*u,-u*pace*5.5).pitch(u*17)
                        .light(0,0,0,w,w,.14+pace*(1-u)*.86,n%3==0?0x73dcce:0xffcd6a);
            }
        }
    }
}

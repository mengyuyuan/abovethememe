package com.abovethememe.core.longji;

import com.abovethememe.client.longji.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static com.abovethememe.core.longji.SpineForm.*;
import static org.junit.jupiter.api.Assertions.*;

class SpineSceneTest {
    private static final class Check implements Cuboids.Sink {
        final Set<String> chains=new HashSet<>();
        int boxes,spineLights;
        @Override public void box(String name,Matrix4f m,float x,float y,float z,
                                  float w,float h,float d,int color,int tile) {
            assertTrue(m.isFinite() && m.determinant3x3()>0 && Float.isFinite(x+y+z),name);
            assertTrue(w>0 && h>0 && d>0 && Float.isFinite(w+h+d),name);
            assertTrue(tile>=0 && tile<8);
            if(name.startsWith("chain_")) chains.add(name);
            if(name.equals("golden_spine") && tile==Cuboids.LIGHT) spineLights++;
            boxes++;
        }
    }

    @Test void timingAndControlsMatch() {
        assertEquals(RISE,reveal(8));
        for(int i=0;i<COUNT;i++) {
            assertEquals(i,ranks(reveal(i)-.1));
            assertEquals(i+1,ranks(reveal(i)));
            assertEquals(0,growth(reveal(i),i));
            assertEquals(1,growth(reveal(i)+10,i));
            assertEquals((i+1)/9.0,mass(reveal(i)+10),1e-6);
        }
        assertEquals(0,ranks(NINE.duration));
        assertEquals(1,mass(NINE.duration));
        assertEquals(0,lift(NINE.duration));
        assertEquals(0,advance(PULL));
        assertTrue(advance(SLAM)>.94);
        assertEquals(0,advance(NINE.duration));
        for(var mode:SpineForm.values()) {
            assertSame(mode,SpineForm.decode(mode.ordinal()));
            assertEquals(0,SpineScene.opacity(mode,mode.duration));
            assertEquals(0,SpineScene.opacity(mode,0));
        }
        assertEquals(0,travel(RELEASE));
        assertEquals(1,travel(IMPACT));
        for(int i=RELEASE;i<IMPACT;i++) assertTrue(travel(i)<travel(i+1));
        assertTrue(PULL>GRASP && SLAM>PULL && SLAM<NINE.duration);
    }

    @Test void allChainsRemainAttachedThroughTheRow() {
        assertEquals(9,DragonKind.values().length);
        for(double t:new double[]{FIRST+6,reveal(4)+8,RISE+1.5,GRASP,PULL+.75,SLAM,SLAM+10}) {
            int last=Integer.MAX_VALUE;
            for(var lod:SpineScene.Detail.values()) {
                Check c=new Check();
                SpineScene.draw(c,NINE,t,AIM,0,lod);
                assertEquals(Math.min(8,ranks(t)),c.chains.size());
                if(t>=GRASP) assertEquals(13,c.spineLights);
                assertTrue(c.boxes<last);
                last=c.boxes;
            }
        }
    }

    @Test void skinLayersFollowTheRiderAndDoNotSampleAdjacentTexels() {
        for(boolean slim:new boolean[]{false,true}) for(int mask:new int[]{0,127}) {
            for(double t:new double[]{0,29.8,93,149,171,206.99}) {
                int[] count={0};
                var points=new Vector3f[]{new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
                RiderRig.skin(new SkinMesh((x,y,z,r,g,b,a,u,v,nx,ny,nz)->{
                    assertTrue(u>0 && v>0 && u<1 && v<1 && Float.isFinite(x+y+z));
                    int i=count[0]++%4;
                    points[i].set(x,y,z);
                    if(i==3) {
                        var ab=points[1].sub(points[0],new Vector3f());
                        var ad=points[3].sub(points[0],new Vector3f());
                        assertTrue(ab.cross(ad).dot(new Vector3f(nx,ny,nz))>0);
                    }
                },slim,mask),t,lift(t));
                assertTrue(count[0]>0 && count[0]%24==0);
                var c=new Check();
                RiderRig.ornament(c,t,lift(t));
                if(t>=20 && t<190) assertTrue(c.boxes>20);
            }
        }
    }

    @Test void visibleFacesHaveOutwardWindingEvenForVerticalShots() {
        var eye=new Vector3f(2.5f,4,-13);
        for(var form:SpineForm.values()) {
            for(double y:new double[]{-26,0,26}) {
                Vector3f[] points={new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
                int[] count={0};
                GhostMesh mesh=new GhostMesh((x,h,z,r,g,b,a,u,v,nx,ny,nz)->{
                    int j=count[0]++%4;
                    points[j].set(x,h,z);
                    assertTrue(u>=0 && u<=1 && v>=0 && v<=1 && a>0 && a<=255);
                    if(j==3) {
                        var n=new Vector3f(nx,ny,nz);
                        var edge=points[1].sub(points[0],new Vector3f());
                        var up=points[3].sub(points[0],new Vector3f());
                        assertTrue(edge.cross(up).dot(n)>0);
                        assertEquals(1,n.length(),1e-4);
                        assertTrue(eye.sub(points[0],new Vector3f()).dot(n)>-1e-5);
                    }
                },eye,1);
                double t=switch(form) {
                    case NINE -> PULL;
                    case STOMP -> 5;
                    case PUNCH -> 3.75;
                    case FUSE -> 16;
                    case DRAGON -> RELEASE+3.25;
                };
                SpineScene.draw(mesh,form,t,form==NINE?AIM:0,y,SpineScene.Detail.CLOSE);
                assertTrue(count[0]>0 && count[0]%4==0);
            }
        }
    }
}

package com.abovethememe.client.vfx;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class WindExposureTest {
    private static Vector3f[] screen(float z,float low,float high) {
        return new Vector3f[]{new Vector3f(-.34f,low,z),new Vector3f(.34f,low,z),
                new Vector3f(.34f,high,z),new Vector3f(-.34f,high,z)};
    }

    @Test void onlyThePartDownwindOfTheShieldIsDelayed() {
        var g = new WindExposure(0,-1);
        g.reset(.6f,1.9f);
        var shield = screen(.5f,.52f,1.62f);
        float open = g.sheltered(.03f,1.3f,.18f,0,1);
        float feet = g.sheltered(.03f,.19f,.18f,0,1);
        g.project(shield,true);
        assertTrue(g.shielded(.03f,1.3f,.18f));
        assertFalse(g.shielded(.03f,1.3f,.66f));
        assertFalse(g.shielded(.56f,1.3f,.18f));
        assertFalse(g.shielded(.03f,.19f,.18f));
        assertTrue(g.sheltered(.03f,1.3f,.18f,0,1) > open+.5f);
        assertEquals(feet,g.sheltered(.03f,.19f,.18f,0,1));
        var back = new WindExposure(0,1);
        back.reset(.6f,1.9f);
        back.project(shield,true);
        assertFalse(back.shielded(.03f,1.3f,.18f));
        g.reset(.6f,1.9f);
        assertFalse(g.shielded(.03f,1.3f,.18f));
    }

    @Test void animatedLimbAndSlabCastDistinctShadows() {
        var g = new WindExposure(0,1);
        g.reset(1,2);
        float lee = g.sheltered(.1f,1.4f,.25f,0,1);
        float near = g.sheltered(.1f,1.4f,-.25f,0,-1);
        assertTrue(near+.2f<lee);
        g.project(screen(-.25f,1,1.6f),false);
        assertTrue(lee+.13f<g.sheltered(.1f,1.4f,.25f,0,1));
        assertEquals(near,g.sheltered(.1f,1.4f,-.25f,0,-1));
        float shin = g.sheltered(.1f,.21f,-.25f,0,-1);
        g.obstacle(-.5f,0,-2,.5f,.5f,-1);
        assertTrue(shin+.45f<g.sheltered(.1f,.21f,-.25f,0,-1));
        assertEquals(near,g.sheltered(.1f,1.4f,-.25f,0,-1));
    }

    @Test void diagonalGustAndBlockingItemWithoutAModelFollowTheFacing() {
        for (int i=0;i<8;i++) {
            float x=(float)Math.sin(i*Math.PI/4), z=(float)Math.cos(i*Math.PI/4);
            var g = new WindExposure(x,z);
            g.reset(.62f,1.85f);
            g.blockingPlane(-x,-z,i%2==0);
            assertTrue(g.shielded(0,1.1f,0));
            assertFalse(g.shielded(0,.23f,0));
            g.reset(.62f,1.85f);
            g.blockingPlane(x,z,true);
            assertFalse(g.shielded(0,1.1f,0));
        }
    }

    @Test void changingCoverNeverRestoresLostLayers() {
        for (int hz:new int[]{15,30,60,165}) {
            float lag=0;
            int layer=0;
            for (int i=1;i<=hz*5;i++) {
                float p=i/(5f*hz);
                float old = .17f+lag;
                if (p-1f/(5*hz)<old)
                    lag=WindExposure.delay(lag,1f/(5*hz),p<.23f || p>.47f ? .91f : .08f);
                int current=WindExposure.layer(p,.17f+lag);
                assertTrue(current==layer || current==layer+1);
                if (p<.23f) assertEquals(0,current);
                if (p>.42f && p<.53f) assertEquals(1,current);
                layer=current;
            }
            assertEquals(3,layer);
        }
    }
}

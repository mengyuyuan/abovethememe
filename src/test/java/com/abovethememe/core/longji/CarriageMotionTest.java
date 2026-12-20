package com.abovethememe.core.longji;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CarriageMotionTest {
    @Test void wakeFollowsOldRouteThroughTurnAndResetsOnTeleport() {
        var motion=new CarriageMotion();
        motion.tick(0,0,0,0,0,0,0);
        motion.tick(0,0,1,0,1,0,0);
        motion.tick(-1,.5,1,90,1,1,.5);
        var point=motion.wake(1,1,0,0,0);
        assertEquals(0,point.x,1e-5);
        assertEquals(-.5,point.y,1e-5);
        assertEquals(-1,point.z,1e-5);
        assertTrue(motion.frame(1).turn()>motion.frame(1).lean());
        motion.tick(120,10,100,90,0,0,0);
        assertEquals(0,motion.length());
    }

    @Test void accelerationCannotResetTheStrideAndLandingIsTransient() {
        var motion=new CarriageMotion();
        double phase=0;
        for(int t=0;t<50;t++) {
            motion.tick(0,t==6?.4:0,Math.min(t,12),t==1?-179:179,t<12?.73:0,0,
                    t==6?.4:t==7?-.4:0);
            assertEquals(phase,motion.frame(0).phase(),1e-6);
            phase=motion.frame(1).phase();
            assertTrue(motion.frame(.7).phase()<phase);
            if(t==8) assertTrue(motion.frame(1).land()>.5);
            if(t==13) assertTrue(motion.frame(1).surge()<0);
        }
        assertTrue(motion.frame(.5).land()<.01);
        assertTrue(motion.length()<25);
    }
}

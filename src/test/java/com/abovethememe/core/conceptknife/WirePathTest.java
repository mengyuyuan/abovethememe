package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static com.abovethememe.core.conceptknife.WirePath.*;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class WirePathTest {
    @Test void passengerMovementFollowsViewInAllFourDirections() {
        for (Direction look:Direction.Plane.HORIZONTAL) {
            float yaw=look.toYRot();
            assertEquals(look,intent(yaw,0,1));
            assertEquals(look.getOpposite(),intent(yaw,0,-1));
            assertEquals(look.getCounterClockWise(),intent(yaw,1,0));
            assertEquals(look.getClockWise(),intent(yaw,-1,0));
        }
    }

    @Test void rejectInvalidInputAndStickDrift() {
        assertNull(intent(Float.NaN,0,1));
        assertNull(intent(30,0,Float.POSITIVE_INFINITY));
        assertNull(intent(180,2,1));
        assertNull(intent(-90,.03f,.04f));
        assertNull(choose(null,EAST,false,bit(EAST)));
    }

    @Test void playersCanChooseAnyConnectedArmAfterReleasingMovement() {
        for (Direction d:Direction.Plane.HORIZONTAL) {
            for (int mask=0;mask<16;mask++) {
                assertEquals((mask&bit(d))==0?null:d,choose(d,d.getOpposite(),false,mask));
            }
        }
    }

    @Test void holdingForwardTakesOneElbowButNeverBacktracksOrGuessesAtJunctions() {
        assertEquals(EAST,choose(SOUTH,SOUTH,true,bit(NORTH)|bit(EAST)));
        assertEquals(EAST,choose(SOUTH,EAST,true,bit(WEST)|bit(EAST)));
        assertNull(choose(SOUTH,SOUTH,true,bit(NORTH)|bit(EAST)|bit(WEST)));
        assertNull(choose(SOUTH,SOUTH,true,bit(NORTH)));
        assertNull(choose(SOUTH,NORTH,true,bit(SOUTH)));
        assertEquals(SOUTH,choose(SOUTH,EAST,true,15));
    }

    @Test void repeaterCrossingWaitsAtItsCenterForTwoTicksPerSetting() {
        var start=new BlockPos(44,42,55);
        var out=start.south(2);
        assertTrue(bridge(start,out));
        assertFalse(bridge(start,start.south().above()));
        for (int setting=1;setting<=4;setting++) {
            int wait=2*setting;
            var center=travel(start,out,STEP_TICKS,wait);
            assertEquals(start.getZ()+1.5,center.z,1e-6);
            for (int time=STEP_TICKS;time<=STEP_TICKS+wait;time++)
                assertEquals(center,travel(start,out,time,wait));
            assertEquals(point(start,out,1),travel(start,out,2*STEP_TICKS+wait,wait));
        }
    }

    @Test void theSameStepCanBeClimbedAndDescendedWithoutCuttingThroughItsSupport() {
        var a=new BlockPos(-2,15,-4);
        for (Direction direction:Direction.Plane.HORIZONTAL) {
            var b=a.relative(direction).above();
            var origin=Vec3.atBottomCenterOf(a);
            for (int index=0;index<=100;index++) {
                double t=index/100d;
                Vec3 p=point(a,b,t);
                assertEquals(0,p.distanceTo(point(b,a,1-t)),1e-7);
                if (p.y < b.getY()) {
                    assertTrue(Math.abs(p.x-origin.x)<.38 && Math.abs(p.z-origin.z)<.38);
                }
            }
            assertEquals(Vec3.atBottomCenterOf(a).add(0,.06,0),point(a,b,0));
            assertEquals(0,Vec3.atBottomCenterOf(b).add(0,.06,0).distanceTo(point(a,b,1)),1e-7);
        }
    }
}

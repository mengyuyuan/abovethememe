package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import static com.abovethememe.core.dayun.SurfaceGrid.*;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceCombatTest {
    private static final BlockPos B=new BlockPos(-14,72,35);
    private static final AABB UNIT=new AABB(0,0,0,1,1,1);

    @Test void projectilesUnfoldBothEndsAndCannotCrossASeveredLine() {
        var box=new SurfaceGeometry(b->List.of(UNIT),B);
        var a=new Point(B,UP,new Vec3(.1,0,.2));
        var b=new Point(B,EAST,new Vec3(0,.15,.2));
        var aim=SurfaceCombat.bearing(a,b,box,Edge::outside);
        assertNotNull(aim);
        assertEquals(.75,aim.x,1e-5);
        var ret=box.walk(a,aim,Edge::outside,aim);
        assertEquals(0,ret.point().world().distanceTo(b.world()),1e-5);
        assertEquals(-.75,ret.head().y,1e-5);
        assertNull(SurfaceCombat.bearing(a,b,box,edge->null));
    }

    @Test void belowAChippedEdgeArrowsStillRespectCuts() {
        var slab=new AABB(0,0,0,1,.5,1);
        var map=new SurfaceGeometry(p->p.getY()==B.getY()?List.of(slab):List.of(),null);
        var a=new Point(B,UP,new Vec3(.4,-.5,0));
        var b=new Point(B.east(),UP,new Vec3(-.3,-.5,0));
        var ray=SurfaceCombat.bearing(a,b,map,Edge::straight);
        assertNotNull(ray);
        assertEquals(.3,ray.length(),1e-5);
        assertNull(SurfaceCombat.bearing(a,b,map,e->null));
    }

    @Test void aimIncludesTheRiserBetweenTwoTreadsOfTheSameStair() {
        var lower=new AABB(0,0,0,1,.5,1);
        var upper=new AABB(.5,.5,0,1,1,1);
        var map=new SurfaceGeometry(p->List.of(lower,upper),B);
        var a=new Point(B,UP,new Vec3(-.25,-.5,0));
        var b=new Point(B,UP,new Vec3(.25,0,0));
        var ray=SurfaceCombat.bearing(a,b,map,Edge::outside);
        assertNotNull(ray);
        assertEquals(1,ray.length(),1e-5);
        assertEquals(0,map.walk(a,ray,Edge::outside,null).point().world().distanceTo(b.world()),1e-5);
    }

    @Test void carryingThrottleOverTwoTurnsDoesNotReverseTheVehicle() {
        var truck=new SurfaceDrive();
        var box=new SurfaceGeometry(b->List.of(UNIT),B);
        var p=new Point(B,UP,Vec3.ZERO);
        for (int i=0;i<5;i++) {
            var step=truck.steer(p.face(),0,0,1,0,false);
            var result=box.walk(p,step,Edge::outside,truck.nose());
            truck.arrive(result);
            p=result.point();
            assertEquals(0,truck.nose().dot(normal(p.face())),1e-7);
        }
        assertEquals(DOWN,p.face());
        assertTrue(truck.steer(DOWN,0,0,1,0,false).z<-.4);
        assertTrue(truck.steer(DOWN,0,0,-1,0,false).z>0);
    }

    @Test void sustainedSteeringHoldsACourseAndLetsGoOfTheThrottle() {
        var truck=new SurfaceDrive();
        for (int i=0;i<40;i++) {
            var v=truck.steer(UP,180,25,0,-1,false);
            assertTrue(v.x>.3);
            assertEquals(0,v.z,1e-7);
        }
        for (int i=0;i<40;i++) {
            var v=truck.steer(UP,180,25,1,-1,false);
            assertTrue(v.x>0 && v.z<0);
            assertEquals(-truck.nose().z,truck.nose().x,1e-7);
            assertTrue(v.length()<=.480001);
        }
        for (int i=0;i<6;i++) truck.steer(UP,180,25,1,0,false);
        assertEquals(-.48,truck.steer(UP,-180,25,1,0,false).z,.001);
        assertTrue(truck.steer(UP,-180,25,0,0,false).length()<.08);
        assertEquals(Vec3.ZERO,truck.steer(UP,-180,25,0,0,false));
        assertTrue(truck.steer(UP,-90,25,1,0,false).x>.3);
    }

    @Test void aDownwardCameraDoesNotReverseOnWallContact() {
        var truck=new SurfaceDrive();
        truck.steer(UP,180,50,1,0,false);
        truck.arrive(new Result(new Point(B,SOUTH,Vec3.ZERO),false,null,normal(UP)));
        assertTrue(truck.steer(SOUTH,180,50,1,0,false).y>0);
        assertEquals(180,truck.screenYaw(),.001);
        assertTrue(truck.steer(SOUTH,180,50,0,-1,false).x>0);
        assertEquals(270,truck.screenYaw(),.001);
        truck.arrive(new Result(new Point(B,SOUTH,Vec3.ZERO),false,null,truck.nose()));
        assertTrue(truck.steer(SOUTH,180,50,1,0,false).y>0);
        assertTrue(truck.steer(SOUTH,180,-60,1,0,false).y>0);
        assertTrue(truck.steer(SOUTH,180,60,1,0,false).y<0);
    }

    @Test void boostSlidesWhileTheBodyAlreadyTurnsAndStopsAtAnEdge() {
        var truck=new SurfaceDrive();
        for(int i=0;i<8;i++) truck.steer(UP,0,0,1,0,true);
        var drift=truck.steer(UP,0,0,1,1,true);
        assertTrue(truck.nose().x>drift.x && drift.x>0);
        assertTrue(drift.length()<=.92);
        var p=new Point(B,UP,Vec3.ZERO);
        truck.arrive(new Result(p,true,null,truck.nose()));
        assertEquals(Vec3.ZERO,truck.steer(UP,0,0,0,0,false));
    }

    @Test void roadJoinsMeetAtOutsideAndInsideCreases() {
        var floor=new DayunSurfacePath.Tile(B.above(),UP);
        for(var wall:List.of(new DayunSurfacePath.Tile(B.east(),EAST),new DayunSurfacePath.Tile(B.above(),WEST))) {
            assertEquals(EAST,floor.towards(wall));
            assertEquals(0,floor.crease(wall).distanceTo(wall.crease(floor)),1e-6);
        }
    }
}

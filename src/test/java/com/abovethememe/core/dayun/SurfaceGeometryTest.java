package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static com.abovethememe.core.dayun.SurfaceGrid.*;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceGeometryTest {
    static final BlockPos O=BlockPos.ZERO;
    static final Vec3 E=normal(EAST);
    static final AABB CUBE=new AABB(0,0,0,1,1,1);
    static final AABB HALF=new AABB(0,0,0,1,.5,1);
    static final AABB RISER=new AABB(.5,.5,0,1,1,1);
    static SurfaceGeometry geometry(List<AABB> a,List<AABB> b) {
        var blocks=Map.of(O,a,O.east(),b);
        return new SurfaceGeometry(p->blocks.getOrDefault(p,List.of()),null);
    }

    @Test void aHalfSlabHasARealTopAndJustHalfAMetreOfWall() {
        var shape=geometry(List.of(HALF),List.of());
        var at=shape.snap(O,UP,new Vec3(.7,1,.5));
        var pose=FoldMap.Pose.at(at,E);
        assertEquals(-.5,pose.depth(),1e-6);
        assertEquals(.5,pose.point(O,UP).world().y,1e-6);
        var step=shape.walk(at,E.scale(.9),Edge::outside,E);
        assertEquals(DOWN,step.point().face());
        assertEquals(.9,step.point().world().x,1e-6);
        assertEquals(0,step.point().world().y,1e-6);
        assertEquals(-1,step.head().x,1e-6);
    }

    @Test void stairRiserAndTreadUnfoldAndReverseWithoutTeleports() {
        var shape=geometry(List.of(HALF,RISER),List.of(CUBE));
        var start=shape.snap(O,UP,new Vec3(.25,.5,.4));
        var halfway=shape.walk(start,E.scale(.5),Edge::outside,E);
        assertEquals(WEST,halfway.point().face());
        assertEquals(.75,halfway.point().world().y,1e-6);
        var across=shape.walk(start,E.scale(1.45),Edge::outside,E);
        assertEquals(UP,across.point().face());
        assertEquals(1.2,across.point().world().x,1e-6);
        var back=shape.walk(across.point(),E.scale(-1.45),Edge::outside,E);
        assertEquals(UP,back.point().face());
        assertEquals(0,back.point().world().distanceTo(start.world()),1e-6);
        var tiles=shape.tiles(start,1.2,Edge::outside);
        var riser=tiles.stream().filter(t->t.face()==WEST && t.contains(.5,0)).findFirst().orElseThrow();
        assertEquals(0,riser.world(.5,0,0).distanceTo(halfway.point().world()),1e-6);
    }

    @Test void climbFromLowSlabOntoFullBlock() {
        var shape=geometry(List.of(HALF),List.of(CUBE));
        var p=shape.snap(O,UP,new Vec3(.8,.5,.44));
        var result=shape.walk(p,E.scale(.33),Edge::outside,E);
        assertEquals(WEST,result.point().face());
        assertEquals(O.east(),result.point().block());
        assertEquals(.63,result.point().world().y,1e-6);
        assertEquals(1,result.head().y,1e-7);
    }

    @Test void aDoorOrThinModRailCanBeCircledWithoutStretchingToOneBlock() {
        for (double width:new double[]{.1875,.0625,.09917}) {
            var shape=geometry(List.of(new AABB(0,0,0,width,1,1)),List.of());
            var p=shape.snap(O,WEST,new Vec3(0,.5,.3));
            var result=shape.walk(p,normal(UP).scale(2+2*width),Edge::outside,normal(UP));
            assertFalse(result.blocked());
            assertEquals(WEST,result.point().face());
            assertEquals(0,result.point().world().distanceTo(p.world()),1e-6);
        }
    }

    @Test void gapUnderARailAndRailItselfAreDifferentRoutes() {
        var shape=geometry(List.of(CUBE),List.of(new AABB(0,0,.4,.5,1,.6)));
        var a=shape.snap(O,UP,new Vec3(.9,1,.5));
        var b=shape.snap(O,UP,new Vec3(.9,1,.75));
        assertEquals(UP,shape.walk(a,E.scale(.2),Edge::outside,E).point().face());
        assertEquals(EAST,shape.walk(b,E.scale(.2),Edge::outside,E).point().face());
        assertTrue(shape.walk(a,E.scale(.2),e->null,E).blocked());
        var alt=new SurfaceGeometry(k->List.of(CUBE),O);
        assertEquals(EAST,alt.walk(a,E.scale(.2),Edge::outside,E).point().face());
    }
}

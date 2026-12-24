package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;

import static com.abovethememe.core.dayun.SurfaceGrid.*;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class FoldMapTest {
    private static final Point TOP=new Point(BlockPos.ZERO,UP,Vec3.ZERO);
    private static final FoldMap.Pose START=new FoldMap.Pose(0,0,0,false,true);

    @Test void walkAllSixFacesWithoutChangingSupportEvenInNegativeCoordinates() {
        for (Direction face:Direction.values()) {
            var support=new BlockPos(-27_000_001,-56,28_000_000);
            var start=new Point(support,face,Vec3.ZERO);
            var reached=EnumSet.of(face);
            for (int axis:new int[]{0,1}) {
                Point at=start;
                Vec3 head=FoldMap.vertical(face);
                for (int tick=0;tick<32;tick++) {
                    Vec3 input=axis==0 ? head : head.cross(normal(at.face()));
                    var next=walk(at,input.scale(.125),Edge::outside,head);
                    at=next.point();
                    head=next.head();
                    reached.add(at.face());
                    assertEquals(support,at.block());
                    assertEquals(0,head.dot(normal(at.face())),1e-6);
                    var pose=FoldMap.Pose.at(at,head);
                    assertEquals(0,pose.head(at.face()).distanceTo(head),1e-6);
                    assertEquals(0,pose.point(support,at.face()).world().distanceTo(at.world()),1e-6);
                }
                assertEquals(start.face(),at.face());
                assertEquals(0,at.offset().length(),1e-6);
                assertEquals(0,head.distanceTo(FoldMap.vertical(face)),1e-6);
            }
            assertEquals(EnumSet.allOf(Direction.class),reached);
        }
    }

    @Test void twoTurnsInOneTickTransportHeadAcrossBothEdges() {
        var p=new Point(BlockPos.ZERO,UP,new Vec3(.48,0,-.43));
        var ray=new Vec3(.15,0,-.12);
        var full=walk(p,ray,Edge::outside,normal(NORTH));
        var half=walk(p,ray.scale(.5),Edge::outside,normal(NORTH));
        assertEquals(EAST,half.point().face());
        var end=walk(half.point(),turn(ray.scale(.5),UP,EAST),Edge::outside,half.head());
        assertEquals(NORTH,full.point().face());
        assertEquals(0,full.point().world().distanceTo(end.point().world()),1e-6);
        assertEquals(0,full.head().distanceTo(end.head()),1e-6);
        assertTrue(full.head().distanceTo(turn(normal(NORTH),UP,NORTH))>1);
    }

    @Test void isolatedBlockFoldsHeadAndFeetBeforeTheWaistMoves() {
        var form=PlaneBody.folded(TOP,START,false,Edge::outside);
        assertEquals(3,form.patches().size());
        var hit=form.clip(new Vec3(.5,.72,-1),new Vec3(.5,.72,.1)).orElseThrow();
        assertEquals(-.04,hit.z,1e-6);
        assertTrue(form.clip(new Vec3(.5,.72,2),new Vec3(.5,.72,.8)).isPresent());
        assertTrue(form.clip(new Vec3(.5,1.5,-.3),new Vec3(.5,.95,-.3)).isEmpty());
        assertTrue(form.clip(new Vec3(.5,1.7,.5),new Vec3(.5,.95,.5)).isPresent());
        var flat=PlaneBody.folded(TOP,START.around(false),false,Edge::straight);
        assertTrue(flat.clip(new Vec3(.5,1.5,-.3),new Vec3(.5,.95,-.3)).isPresent());
        var cut=PlaneBody.folded(TOP,START,false,e->e.out()==NORTH?null:e.outside());
        assertTrue(cut.clip(new Vec3(.5,.72,-1),new Vec3(.5,.72,.1)).isEmpty());
    }

    @Test void turnSidewaysShrinksOnlyWidthAndKeepsCoplanarShots() {
        var edge=PlaneBody.folded(TOP,START,true,Edge::outside);
        var full=PlaneBody.folded(TOP,START,false,Edge::outside);
        Vec3 a=new Vec3(.8,2,.5),b=new Vec3(.8,.99,.5);
        assertTrue(full.clip(a,b).isPresent());
        assertTrue(edge.clip(a,b).isEmpty());
        assertTrue(edge.clip(new Vec3(.5,.7,-1),new Vec3(.5,.7,.1)).isPresent());
        assertTrue(edge.clip(new Vec3(0,1.04,.5),new Vec3(1,1.04,.5)).isPresent());
        assertTrue(edge.clip(new Vec3(0,1.05,.5),new Vec3(1,1.05,.5)).isEmpty());
    }

    @Test void sectionHasNoAdjacentLaneAndUsesActualSlabShape() {
        for (Direction face:new Direction[]{EAST,WEST,SOUTH,NORTH}) {
            var box=SectionPlay.bounds(new Vec3(.5,1,.5),face);
            assertTrue(box.intersects(0,1,0,1,2,1));
            assertFalse(box.intersects(box.move(normal(face).scale(.001))));
            assertEquals(0,SectionPlay.right(face).dot(normal(face)),1e-6);
            assertEquals(-.5,Shapes.collide(Axis.Y,box,List.of(Shapes.box(0,0,0,1,.5,1)),-1),1e-6);
        }
    }
}

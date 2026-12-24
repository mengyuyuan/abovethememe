package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.abovethememe.core.dayun.SurfaceGrid.*;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceSurvivalTest {
    private static final BlockPos ORIGIN=new BlockPos(-9,64,15);

    @Test void frontAndBackLoseOnlyDepthOnEveryFace() {
        for (var face:Direction.values()) {
            var origin=Vec3.atCenterOf(ORIGIN).add(normal(face).scale(.5));
            var plane=new SurfaceSpace(origin,face);
            Vec3 up=FoldMap.vertical(face);
            Vec3 across=up.cross(normal(face));
            var body=PlaneBody.player(origin.add(normal(face).scale(.04)),face,180);
            for (int d:new int[]{-22,12}) {
                Vec3 center=origin.add(normal(face).scale(d));
                var box=new AABB(center,center).inflate(.1);
                assertFalse(body.touches(box));
                assertTrue(plane.touches(body,box));
                assertFalse(plane.touches(body,box.move(across.scale(1.15))));
                assertFalse(plane.touches(body,box.move(up.scale(1.5))));
                assertEquals(0,plane.onto(box).getCenter().distanceTo(origin),1e-6);
                var flat=plane.onto(box);
                assertEquals(0,new Vec3(flat.getXsize(),flat.getYsize(),flat.getZsize()).dot(normal(face)),1e-6);
                assertEquals(0,plane.onto(center.add(up)).distanceTo(origin.add(up)),1e-6);
            }
        }
    }

    @Test void projectedPickupUsesFoldedSilhouetteAndShiftWidth() {
        var start=new Point(ORIGIN,SOUTH,Vec3.ZERO);
        var plane=new SurfaceSpace(start.world(),SOUTH);
        var pose=FoldMap.Pose.at(start,normal(UP));
        var player=PlaneBody.folded(start,pose,false,Edge::straight);
        var narrow=PlaneBody.folded(start,pose,true,Edge::straight);
        var drop=start.world().add(.40,.06,-25);
        var box=new AABB(drop,drop).inflate(.035);
        assertTrue(plane.touches(player,box));
        assertFalse(plane.touches(narrow,box));
        assertFalse(plane.touches(player,box.move(0,.7,0)));
        assertTrue(plane.touches(player,box.move(-.4,.7,0)));
    }

    @Test void projectionUnfoldsTheFourSidesOfAnIsolatedBlockOnlyOnce() {
        for (var face:Direction.values()) {
            var shown=FoldMap.neighbours(ORIGIN,face,Edge::outside);
            assertEquals(4,shown.size());
            for (var d:Direction.values()) {
                if (d.getAxis()==face.getAxis()) continue;
                var tile=shown.get(ORIGIN.relative(d));
                assertEquals(d,tile.face());
                assertEquals(ORIGIN,tile.block());
                assertEquals(Vec3.atCenterOf(ORIGIN).add(normal(d).scale(.5)),
                        tile.world(tile.x(),tile.y(),0));
                assertEquals(0,tile.u().cross(tile.v()).distanceTo(normal(d)),1e-6);
            }
            assertTrue(FoldMap.neighbours(ORIGIN,face,Edge::straight).isEmpty());
        }
    }

    @Test void handAroundACornerTouchesTheProjectedDropUnlessCut() {
        var start=new Point(ORIGIN,UP,Vec3.ZERO);
        var plane=new SurfaceSpace(start.world(),UP);
        var pose=FoldMap.Pose.at(start,normal(NORTH));
        var head=start.world().add(0,13,-.78);
        var box=new AABB(head,head).inflate(.04);
        assertTrue(plane.touches(PlaneBody.folded(start,pose,false,Edge::outside),box));
        assertFalse(plane.touches(PlaneBody.folded(start,pose,false,e->null),box));
    }

    @Test void pursuerUsesTheOtherSideWhenAnEdgeIsCut() {
        var from=new SurfaceRoute.Face(ORIGIN,UP);
        var to=new SurfaceRoute.Face(ORIGIN,NORTH);
        var cut=new Edge(ORIGIN,UP,NORTH);
        assertEquals(cut,SurfaceRoute.path(from,to,Edge::outside,32).getFirst());
        var closed=Set.of(cut,cut.outside());
        Connections links=e->closed.contains(e)?null:e.outside();
        var path=SurfaceRoute.path(from,to,links,32);
        assertEquals(2,path.size());
        var tile=from;
        for (var e:path) {
            assertEquals(tile,SurfaceRoute.Face.of(e));
            tile=SurfaceRoute.Face.of(links.through(e));
        }
        assertEquals(to,tile);
        assertTrue(SurfaceRoute.path(from,to,e->null,32).isEmpty());
        assertTrue(SurfaceRoute.path(from,to,e->e,32).isEmpty());
        assertTrue(SurfaceRoute.path(from,to,links,1).isEmpty());
    }

    @Test void pathStaysOnConnectedFacesFromFloorToWallAndUnderRoof() {
        Edge floor=new Edge(ORIGIN,UP,NORTH);
        Edge wall=new Edge(floor.inside().block(),SOUTH,UP);
        Edge high=new Edge(wall.straight().block(),SOUTH,UP);
        var from=SurfaceRoute.Face.of(floor);
        var to=SurfaceRoute.Face.of(high.inside());
        var path=SurfaceRoute.path(from,to,e->e.equals(floor)||e.equals(high)?e.inside():
                e.equals(wall)?e.straight():null,16);
        assertArrayEquals(new Edge[]{floor,wall,high},path.toArray());
        assertEquals(DOWN,to.face());
    }

    @Test void waterAndDropsKeepTangentialMomentumAroundTheEdge() {
        var at=new Point(ORIGIN,UP,new Vec3(0,0,-.18));
        var velocity=SurfaceFlow.tangent(new Vec3(0,-.04,-.63),UP);
        var wall=walk(at,velocity,Edge::inside,velocity);
        assertEquals(SOUTH,wall.point().face());
        assertEquals(.31,wall.point().world().y-at.world().y,1e-6);
        assertEquals(.63,wall.head().y,1e-6);
        assertEquals(0,wall.head().z,1e-6);
        var drop=walk(at,velocity,Edge::outside,velocity);
        assertEquals(NORTH,drop.point().face());
        assertEquals(-.63,drop.head().y,1e-6);
        assertEquals(0,drop.head().dot(normal(NORTH)),1e-6);
        assertTrue(walk(at,velocity,e->null,velocity).blocked());
    }
}

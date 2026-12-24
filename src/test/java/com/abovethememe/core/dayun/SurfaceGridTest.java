package com.abovethememe.core.dayun;

import com.abovethememe.network.SurfaceEdges;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.UnaryOperator;

import static com.abovethememe.core.dayun.SurfaceGrid.*;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceGridTest {
    private static final BlockPos ORIGIN=new BlockPos(-2,63,9);
    private static final Point FLOOR=new Point(ORIGIN,UP,Vec3.ZERO);

    @Test void everyFoldPreservesDistanceAndIsReversible() {
        for (Direction face:Direction.values()) for (Direction out:Direction.values()) {
            if (face.getAxis()==out.getAxis()) continue;
            Edge edge=new Edge(ORIGIN,face,out);
            Vec3 along=normal(edge.along());
            Point start=new Point(ORIGIN,face,along.scale(.13));
            for (var fold:List.<UnaryOperator<Edge>>of(Edge::straight,Edge::inside,Edge::outside)) {
                var there=walk(start,normal(out).scale(.8).add(along.scale(.12)),fold::apply);
                var back=fold.apply(edge);
                var held=normal(out).add(along.scale(.4));
                var next=turn(held,face,back.face());
                assertEquals(-1,next.dot(normal(back.out())),1e-6);
                assertEquals(.4,next.dot(along),1e-6);
                assertEquals(held,turn(next,back.face(),face));
                assertEquals(back.block(),there.point().block());
                assertEquals(back.face(),there.point().face());
                assertEquals(.2,there.point().offset().dot(normal(back.out())),1e-6);
                assertEquals(.25,there.point().offset().dot(along),1e-6);
                assertEquals(0,there.point().offset().dot(normal(back.face())),1e-6);
                var here=walk(there.point(),normal(back.out()).scale(.8).subtract(along.scale(.12)),fold::apply);
                assertEquals(start.block(),here.point().block());
                assertEquals(start.face(),here.point().face());
                assertEquals(0,start.world().distanceTo(here.point().world()),1e-6);
            }
        }
    }

    @Test void highSpeedAndFaceNormalCannotSkipCut() {
        var r=walk(FLOOR,new Vec3(5,100,0),edge ->
                edge.block().equals(ORIGIN.east()) ? null : edge.straight());
        assertTrue(r.blocked());
        assertEquals(ORIGIN.east(),r.point().block());
        assertEquals(UP,r.point().face());
        assertEquals(.5,r.point().offset().x,1e-6);
        assertEquals(0,r.point().offset().y);
        assertEquals(FLOOR,walk(FLOOR,new Vec3(0,-40,0),Edge::outside).point());
    }

    @Test void twoCutsMeetAtACornerAndOneCanSlideAlongASingleCut() {
        var wall=walk(FLOOR,new Vec3(2,0,2),e -> e.out()==EAST ? null : e.straight());
        assertTrue(wall.blocked());
        assertEquals(ORIGIN.south(2),wall.point().block());
        var closed=walk(FLOOR,new Vec3(-2,0,2),e -> null);
        assertTrue(closed.blocked());
        assertEquals(ORIGIN,closed.point().block());
        assertEquals(-.5,closed.point().offset().x,1e-6);
        assertEquals(.5,closed.point().offset().z,1e-6);
    }

    @Test void noDirectionLeaksThroughAClosedLoop() {
        // Both sides of the same physical edge are severed. Test the corners as well.
        java.util.function.Predicate<BlockPos> inside=p->Math.abs(p.getX()-ORIGIN.getX())<=2
                && Math.abs(p.getZ()-ORIGIN.getZ())<=2;
        Connections ring=e->inside.test(e.block())==inside.test(e.straight().block()) ? e.straight() : null;
        for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) {
            if (dx==0 && dz==0) continue;
            var r=walk(FLOOR,new Vec3(8*dx,0,8*dz),ring);
            assertTrue(r.blocked());
            assertTrue(inside.test(r.point().block()));
        }
        Point outside=new Point(ORIGIN.east(4),UP,Vec3.ZERO);
        assertEquals(ORIGIN.east(3),walk(outside,new Vec3(-4,0,0),ring).point().block());
    }

    @Test void seamWinsOnlyWhenItIsActuallyCrossed() {
        var loose=new Edge(ORIGIN,UP,EAST);
        Connections map=e -> e.equals(loose) ? e : e.straight();
        assertNull(walk(FLOOR,new Vec3(-1,0,0),map).portal());
        assertNull(walk(FLOOR,new Vec3(.6,0,1.3),map).portal());
        var transfer=walk(FLOOR,new Vec3(.9,0,.45),map);
        assertEquals(loose,transfer.portal());
        assertEquals(.25,transfer.point().offset().z,1e-6);
    }

    @Test void dashTouchesFeetButMissesFloatingTargetsAndEmptyCorners() {
        var body=PlaneBody.player(new Vec3(0,.04,0),UP,0);
        assertTrue(body.touches(new AABB(-.2,0,-.2,.2,1.8,.2)));
        assertFalse(body.touches(new AABB(-.2,.3,-.2,.2,1.8,.2)));
        assertFalse(body.touches(new AABB(.31,0,.61,.5,1,.75)));
        assertTrue(body.touches(new AABB(.31,0,.12,.5,1,.16)));
        var wall=PlaneBody.player(Vec3.ZERO,WEST,0);
        assertFalse(wall.touches(new AABB(.01,-.1,-.1,.3,.1,.1)));
        assertTrue(wall.touches(new AABB(-.1,-.1,-.1,.3,.1,.1)));
    }

    @Test void edgeSnapshotsRoundTripAndRejectBadSizes() {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var packet=new SurfaceEdges(List.of(new SurfaceEdges.Stroke(ORIGIN,UP,EAST,0),
                    new SurfaceEdges.Stroke(ORIGIN.below(),WEST,DOWN,214)));
            SurfaceEdges.encode(packet,buf);
            assertEquals(packet,SurfaceEdges.decode(buf));
            SurfaceEdges.encode(SurfaceEdges.EMPTY,buf);
            assertEquals(SurfaceEdges.EMPTY,SurfaceEdges.decode(buf));
            buf.writeVarInt(SurfaceEdges.LIMIT+1);
            assertThrows(IllegalArgumentException.class,()->SurfaceEdges.decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test void aGrazingRayIsDifferentFromAnActualIntersectionOnAllSixFaces() {
        for (Direction face:Direction.values()) {
            var body=PlaneBody.player(Vec3.ZERO,face,0);
            var normal=normal(face);
            var along=body.up();
            var across=along.cross(normal);
            assertTrue(body.clip(normal.add(along),normal.scale(-1).add(along)).isEmpty());
            assertTrue(body.clip(normal.scale(.3).subtract(along),normal.scale(.3).add(along)).isEmpty());
            assertEquals(Vec3.ZERO,body.clip(normal,normal.scale(-1)).orElseThrow());
            assertEquals(-.94,body.clip(along.scale(-2),along.scale(2)).orElseThrow().dot(along),1e-6);
            // A shot at the arm lands. Move the ray up beside the head and it passes through.
            Vec3 arm=across.scale(.39), nearHead=arm.add(along.scale(.72));
            assertTrue(body.clip(arm.add(normal),arm.subtract(normal)).isPresent());
            assertTrue(body.clip(nearHead.add(normal),nearHead.subtract(normal)).isEmpty());
        }
    }
}

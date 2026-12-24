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

    static FoldMap.Tile here(List<FoldMap.Tile> tiles,double x,double y) {
        return tiles.stream().filter(t->t.contains(x,y)).findFirst().orElseThrow();
    }

    @Test void unfoldOnlyAirConnectedFacesAndNeverAnInteriorLayer() {
        var rock=List.of(CUBE);
        // A sealed cave, an overhanging but detached island and a hillside.
        var scene=new SurfaceGeometry(p -> p.getY()==7 || p.getY()<0 && p.getY()!=-2
                || p.getY()>=0 && p.getY()<3 && p.getZ()<0 && p.getZ()>=-3 ? rock:List.of(),null);
        var start=new Point(O.below(),UP,Vec3.ZERO);
        var map=scene.unfold(start,12,Edge::outside,List.of()).layout();
        assertEquals(625,map.size());
        for (var t:map) {
            assertTrue(t.block().getY()>=-1 && t.block().getY()<3);
            assertFalse(scene.buried(new Point(t.block(),t.face(),Vec3.ZERO)));
        }
        assertEquals(SOUTH,here(map,0,1).face());
        assertEquals(UP,here(map,0,4).face());
        assertEquals(NORTH,here(map,0,7).face());
        assertEquals(new BlockPos(0,-1,-4),here(map,0,10).block());
        var cave=scene.unfold(new Point(O.below(),DOWN,Vec3.ZERO),5,Edge::outside,List.of()).layout();
        assertFalse(cave.isEmpty());
        assertTrue(cave.stream().allMatch(t->t.block().getY()==-1 && t.face()==DOWN));
        assertEquals(0,scene.creases(here(map,0,-1)));
        assertNotEquals(0,scene.creases(here(map,0,0)));
        assertNotEquals(0,scene.creases(here(map,0,4)));
    }

    @Test void scrollKeepsTheSameGroundWallAndRoofAcrossTwoBends() {
        var scene=new SurfaceGeometry(p->p.getY()<(p.getZ()<0?2:0)?List.of(CUBE):List.of(),null);
        var a=scene.unfold(new Point(O.below(),UP,Vec3.ZERO),7,Edge::outside,List.of()).layout();
        var b=scene.unfold(new Point(O.north(),SOUTH,Vec3.ZERO),7,Edge::outside,a).layout();
        var c=scene.unfold(new Point(O.north().above(),UP,Vec3.ZERO),7,Edge::outside,b).layout();
        for (int x=-5;x<=5;x++) for (int i=-2;i<=5;i++) {
            var before=here(a,x,i);
            for (var other:List.of(here(b,x,i-1),here(c,x,i-3))) {
                assertEquals(before.block(),other.block());
                assertEquals(before.face(),other.face());
                assertEquals(0,before.u().distanceTo(other.u()),1e-7);
                assertEquals(0,before.v().distanceTo(other.v()),1e-7);
            }
        }
    }

    @Test void sealedPocketHasFiniteInteriorAndCutsDoNotFillFromBehind() {
        var start=new Point(O.above(),DOWN,Vec3.ZERO);
        var shape=new SurfaceGeometry(b->b.equals(O)||b.equals(O.south())?List.of():List.of(CUBE),null);
        assertEquals(10,shape.unfold(start,12,Edge::outside,List.of()).layout().size());
        assertEquals(1,shape.unfold(start,12,e->null,List.of()).layout().size());
        assertTrue(shape.unfold(new Point(O.above(),UP,Vec3.ZERO),12,Edge::outside,List.of()).layout().isEmpty());
        var single=geometry(List.of(CUBE),List.of());
        assertEquals(6,single.unfold(new Point(O,UP,Vec3.ZERO),12,Edge::outside,List.of()).layout().size());
    }

    @Test void partialStepsArePartOfTheSameMapAsTheDistantFloor() {
        var scene=new SurfaceGeometry(p->p.getY()<0?List.of(CUBE):p.getY()==0
                && p.getX()==0?List.of(HALF,RISER):List.of(),null);
        var start=new Point(O.west(4).below(),UP,Vec3.ZERO);
        var tiles=scene.unfold(start,11,Edge::outside,List.of()).layout();
        for (double x:new double[]{3.75,4.25,4.75,5.25,6.25,8,10}) {
            var hit=here(tiles,x,0);
            var step=scene.walk(start,E.scale(x),Edge::outside,E);
            assertEquals(step.point().block(),hit.block());
            assertEquals(step.point().face(),hit.face());
            assertEquals(0,step.point().world().distanceTo(hit.world(x,0,0)),1e-6);
        }
    }

    @Test void walkingAroundAHillDoesNotKeepItsOldSideInThePathOfTheCursor() {
        var post=O.east(2);
        var scene=new SurfaceGeometry(p->p.getY()<0 || p.equals(post)?List.of(CUBE):List.of(),null);
        var south=new Point(post.south(3).below(),UP,Vec3.ZERO);
        var west=new Point(O.below(),UP,Vec3.ZERO);
        var old=scene.unfold(south,8,Edge::outside,List.of()).layout();
        var map=scene.unfold(west,8,Edge::outside,old).layout();
        assertEquals(WEST,here(map,2,0).face());
        assertEquals(UP,here(map,3,0).face());
        assertEquals(EAST,here(map,4,0).face());
        for (int i=1;i<=7;i++) {
            var tile=here(map,i,0);
            var actual=scene.walk(west,E.scale(i),Edge::outside,E).point();
            assertEquals(actual.block(),tile.block());
            assertEquals(actual.face(),tile.face());
            assertEquals(0,actual.world().distanceTo(tile.world(i,0,0)),1e-6);
        }
    }

    @Test void openGroundJoinsBehindTheEndsOfASlabAndAProtrudingBlock() {
        var scene=new SurfaceGeometry(p->{
            if (p.getY()<0 || p.equals(new BlockPos(2,0,5))) return List.of(CUBE);
            if (p.getY()<2 && (p.getZ()<0 || p.getZ()>10)) {
                if (p.getY()==0 && p.getZ()>=-2 && p.getZ()<0 && p.getX()>=3 && p.getX()<=4) return List.of();
                return List.of(CUBE);
            }
            if (p.getY()==0 && p.getX()==-3 && p.getZ()>=3 && p.getZ()<=7) return List.of(HALF);
            return List.of();
        },null);
        List<FoldMap.Tile> tiles=List.of();
        for (int[] pos:new int[][]{{-4,5},{3,1},{0,5},{0,3}}) for (int frame=0;frame<6;frame++) {
            var start=new Point(new BlockPos(pos[0],-1,pos[1]),UP,Vec3.ZERO);
            var sheet=scene.unfold(start,13,Edge::outside,tiles);
            tiles=sheet.layout();
            var visible=sheet.visible();
            for (double x=-10.25;x<=10.25;x+=.5) for (double y=-5.75;y<=5.75;y+=.5) {
                int hits=0;
                for (var tile:visible) if (tile.contains(x,y)) hits++;
                assertEquals(1,hits,start.block()+" frame="+frame+" at "+x+","+y+" tiles="+tiles.size());
            }
        }
    }

    @Test void walkingPastObstaclesScrollsTheSameSheetInBothDirections() {
        var scene=new SurfaceGeometry(p->{
            if (p.getY()<0 || p.getY()<2 && p.getZ()<-3 && p.getZ()>=-7
                    || p.equals(new BlockPos(2,0,4))) return List.of(CUBE);
            if (p.getY()==0 && p.getX()==-3 && p.getZ()>=2 && p.getZ()<=6) return List.of(HALF);
            return List.of();
        },null);
        var point=new Point(new BlockPos(0,-1,12),UP,Vec3.ZERO);
        var head=normal(NORTH);
        var sheet=scene.unfold(point,10,Edge::outside,List.of());
        for (int step=0;step<60;step++) {
            int sign=step<30?1:-1;
            var next=scene.walk(point,head.scale(sign),Edge::outside,head);
            var after=scene.unfold(next.point(),10,Edge::outside,sheet.layout());
            // Facing down the far side reverses both of the wall's local
            // axes. Compare in the transported screen coordinates.
            double from=head.dot(FoldMap.vertical(point.face()));
            double to=next.head().dot(FoldMap.vertical(next.point().face()));
            for (int x=-7;x<=7;x++) for (int y=-5;y<=5;y++) {
                double ax=from*(x+.1),ay=from*(y+.1+sign),bx=to*(x+.1),by=to*(y+.1);
                var a=here(sheet.visible(),ax,ay);
                var b=here(after.visible(),bx,by);
                assertEquals(a.block(),b.block(),"step "+step+" at "+x+","+y);
                assertEquals(a.face(),b.face());
                assertEquals(0,a.world(ax,ay,0).distanceTo(b.world(bx,by,0)),1e-6);
            }
            point=next.point();
            head=next.head();
            sheet=after;
        }
    }

    @Test void quarterTurnsCarryPartialTexturesAndDetectAnEditedFace() {
        var blocks=new java.util.HashMap<BlockPos,List<AABB>>();
        for (int i=-10;i<=10;i++) blocks.put(O.north(i),List.of(CUBE));
        blocks.put(O.south(3).west(),List.of(HALF));
        var scene=new SurfaceGeometry(p->p.getY()<0?List.of(CUBE):blocks.getOrDefault(p,List.of()),null);
        var start=new Point(O.west().below(),UP,Vec3.ZERO);
        var a=scene.unfold(start,7,Edge::outside,List.of());
        var step=scene.walk(start,E,Edge::outside,E);
        assertEquals(WEST,step.point().face());
        var b=scene.unfold(step.point(),7,Edge::outside,a.layout());
        for (double x=-4.2;x<=4.2;x+=.5) for (double y=-4.1;y<=4.1;y+=.5) {
            var before=here(a.visible(),x+1,y);
            var after=here(b.visible(),-y,x);
            assertEquals(before.block(),after.block());
            assertEquals(0,before.world(x+1,y,0).distanceTo(after.world(-y,x,0)),1e-6);
        }
        var boundary=scene.boundary();
        assertTrue(scene.matches(boundary));
        blocks.remove(O);
        assertFalse(scene.matches(boundary));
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

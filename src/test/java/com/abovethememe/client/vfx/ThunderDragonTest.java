package com.abovethememe.client.vfx;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ThunderDragonTest {
    private static GroundCurrent terrain() {
        return new GroundCurrent((x,y,z) -> {
            if (z > 3) return null;
            if (x == -2) return List.of();
            if (y == -1 || y == 5 || (x == 3 && (y == 1 || y == 2)))
                return List.of(new AABB(x,y,z,x+1,y+1,z+1));
            if (y == 0 && x >= 1 && x <= 3)
                return List.of(new AABB(x,0,z,x+1,x==1?.5:1,z+1));
            return List.of();
        });
    }

    @Test
    void followsStepsAndStopsAtWallsGapsAndUnloadedChunks() {
        var field = terrain();
        var path = new ArrayList<GroundCurrent.Segment>();
        Vec3 origin = new Vec3(.5,0,.5);
        assertEquals(0,field.floor(.5,1,.5,8));
        Vec3 mid=field.follow(path,origin,1,0,0,1,false);
        assertEquals(.5,mid.y);
        Vec3 next=field.follow(path,mid,1,0,1,2,false);
        assertEquals(1,next.y);
        assertNull(field.follow(path,origin,3.4,0,0,1,true));
        assertNull(field.follow(path,origin,-3,0,0,1,true));
        assertNull(field.follow(path,origin,0,4,0,1,false));
        for (var s : path) {
            Vec3 d = s.to().subtract(s.from());
            assertTrue(d.y==0 || d.horizontalDistanceSqr()==0);
            assertTrue(s.to().x<=3 && s.to().x>=-1);
        }
    }

    @Test
    void seededBranchesShareTheirStartAndCannotSpawnMidair() {
        var ground = terrain();
        ground.build(.5,1,.5,18,37,12);
        assertEquals(12,ground.trails.size());
        assertTrue(ground.trails.stream().flatMap(t -> t.segments().stream()).anyMatch(GroundCurrent.Segment::fork));
        for (var path : ground.trails) assertEquals(new Vec3(.5,0,.5),path.segments().get(0).from());
        var sky=terrain();
        sky.build(.5,70,.5,18,37,12);
        assertTrue(sky.trails.isEmpty() && sky.soot.isEmpty());
    }

    @Test
    void branchingChannelsCollapseIntoOneReturnStroke() {
        Vec3[] spine = {new Vec3(0, 12, 0), new Vec3(0, 6, 0), Vec3.ZERO};
        for (boolean low : new boolean[]{false, true}) {
            var channels = new ArrayList<Vec3>();
            ThunderDragon.draw(spine, .46, 17, low, (a, b, w0, w1, rgb, power) -> {
                assertTrue(Double.isFinite(a.lengthSqr()+b.lengthSqr()));
                assertTrue(w0>0 && w1>0 && power>0 && power<=1);
                assertEquals(255, rgb & 255);
                channels.add(b);
            });
            assertTrue(channels.stream().anyMatch(p -> p.horizontalDistanceSqr()>32));
            assertTrue(channels.stream().anyMatch(p -> p.y < -4));
            assertTrue(channels.stream().anyMatch(p -> p.y > 6 && p.horizontalDistanceSqr()>16));
            ThunderDragon.draw(spine, .69, 17, low, (a, b, w0, w1, rgb, power) ->
                    assertTrue(b.horizontalDistanceSqr() < .1));
        }
    }

    @Test
    void bothDensitiesKeepAHeavyCoreAndDistinctBranches() {
        Vec3[] spine = new Vec3[33];
        for (int i=0; i<spine.length; i++) spine[i] = new Vec3(0, 24-i*.75, 0);
        for (boolean low : new boolean[]{true, false}) {
            var crossing = new ArrayList<Vec3>();
            double[] widest = {0};
            ThunderDragon.draw(spine, .44, 57, low, (a,b,w0,w1,rgb,power) -> {
                if (a.y < 12 && b.y >= 12) {
                    crossing.add(a.lerp(b,(12-a.y)/(b.y-a.y)));
                    widest[0] = Math.max(widest[0],Math.max(w0,w1));
                }
            });
            assertTrue(widest[0] > .72);
            assertTrue(crossing.stream().filter(p -> p.horizontalDistanceSqr() > .8).count() >= (low ? 4 : 9));
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named="ATM_LIGHTNING_STRESS",matches="1")
    void repeatedDischargesStayOnLoadedTerrain() {
        for (int seed=0;seed<1000;seed++) {
            var ground=terrain();
            ground.build(.5,1,.5,22,seed,12);
            for (var path:ground.trails) for (var s:path.segments()) {
                assertTrue(s.to().z<=4 && s.to().x>=-1 && s.to().x<=3);
            }
        }
    }
}

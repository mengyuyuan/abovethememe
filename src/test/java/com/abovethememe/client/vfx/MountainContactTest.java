package com.abovethememe.client.vfx;

import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.MountainSite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class MountainContactTest {
    @Test void reticleAndShadowFollowEveryOccupiedColumnInAllSixThemes() {
        var author = new UUID(0x70, 0xa5);
        for (int theme=0; theme<AuthorCalligraphySpell.MOUNTAIN_THEME_COUNT; theme++) {
            var origin = new BlockPos(17*theme-50, -12, theme);
            long preview = MountainSite.seed(origin, author, 0);
            long seed = MountainSite.seed(origin, author, 0x5767380997543571L);
            assertNotEquals(seed,preview);
            var imprint = new MountainImprint(origin, preview, null, 3.875f);
            var columns = new HashSet<BlockPos>();
            for (var spec : AuthorCalligraphySpell.buildMountainLayout(seed,theme)) {
                if (spec.dy()==0) columns.add(new BlockPos(spec.dx(),0,spec.dz()));
            }
            int edges = 0;
            for (var p : columns) {
                for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    if (!columns.contains(p.relative(d))) edges++;
                }
            }
            int[] marked = {0};
            imprint.outline((x,y,z,r,g,b,a)->{
                assertEquals(3.95,y,.002);
                marked[0]++;
            },1);
            assertEquals(edges*4,marked[0]);
            var shadow = new HashSet<BlockPos>();
            imprint.shadow((x,y,z,r,g,b,a)->{
                if (marked[0]++%4==0) shadow.add(BlockPos.containing(x+.5,0,z+.5));
            },1);
            assertEquals(columns,shadow);
        }
    }

    @Test void dropWaitsForImpactAndClientTerrainEvenWhenServerIsLate() {
        var flight = new MountainDescent(100,54);
        double last = 202;
        for (long time=100; time<=3050; time+=10) {
            double base = flight.base(time,202,130);
            assertTrue(base>=130 && base<=last);
            last=base;
        }
        assertEquals(202,flight.base(302,202,130));
        assertEquals(130,last);
        assertFalse(flight.expired(3200,true));
        assertTrue(flight.land(3300));
        assertFalse(flight.land(3700));
        assertFalse(flight.expired(3800,false));
        assertTrue(flight.expired(3800,true));
        assertTrue(flight.expired(5200,false));
        assertTrue(new MountainDescent(100,54).expired(8000,false));
    }

    @Test void wakeTravelsDownstrokeInEveryQuadrantAndStopsAtDryGround() {
        for (int dir=0; dir<4; dir++) {
            double a = Math.PI*dir*.5;
            assertTrue(MountainBreakers.distance(a,a,.55)>MountainBreakers.distance(a+Math.PI,a,.55)+12);
            assertTrue(MountainBreakers.distance(a,a,.15)<MountainBreakers.distance(a,a,.55));
            for (double density : new double[]{.4,1}) {
                var c = new ImpactCanvas(new Vec3(35,8,42),Vec3.ZERO,Vec3.ZERO,density,1100,
                        (p,q,r,s,color,alpha,texture)->{
                            assertTrue(alpha>0);
                            if (texture==ImpactCanvas.FILL) for(var v:new Vec3[]{p,q,r,s}) {
                                assertTrue(Double.isFinite(v.x+v.y+v.z));
                                assertTrue(v.x<6,"crossed the shore");
                            }
                        });
                MountainBreakers.draw(c,7913,a,2.81,.3,(x,z)->false);
                assertEquals(0,c.used());
                MountainBreakers.draw(c,7913,a,2.81,.3,(x,z)->x<0);
                assertTrue(c.used()>60 && c.used()<1100);
            }
        }
    }
}

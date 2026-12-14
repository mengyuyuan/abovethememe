package com.abovethememe.client.vfx;

import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import java.util.UUID;
import com.abovethememe.core.authorbrush.PrisonBounds;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrisonContactTest {
    private final PrisonBounds bounds = new PrisonBounds(7, 50, -3, 2, 6);

    private static AuthorCalligraphyVfxPacket packet(String id, long seed, int ticks, boolean restoring) {
        int phase = ticks == 18 ? AuthorCalligraphyVfxPacket.PHASE_IMPRISON_IMPACT
                : AuthorCalligraphyVfxPacket.PHASE_IMPRISON_SYNC;
        return new AuthorCalligraphyVfxPacket(phase, 0, new UUID(1,2), 2,
                4, 12, 4, 2, 4, restoring ? 1 : 0, ticks, seed, id);
    }

    @Test
    void restoreIsSilentAndAnOldBreakCannotEraseTheReplacement() {
        BrushImpactRenderer.clear();
        try {
            BrushImpactRenderer.add(packet("A", 5, 1, true), 0);
            assertEquals(0, BrushImpactRenderer.size());
            BrushImpactRenderer.add(packet("A", 5, 18, false), 10);
            assertEquals(1, BrushImpactRenderer.size());
            BrushImpactRenderer.add(packet("B", 5, 1, true), 20);
            BrushImpactRenderer.add(packet("B", 5, 18, false), 30);
            assertEquals(2, BrushImpactRenderer.size());
            BrushImpactRenderer.add(packet("A", 6, 1, true), 40);
            assertEquals(1, BrushImpactRenderer.size());
            BrushImpactRenderer.add(packet("A", 5, 0, false), 50);
            BrushImpactRenderer.add(packet("A", 5, 18, false), 60);
            assertEquals(1, BrushImpactRenderer.size());
            BrushImpactRenderer.add(packet("A", 6, 18, false), 70);
            assertEquals(2, BrushImpactRenderer.size());
            BrushImpactRenderer.add(packet("A", 6, 0, false), 80);
            BrushImpactRenderer.add(packet("B", 5, 0, false), 90);
            assertEquals(0, BrushImpactRenderer.size());
        } finally {
            BrushImpactRenderer.clear();
        }
    }

    @Test
    void shaderPackRimHasNoInteriorPattern() {
        for (int y=0; y<256; y++) for (int x=0; x<256; x++) {
            int edge = Math.min(Math.min(x, 255-x), Math.min(y, 255-y));
            int value = CalligraphyVfxTextures.prisonRimTexel(x,y,256);
            if (edge >= 10) assertEquals(0, value >>> 24);
            if (edge == 0) assertTrue((value >>> 24) > 220);
            assertEquals(value, CalligraphyVfxTextures.prisonRimTexel(255-y,x,256));
        }
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="ATM_PRISON_STRESS", matches="1")
    void repeatedRebindingAndReleaseLeavesNoQueuedWaves() {
        BrushImpactRenderer.clear();
        try {
            long clock = 0;
            for (int cycle=1; cycle<=100; cycle++) {
                for (int i=0; i<128; i++) {
                    String id = "prison-" + i;
                    BrushImpactRenderer.add(packet(id,cycle,1,true), clock++);
                    BrushImpactRenderer.add(packet(id,cycle-1,18,false), clock++);
                    BrushImpactRenderer.add(packet(id,cycle,18,false), clock++);
                }
                for (int i=0; i<128; i++) {
                    BrushImpactRenderer.add(packet("prison-" + i,cycle,0,false), clock++);
                }
                assertEquals(0, BrushImpactRenderer.size());
            }
        } finally {
            BrushImpactRenderer.clear();
        }
    }

    @Test
    void feetCanFitWhileHeadOrShouldersDoNot() {
        assertTrue(bounds.fits(7, 50, -3, .6, 1.8));
        assertFalse(bounds.fits(7, 54.5, -3, .6, 1.8));
        assertFalse(bounds.fits(8.8, 50, -3, .6, 1.8));
        assertFalse(bounds.fits(7, 49.99, -3, .6, 1.8));
        assertFalse(bounds.fits(7, 50, -3, 5, 1));
        assertFalse(bounds.fits(Double.NaN, 50, -3, .6, 1.8));
    }

    @Test
    void diagonalTeleportHitsFirstSurfaceFromCurrentPosition() {
        // Starting near +X, a long mostly north teleport still hits +X first.
        var hit = bounds.impact(8.5, 51, -3, 18.5, 51, -43, .6, 1.8);
        assertEquals(9, hit.x());
        assertEquals(51, hit.y());
        assertEquals(-3.4, hit.z(), 1e-6);
        assertEquals(56, bounds.impact(7, 51, -3, 7, 100, -3, .6, 1.8).y());
        assertEquals(50, bounds.impact(7, 51, -3, 7, 0, -3, .6, 1.8).y());
    }

    @Test
    void stationaryAndAlreadyOutsidePositionsStillGiveFiniteHits() {
        assertEquals(9, bounds.impact(7, 51, -3, 7, 51, -3, .6, 1.8).x());
        var h = bounds.impact(-100, -80, 90, -7, 51, -3, .6, 1.8);
        assertEquals(new PrisonBounds.Hit(5, 51, -3), h);
    }

    @Test
    void returnsPointOnEachOfSixWallsEvenWithIndependentHeight() {
        for (var sign : new int[]{-1, 1}) {
            assertEquals(7 + sign*2, bounds.impact(7, 51, -3, 7+sign*10, 51, -3, .6, 1.8).x());
            assertEquals(53 + sign*3, bounds.impact(7, 51, -3, 7, 51+sign*10, -3, .6, 1.8).y());
            assertEquals(-3 + sign*2, bounds.impact(7, 51, -3, 7, 51, -3+sign*10, .6, 1.8).z());
        }
    }
}

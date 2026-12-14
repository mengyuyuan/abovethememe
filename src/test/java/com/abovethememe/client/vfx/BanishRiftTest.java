package com.abovethememe.client.vfx;

import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.UUID;

import static com.abovethememe.network.AuthorCalligraphyVfxPacket.*;
import static org.junit.jupiter.api.Assertions.*;

final class BanishRiftTest {
    private final UUID caster = UUID.randomUUID();

    private AuthorCalligraphyVfxPacket message(int phase, int target, long seed, float x, float z) {
        return new AuthorCalligraphyVfxPacket(phase, 0, caster, target, 1, 2, 3, x, 0, z, 64, seed);
    }

    @Test void finalSweepRotatesWithTheInscriptionAndStaysAtTheAnchor() {
        for (int[] heading : new int[][]{{0,-1},{1,0},{0,1},{-1,0}}) {
            var r = new BanishRift(message(PHASE_BANISH_RIFT, 4, 9, heading[0], heading[1]), 0, false);
            var start = r.spine(0);
            var end = r.spine(1);
            assertEquals(0, r.spine(.5).length(), 1e-5);
            assertTrue(end.subtract(start).dot(new Vec3(-heading[1],0,heading[0])) > 20);
            assertTrue(end.y < start.y && r.spine(.25).y > start.y);
            assertEquals(0, end.dot(r.normal), 1e-5);
        }
    }

    @Test void closeWithoutTargetMatchesOneInscriptionAndFadesOnce() {
        var rifts = new ArrayList<BanishRift>();
        var first = message(PHASE_BANISH_RIFT, 4, 90, 1, 0);
        var second = message(PHASE_BANISH_RIFT, 6, 91, 1, 0);
        assertTrue(BanishRift.receive(rifts, first, 0));
        assertFalse(BanishRift.receive(rifts, first, 20));
        assertTrue(BanishRift.receive(rifts, second, 1250));
        var close = message(PHASE_BANISH_IMPLODE, -1, 90, 1, 0);
        assertTrue(BanishRift.receive(rifts, close, 3200));
        assertFalse(BanishRift.receive(rifts, close, 3370));
        assertEquals(2,rifts.size());
        assertFalse(rifts.get(0).pulling(3200));
        assertTrue(rifts.get(1).pulling(3500));
        assertEquals(.5, rifts.get(0).closure(3650), .001);
        assertTrue(rifts.get(0).isExpired(4100));
        assertTrue(rifts.get(1).isExpired(5700));
    }

    @Test void distantLateArrivalSeesARealClosingSeamAtLowDensity() {
        var rifts = new ArrayList<BanishRift>();
        assertTrue(BanishRift.receive(rifts, message(PHASE_BANISH_IMPLODE, 1, 42, 0, -1), 4000));
        var r = rifts.get(0);
        double[] width = new double[3];
        for (int i = 0; i < 3; i++) {
            int index = i;
            new BanishSurface(r, 4000+i*400, .4f, 220).draw((x,y,z,red,green,blue,a) -> {
                assertTrue(Float.isFinite(x+y+z));
                if (a > 0) width[index] = Math.max(width[index], Math.abs(x));
            }, true);
        }
        assertTrue(width[0]>9 && width[0]>width[1] && width[1]>width[2] && width[2]>.1);
        assertTrue(r.isExpired(4900));
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KnifeVolleyTest {
    @Test
    void rotatesTheEntireFanWhilePreservingDistinctSpeeds() {
        byte[] shots = {};
        shots = KnifeVolley.append(shots, new Vec3(-1, 0, 1));
        shots = KnifeVolley.append(shots, new Vec3(0, 0, 2.5));
        shots = KnifeVolley.append(shots, new Vec3(0.5, 0, 0.5));
        List<Vec3> burst = KnifeVolley.replay(KnifeVolley.encode(shots), new Vec3(5, 0, 0));
        assertEquals(3, burst.size());
        assertEquals(2.5, burst.get(1).x, 0.01);
        assertEquals(1.0, burst.get(0).z, 0.02);
        assertEquals(-0.5, burst.get(2).z, 0.02);
        assertEquals(0.0, burst.get(0).dot(burst.get(2)), 0.01);
    }

    @Test
    void canRetargetAVerticalShotOrASymmetricRing() {
        byte[] single = KnifeVolley.append(new byte[0], new Vec3(0, 1, 0));
        Vec3 down = KnifeVolley.replay(KnifeVolley.encode(single), new Vec3(0, -2, 0)).get(0);
        assertEquals(-1.0, down.y, 0.001);
        byte[] ring = KnifeVolley.append(single, new Vec3(0, -1, 0));
        List<Vec3> result = KnifeVolley.replay(KnifeVolley.encode(ring), new Vec3(1, 0, 0));
        assertEquals(-1.0, result.get(0).dot(result.get(1)), 0.001);
    }

    @Test
    void boundsSpeedBurstCountAndPaperSize() {
        byte[] shots = {};
        for (int i = 0; i < 100; i++) shots = KnifeVolley.append(shots, new Vec3(0, 0, 900));
        String spec = KnifeVolley.encode(shots);
        assertTrue(spec.length() <= 40);
        List<Vec3> burst = KnifeVolley.replay(spec, new Vec3(0, 0, 1));
        assertEquals(7, burst.size());
        assertEquals(4.0, burst.get(0).length(), 0.001);
    }

    @Test
    void rejectsBrokenEncodedSamplesAndNonFiniteInputs() {
        Vec3 aim = new Vec3(0, 0, 1);
        byte[] empty = {};
        assertSame(empty, KnifeVolley.append(empty, Vec3.ZERO));
        assertSame(empty, KnifeVolley.append(empty, new Vec3(Double.NaN, 0, 0)));
        assertSame(empty, KnifeVolley.append(empty, new Vec3(Double.POSITIVE_INFINITY, 0, 0)));
        assertTrue(KnifeVolley.replay("bad;;", aim).isEmpty());
        assertTrue(KnifeVolley.replay("A".repeat(80), aim).isEmpty());
        assertTrue(KnifeVolley.replay("AAAA", aim).isEmpty());
        assertTrue(KnifeVolley.replay(KnifeVolley.encode(new byte[4]), aim).isEmpty());
        assertTrue(KnifeVolley.replay(KnifeVolley.encode(KnifeVolley.append(empty, aim)), Vec3.ZERO).isEmpty());
        String corrupted = Base64.getUrlEncoder().encodeToString(new byte[]{1, 0, 0, -1});
        assertTrue(KnifeVolley.replay(corrupted, aim).isEmpty());
    }
}

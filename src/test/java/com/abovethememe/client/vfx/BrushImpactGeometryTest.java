package com.abovethememe.client.vfx;

import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.abovethememe.network.AuthorCalligraphyVfxPacket.*;
import static org.junit.jupiter.api.Assertions.*;

/** Captures the renderer's real quads without requiring a world, a GPU or a ticking clock. */
class BrushImpactGeometryTest {
    private static final UUID CASTER = new UUID(1, 2);
    private static final Vec3 EYE = new Vec3(-5, 3, 9);
    private static final Vec3 TIP = new Vec3(-4, 2, 8);

    @AfterEach
    void reset() {
        BrushImpactRenderer.clear();
    }

    private static AuthorCalligraphyVfxPacket packet(int phase, float x, float y, float z, String text) {
        return new AuthorCalligraphyVfxPacket(phase, 0, CASTER, -1, 0, 70, 0,
                x, y, z, 120, 0x12345678L, text);
    }

    private static final class Capture implements ImpactCanvas.Sink {
        int quads;
        long shape = 1;

        private void vertex(Vec3 v) {
            assertTrue(Float.isFinite((float) v.x) && Float.isFinite((float) v.y)
                    && Float.isFinite((float) v.z), () -> "Invalid GPU vertex " + v);
            // Exclude tint and opacity so recolouring an identical mesh cannot pass as a new shape.
            shape = 31 * shape + Float.floatToIntBits((float) v.x);
            shape = 31 * shape + Float.floatToIntBits((float) v.y);
            shape = 31 * shape + Float.floatToIntBits((float) v.z);
        }

        @Override
        public void put(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int alpha, int profile) {
            assertTrue(alpha > 0 && alpha <= 255);
            assertTrue(profile >= ImpactCanvas.FILL && profile < ImpactCanvas.PROFILES);
            vertex(a);
            vertex(b);
            vertex(c);
            vertex(d);
            quads++;
        }
    }

    private static Capture frame(AuthorCalligraphyVfxPacket p, float t, double density, int limit) {
        Capture out = new Capture();
        ImpactCanvas canvas = new ImpactCanvas(EYE, new Vec3(p.lookX(), p.lookY(), p.lookZ()),
                TIP, density, limit, out);
        BrushImpactRenderer.draw(canvas, p, t);
        assertEquals(out.quads, canvas.used());
        assertTrue(out.quads <= limit, p::toString);
        return out;
    }

    @Test
    void smokeAndWispsHaveUniqueInteriorsAndTransparentTileBoundaries() {
        Set<Long> fingerprints = new HashSet<>();
        for (int i = ImpactCanvas.HAZE; i < ImpactCanvas.PROFILES; i++) {
            long hash = 1;
            int visible = 0;
            for (int y = -16; y <= 16; y++) for (int x = -16; x <= 16; x++) {
                int pixel = CalligraphyVfxTextures.turbulenceTexel(x/16f, y/16f, i);
                int alpha = pixel >>> 24;
                if (Math.abs(x) == 16 || Math.abs(y) == 16) assertEquals(0, alpha);
                if (alpha > 45) visible++;
                hash = hash * 31 + pixel;
            }
            assertTrue(visible > 60 && visible < 850);
            assertTrue(fingerprints.add(hash));
        }
    }

    @Test
    void prisonFormsWithoutOverlaysAndFallbackContactIsOnlyASmoothWave() {
        var seal = packet(PHASE_IMPRISON_SYNC, 2, 4, 0, "prison");
        BrushImpactRenderer.add(seal, 0);
        assertEquals(0, BrushImpactRenderer.size());
        var hit = new AuthorCalligraphyVfxPacket(PHASE_IMPRISON_IMPACT, 0, CASTER, -1, 0, 72, 2,
                2, 4, 0, 18, seal.seed(), "prison");
        for (double density : new double[]{.4, 1}) {
            for (float t : new float[]{0, .25f, .5f, .9f}) {
                assertEquals(0, frame(seal, t, density, 1100).quads);
                double radius = .14 + (2.9 - .14)*t;
                ImpactCanvas canvas = new ImpactCanvas(EYE, Vec3.ZERO, TIP, density, 1100,
                        (a,b,c,d,rgb,alpha,profile) -> {
                            assertEquals(ImpactCanvas.THREAD, profile);
                            assertEquals(radius, a.add(b).scale(.5).length(), 1e-6);
                            assertEquals(radius, c.add(d).scale(.5).length(), 1e-6);
                        });
                BrushImpactRenderer.draw(canvas, hit, t);
                if (t < .9f) assertTrue(canvas.used() > 0);
            }
        }
        assertEquals(0, frame(hit, 1, 1, 1100).quads);
    }

    @Test
    void everyImpactHasDistinctMovingGeometryAtBothDensities() {
        var packets = List.of(
                packet(PHASE_BANISH_RIFT, 0, 0, 1, ""),
                packet(PHASE_BANISH_IMPLODE, 0, 0, 1, ""),
                packet(PHASE_FALLING_MOUNTAIN, 2, -20, 0, ""),
                packet(PHASE_MOUNTAIN_IMPACT, 2, 70, 0, ""),
                packet(PHASE_WATER_SUBMERGE, 15, 0, 0, ""),
                packet(PHASE_WIND_FLAY, 0, 1, 0, ""),
                packet(PHASE_FIRE_ASH, 1, 2, 0, ""),
                packet(PHASE_LIGHTNING_DRAGON, 0, 0, 1, ""),
                packet(PHASE_LIGHTNING_SNAKES, 12, 0, 0, ""),
                packet(PHASE_DEATH_ENTITY_ASH, .9f, 1.8f, 0, ""),
                packet(PHASE_DEATH_BLOCK_ASH, .4f, .5f, .6f, "minecraft:stone"),
                packet(PHASE_DEATH_SKY_WITHER, 0, 0, 0, "天穹 寿尽"),
                packet(PHASE_LIFE_RECONSTRUCT, 1.4f, 2, 0, ""),
                packet(PHASE_IMPRINT_IMPACT, 0, 0, 1, "摹"),
                packet(PHASE_IMPRINT_IMPACT, 0, 0, 1, "赋"),
                packet(PHASE_IMPRINT_IMPACT, 0, 0, 1, "印"),
                packet(PHASE_IMPRINT_IMPACT, 0, 0, 1, "涤"));
        int low = 0, full = 0;
        for (double density : new double[]{.4, 1}) {
            Set<Long> sequences = new HashSet<>();
            for (var p : packets) {
                Set<Long> visibleShapes = new HashSet<>();
                long sequence = 1;
                for (int step = 0; step <= 12; step++) {
                    float t = step / 12f;
                    var mesh = frame(p, t, density, 1100);
                    if (mesh.quads > 0) visibleShapes.add(mesh.shape);
                    sequence = 31 * sequence + mesh.shape;
                    if (density < 1) low += mesh.quads;
                    else full += mesh.quads;
                    if (step == 4) assertEquals(Math.min(7, mesh.quads), frame(p, t, density, 7).quads);
                }
                assertTrue(visibleShapes.size() >= 2, () -> "Missing motion for " + p);
                assertTrue(sequences.add(sequence), () -> "Repeated geometry for " + p);
            }
        }
        assertTrue(low < full && low > 0);
    }

    @Test
    void cameraOnAxisAndZeroDirectionStillRespectBudget() {
        Capture out = new Capture();
        var canvas = new ImpactCanvas(Vec3.ZERO, Vec3.ZERO, TIP, .4, 9, out);
        canvas.line(Vec3.ZERO, Vec3.ZERO, .1, 0xffffff, 1);
        assertEquals(0, out.quads);
        canvas.line(Vec3.ZERO, canvas.dir(), .1, 0xffffff, 1);
        canvas.spark(Vec3.ZERO, .2, 0xffffff, 2);
        assertEquals(2, out.quads);
        canvas.ring(Vec3.ZERO, canvas.dir(), 3, .1, 0xffffff, 1, 160);
        assertEquals(9, out.quads);
        assertEquals(out.quads, canvas.used());
    }

    private static void add(int phase, int ticks, long seed, double x, long now, int expected) {
        BrushImpactRenderer.add(new AuthorCalligraphyVfxPacket(phase, 0, CASTER, -1,
                x, 70, 0, 6, 0, 0, ticks, seed, "prison"), now);
        assertEquals(expected, BrushImpactRenderer.size(), () -> "phase=" + phase + " time=" + now);
    }

    @Test
    void filterSecondaryPacketsAndGroupOnlyNearbySimultaneousFire() {
        add(PHASE_WRITING, 40, 1, 0, 0, 0);
        add(PHASE_IMPRINT_IMPACT, 40, 1, 0, 0, 0);
        BrushImpactRenderer.add(packet(PHASE_FIRE_ASH, 1, 0, 0, "@fireblock:stone"), 0);
        assertEquals(0, BrushImpactRenderer.size());
        BrushImpactRenderer.add(packet(PHASE_FIRE_ASH, 1, 1, 0, "@fireblock:stone"), 0);
        assertEquals(1, BrushImpactRenderer.size());
        add(PHASE_FIRE_ASH, 40, 2, 4, 149, 1);
        add(PHASE_FIRE_ASH, 40, 3, 5, 149, 2);
        add(PHASE_FIRE_ASH, 40, 4, 0, 150, 3);
    }

    @Test
    void windRetainsOneEyePerCasterAndTimeWindow() {
        // The first victim can arrive before the field and with the entire 110 ticks.
        BrushImpactRenderer.add(new AuthorCalligraphyVfxPacket(PHASE_WIND_FLAY, 0,
                CASTER, 37, 0, 70, 0, 1, 0, 0, 110, 19, "@wind:body"), 0);
        assertEquals(0, BrushImpactRenderer.size());
        add(PHASE_WIND_FLAY, 109, 1, 0, 0, 0);
        add(PHASE_WIND_FLAY, 110, 2, 0, 0, 1);
        add(PHASE_WIND_FLAY, 110, 3, 12, 119, 1);
        BrushImpactRenderer.add(new AuthorCalligraphyVfxPacket(PHASE_WIND_FLAY, 0,
                new UUID(3, 4), -1, 0, 70, 0, 0, 0, 0, 110, 2), 119);
        assertEquals(2, BrushImpactRenderer.size());
        add(PHASE_WIND_FLAY, 110, 4, 12, 120, 3);
    }

    @Test
    void resurrectionBindingAndPrisonUpdatesDoNotRestartTheEffect() {
        add(PHASE_LIFE_RECONSTRUCT, 62, 1, 0, 0, 1);
        add(PHASE_LIFE_RECONSTRUCT, 62, 2, .6, 10, 1);
        add(PHASE_LIFE_RECONSTRUCT, 62, 3, 1, 10, 2);
        BrushImpactRenderer.add(new AuthorCalligraphyVfxPacket(PHASE_LIFE_RECONSTRUCT, 0,
                CASTER, 42, 0, 70, 0, 1, 2, 1, 46, 4), 800);
        assertEquals(2, BrushImpactRenderer.size());
        add(PHASE_IMPRISON_SYNC, 1, 9, 0, 810, 2);
        add(PHASE_IMPRISON_SYNC, 1, 9, 0, 820, 2);
        add(PHASE_IMPRISON_IMPACT, 18, 9, 1, 830, 3);
        add(PHASE_IMPRISON_IMPACT, 18, 9, 3, 989, 3);
        add(PHASE_IMPRISON_IMPACT, 18, 9, 3, 990, 4);
        add(PHASE_IMPRISON_IMPACT, 24, 9, 0, 991, 4);
        add(PHASE_IMPRISON_SYNC, 0, 9, 0, 992, 2);
    }

    @Test
    void onlyConfirmedImprintsCanTriggerAndLongDurationsAreCapped() {
        int count = 0;
        for (String glyph : List.of("摹", "赋", "印", "涤")) {
            var writing = packet(PHASE_WRITING, 0, 0, 1, glyph);
            BrushImpactRenderer.add(writing, count);
            assertEquals(count, BrushImpactRenderer.size());
            assertEquals(0, frame(writing, .4f, 1, 1100).quads);
            BrushImpactRenderer.add(new AuthorCalligraphyVfxPacket(PHASE_IMPRINT_IMPACT, 0,
                    CASTER, 9, 0, 70, 0, 0, 0, 1, 500, count, glyph), count);
            assertEquals(++count, BrushImpactRenderer.size());
        }
        add(PHASE_WATER_SUBMERGE, 20, 10, 0, 9999, 5);
        add(PHASE_WATER_SUBMERGE, 20, 11, 0, 10003, 2);
    }

    @Test
    void mountainCracksUseSyncedTerrain() {
        assertTrue(BrushCosmicImpacts.SURFACE.sendToClient());
    }

    @Test
    void queueBoundsAndExpiryUseTheOriginalStartTime() {
        for (int i = 0; i < 45; i++) add(PHASE_WATER_SUBMERGE, 20, i, i, 0, Math.min(32, i + 1));
        add(PHASE_WATER_SUBMERGE, 20, 44, 44, 999, 32);
        add(PHASE_WATER_SUBMERGE, 20, 44, 44, 1000, 1);
        add(PHASE_WATER_SUBMERGE, 20, 44, 44, 1001, 1);
        add(PHASE_WATER_SUBMERGE, 20, 45, Double.NaN, 1002, 1);
    }
}

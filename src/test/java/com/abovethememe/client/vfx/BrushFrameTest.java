package com.abovethememe.client.vfx;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;
import static net.minecraft.world.entity.HumanoidArm.LEFT;
import static net.minecraft.world.entity.HumanoidArm.RIGHT;
import static org.junit.jupiter.api.Assertions.*;

class BrushFrameTest {
    @Test void silhouetteFitsTheWritingAxisAndLeavesTheDropSuspended() {
        var quads=BrushSilhouette.QUADS;
        assertEquals(0,quads.length%4);
        assertTrue(quads.length>0);
        float min=1, max=0, thickness=0;
        for(int i=0;i<quads.length;i+=4) {
            float near=quads[i].d(),far=quads[i+2].d();
            assertTrue(near<=far);
            assertFalse(near<.029f && far>.029f,"the bristles must not cover the gap above the drop");
            min=Math.min(near,min);
            max=Math.max(far,max);
            for(int k=i;k<i+4;k++) {
                var point=quads[k];
                thickness=Math.max(thickness,(float)Math.hypot(point.u(),point.v()));
                if(point.d()==0) assertEquals(0,point.flex());
            }
        }
        assertEquals(0,min,1e-5);
        assertEquals(1.02f,max,1e-5);
        assertTrue(thickness>.03f && thickness<.055f);
    }

    private final BrushFrame frame = new BrushFrame();
    private final UUID local = new UUID(1, 1);
    private final UUID other = new UUID(2, 2);

    @Test
    void playerIdReadsLeftToRightOnBothSides() {
        Vec3 forward = new Vec3(0, 0, -1);
        Vec3 right = new Vec3(1, 0, 0);
        Vec3 center = new Vec3(12, 64, 8);
        assertSame(right, BrushFrame.readingRight(right, forward, center, center.add(0, 1, 2)));
        assertEquals(-1, BrushFrame.readingRight(right, forward, center, center.add(0, -1, -2)).x);
        assertSame(right, BrushFrame.readingRight(right, forward, center, center.add(3, 0, 0)));
    }

    @Test
    void offhandCastDoesNotHideTheMainHandEvenWithTwoBrushes() {
        frame.start(local, true, 0, 1400);
        frame.drawn(local, Vec3.ZERO);
        assertEquals(OFF_HAND, frame.hand(local, true, true));
        assertFalse(frame.replaces(local, frame.hand(local, true, true), MAIN_HAND));
        assertTrue(frame.replaces(local, frame.hand(local, true, true), OFF_HAND));
        assertEquals(MAIN_HAND, frame.hand(other, true, true));
        assertNull(frame.hand(other, false, false));
        frame.start(local, false, 1600, 1400);
        assertEquals(MAIN_HAND, frame.hand(local, true, true));
    }

    @Test
    void lastFlakeKeepsOneReceiverButNoStateCrossesWorlds() {
        frame.receive(local, 4000);
        frame.receive(local, 3000);
        frame.receive(other, 2500);
        frame.drawn(local, Vec3.ZERO);
        frame.beginFrame(3999);
        assertNull(frame.tip(local));
        assertTrue(frame.receiving(local, 3999));
        assertFalse(frame.receiving(other, 3999));
        frame.beginFrame(4000);
        assertFalse(frame.hasReceivers());
        frame.start(local, true, 4100, 1400);
        frame.receive(local, 6000);
        frame.reset();
        assertEquals(MAIN_HAND, frame.hand(local, true, true));
        assertFalse(frame.hasReceivers());
    }

    @Test
    void skyUsesTheSameDirectionInExternalViews() {
        var eye = new Vec3(14, 202, 10);
        var fwd = new Vec3(0, .8, -.6);
        var up = new Vec3(0, .6, .8);
        for (boolean sky : new boolean[]{true, false}) {
            var page = BrushFrame.writingCenter(eye.add(fwd.scale(2.15)), fwd, up, sky);
            assertEquals(sky ? 24 : 2.85, page.subtract(eye).dot(fwd), 1e-6);
            assertTrue(page.subtract(eye).dot(up) > 1);
        }
    }

    @Test
    void oldAshCanFollowTheNewInscriptionWithoutClaimingAnotherPlayersHand() {
        Vec3 nib = new Vec3(-2, 4, 17);
        frame.drawn(other, nib);
        assertNull(frame.tip(local));
        assertFalse(frame.replaces(local, MAIN_HAND, MAIN_HAND));
        frame.drawn(local, Vec3.ZERO);
        assertSame(nib, frame.tip(other));
        assertSame(Vec3.ZERO, frame.tip(local));
        assertTrue(frame.replaces(local, MAIN_HAND, MAIN_HAND));
        assertFalse(frame.replaces(local, MAIN_HAND, OFF_HAND));
    }

    @Test
    void restoreOnTheFirstFrameWithoutABrushEvenIfTheGlyphIsStillVisible() {
        frame.drawn(local, Vec3.ZERO);
        assertTrue(frame.replaces(local, OFF_HAND, OFF_HAND));
        assertFalse(frame.replaces(local, OFF_HAND, MAIN_HAND));
        assertFalse(frame.replaces(local, null, OFF_HAND));
        frame.clear();
        assertNull(frame.tip(local));
        assertFalse(frame.replaces(local, OFF_HAND, OFF_HAND));
    }

    @Test
    void singleVerdictMovesContinuouslyEvenFromSkyDepth() {
        for (double depth : new double[] {2.85, 24}) {
            for (int i = 0; i <= 20; i++) {
                float t = i / 20f;
                float u = BrushFrame.travel(t, depth, .84);
                Vec3 tip = new Vec3(.1 * depth, 0, depth).lerp(new Vec3(.32, 0, .84), u);
                assertEquals(.1 * (1 - t) + (.32 / .84) * t, tip.x / tip.z, 1e-5);
            }
        }
    }

    @Test
    void returnSideTracksBothHandPreferenceAndSlot() {
        assertEquals(1, BrushFrame.side(RIGHT, MAIN_HAND));
        assertEquals(-1, BrushFrame.side(RIGHT, OFF_HAND));
        assertEquals(-1, BrushFrame.side(LEFT, MAIN_HAND));
        assertEquals(1, BrushFrame.side(LEFT, OFF_HAND));
    }
}

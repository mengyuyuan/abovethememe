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
    private final BrushFrame frame = new BrushFrame();
    private final UUID local = new UUID(1, 1);
    private final UUID other = new UUID(2, 2);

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

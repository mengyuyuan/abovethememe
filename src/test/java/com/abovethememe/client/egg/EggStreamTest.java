package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggFrame;
import com.abovethememe.core.egg.EggPhoto;
import org.junit.jupiter.api.Test;
import java.nio.ByteBuffer;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

final class EggStreamTest {
    private static final long MS = 1_000_000L;
    private static EggFrame view(float yaw, float x) {
        return new EggFrame(yaw,0,x,0,0,0,0,List.of(),List.of());
    }

    @Test void displayClockIsIndependentOfRenderRate() {
        for (int rate : new int[]{30,60,75,90,120,144,240}) {
            var flow = new EggFlow();
            int total = 0;
            long start = 1_000*MS;
            for (int i=0;i<rate*3;i++) {
                long now = start + i*1_000_000_000L/rate;
                if (!flow.ready(now)) continue;
                flow.sampled(now);
                flow.acknowledge(flow.sent(now,60_000),now+9*MS);
                total++;
            }
            assertEquals(Math.min(60,rate)*3,total,1.0,"render rate " + rate);
        }
    }

    @Test void normalLongRttDoesNotPeriodicallyFreezeVideo() {
        var flow = new EggFlow();
        int[] ids = new int[180];
        int issued = 0;
        for (int i=0;i<ids.length;i++) {
            long now = 1_000*MS + i*1_000_000_000L/60;
            if (i >= 9 && ids[i-9]!=0) flow.acknowledge(ids[i-9],now);
            if (!flow.ready(now)) continue;
            flow.sampled(now);
            ids[i] = flow.sent(now,48_000);
            if (i >= 60) issued++;
        }
        assertTrue(issued >= 119);
    }

    @Test void briefServerHitchDoesNotLeaveLanBlurryForSeconds() {
        var flow = new EggFlow();
        long t = 1000*MS;
        for (int i=0;i<10;i++,t+=17*MS) flow.acknowledge(flow.sent(t,42_000),t+5*MS);
        int delayed = flow.sent(t,42_000);
        flow.acknowledge(delayed,t+156*MS);
        assertTrue(flow.width(false)>=1024);
        t+=170*MS;
        for (int i=0;i<15;i++,t+=17*MS) flow.acknowledge(flow.sent(t,42_000),t+5*MS);
        assertEquals(1280,flow.width(false));
    }

    @Test void aSmallMovingViewMustNotFloodASlowLinkWithLosslessFrames() throws java.io.IOException {
        // At low resolution even an uncompressible frame fits the packet cap, not the link.
        byte[] raw = new byte[256*144*3];
        new java.util.Random(24).nextBytes(raw);
        var pixels = new EggCodec.Pixels(256,144,raw);
        var unrestricted = new EggCodec.Encoder().next(4,false,pixels,MS);
        assertTrue(unrestricted.lossless());
        int target = 18_620;
        var slow = new EggCodec.Encoder();
        var compact = slow.next(4,false,pixels,MS,target);
        assertFalse(compact.lossless());
        assertTrue(compact.bytes().length <= target);
        assertEquals(256,new EggCodec.Decoder().next(compact).width());
        var idle = slow.next(4,false,pixels,21*MS,target);
        assertFalse(idle.lossless());
    }

    @Test void isolatedTimeoutOnMeteredLinkDoesNotLockSlowTier() {
        var flow = new EggFlow();
        long t = 1000*MS;
        flow.acknowledge(flow.sent(t,20_000),t+90*MS);
        int width = flow.width(false);
        t += 100*MS;
        for (int i=0;i<9;i++,t+=17*MS) flow.sent(t,18_000);
        assertFalse(flow.ready(t+80*MS));
        assertTrue(flow.ready(t+180*MS));
        assertEquals(width,flow.width(false));
        int probe = flow.sent(t+180*MS,18_000);
        flow.acknowledge(probe,t+270*MS);
        assertEquals(width,flow.width(false));
    }

    @Test void slowEncodeReducesOnlyTheBusyView() {
        var flow = new EggFlow();
        for (int i=0;i<10;i++) flow.encoded(true,flow.width(true),28*MS,100_000);
        assertTrue(flow.width(true)<1920);
        assertEquals(1280,flow.width(false));
        flow.reset();
        assertEquals(1920,flow.width(true));
    }

    private static EggPhoto photo(int marker) {
        return new EggPhoto(13,false,ByteBuffer.allocate(20).putInt(marker).array());
    }

    @Test void backlogKeepsTheReferenceAndRecentDeltasOnly() {
        var q = new EggStream();
        var key = photo(EggPhoto.RGB);
        assertTrue(q.offer(key));
        var last = photo(EggPhoto.DELTA);
        for (int i=0;i<15;i++) assertFalse(q.offer(photo(EggPhoto.DELTA)));
        assertFalse(q.offer(last));
        assertSame(key,q.take());
        assertNotNull(q.take());
        assertNotNull(q.take());
        assertSame(last,q.take());
        assertNull(q.take());
        assertTrue(q.offer(last));
        q.clear();
        assertNull(q.take());
    }

    @Test void presentsBurstsAcrossFramesAndPurgesStaleScreens() {
        var q = new EggStream();
        var a = new EggCodec.Pixels(8,2,new byte[48]);
        var b = new EggCodec.Pixels(8,2,new byte[48]);
        q.decoded(a,false);
        q.decoded(b,false);
        assertSame(a,q.present(1000*MS).pixels());
        assertNull(q.present(1002*MS));
        assertSame(b,q.present(1017*MS).pixels());
        q.decoded(a,false);
        q.decoded(b,true);
        assertTrue(q.present(1034*MS).menu());
        q.decoded(a,true);
        q.decoded(b,true);
        assertSame(b,q.present(1400*MS).pixels());
        q.decoded(a,true);
        q.clear();
        assertNull(q.present(1500*MS));
    }

    @Test void shortestTurnAcrossNorthAndContinuousMovementAcrossBlocks() {
        var motion = new EggMotion();
        var a = view(179,.7f);
        var b = view(-179,1.5f);
        assertSame(a,motion.sample(a,0));
        var first = motion.sample(b,100*MS);
        var middle = motion.sample(b,148*MS);
        assertTrue(first.x()>.7 && first.x()<middle.x() && middle.x()<1.5);
        assertTrue(Math.abs(middle.yaw()) >= 179);
        assertSame(b,motion.sample(b,210*MS));
        var warp = view(0,-64);
        assertSame(warp,motion.sample(warp,300*MS));
        var reconnect = view(120,-63);
        assertSame(reconnect,motion.sample(reconnect,1000*MS));
    }
}

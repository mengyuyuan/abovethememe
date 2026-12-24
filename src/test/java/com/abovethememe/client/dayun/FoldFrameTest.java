package com.abovethememe.client.dayun;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FoldFrameTest {
    private static final long MS=1_000_000L;

    @Test void alternatingEarlyAndLatePacketsDoNotChangeWalkingSpeed() {
        var track=new FoldFrame.Timeline<Integer>();
        long[] arrivals={0,39,111,141,212,247,301};
        int next=0;
        double previous=0;
        for (long ms=0;ms<366;ms++) {
            if (next<arrivals.length && ms==arrivals[next]) track.append(next++,ms*MS);
            var step=track.advance(ms*MS);
            assertNotNull(step);
            double current=step+track.fraction(ms*MS);
            if (ms>16) assertEquals(1.0/50,current-previous,1e-9,"at "+ms+"ms");
            previous=current;
        }
        assertNull(track.advance(366*MS));
        assertNull(track.tail());
    }

    @Test void earlyDirectionChangeFinishesAtCreaseBeforeStartingNextLeg() {
        var track=new FoldFrame.Timeline<String>();
        track.append("floor",0);
        track.append("wall",33*MS);
        assertEquals("floor",track.advance(61*MS));
        assertEquals(.9,track.fraction(61*MS),1e-9);
        assertEquals("wall",track.advance(66*MS));
        assertEquals(0,track.fraction(66*MS));
        assertNull(track.advance(150*MS));
        track.append("reverse",500*MS);
        assertEquals(0,track.fraction(500*MS));
        assertEquals("reverse",track.advance(530*MS));
    }

    @Test void twoUpdatesInOneFrameKeepThePhaseOfTheUnfinishedWalk() {
        var track=new FoldFrame.Timeline<Integer>();
        track.append(0,0);
        assertEquals(0,track.advance(61*MS));
        track.append(1,102*MS);
        track.append(2,102*MS);
        assertEquals(1,track.advance(102*MS));
        assertEquals(.72,track.fraction(102*MS),1e-9);
        assertEquals(2,track.advance(116*MS));
        assertNull(track.advance(166*MS));
    }

    @Test void displayedStopOnALateTurnResumesImmediatelyWithoutSkippingTheCorner() {
        var track=new FoldFrame.Timeline<String>();
        track.append("floor",0);
        assertNull(track.advance(71*MS));
        track.append("wall",82*MS);
        assertEquals(0,track.fraction(82*MS));
        track.append("ceiling",100*MS);
        assertEquals("wall",track.advance(107*MS));
        assertEquals(.5,track.fraction(107*MS),1e-9);
        assertEquals("ceiling",track.advance(132*MS));
    }

    @Test void staleInputCannotAccumulateDuringAPause() {
        var track=new FoldFrame.Timeline<Integer>();
        for (int i=0;i<24;i++) track.append(i,0);
        assertEquals(23,track.tail());
        assertNull(track.advance(166*MS));
    }
}

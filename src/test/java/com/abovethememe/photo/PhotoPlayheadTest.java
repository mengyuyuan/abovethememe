package com.abovethememe.photo;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PhotoPlayheadTest {
    @Test void everyRenderFrameAdvancesBetweenTenHzPackets() {
        for (int hz:new int[]{60,120,144}) {
            var head=new PhotoPlayhead();
            var id=UUID.randomUUID();
            int packet=0;
            double previous=-101;
            for (int i=0;i<=hz;i++) {
                long now=Math.round(i*1e9/hz);
                while (packet<=10 && packet*100000000L<=now) {
                    long arrival=packet*100000000L;
                    head.accept(id,-100+packet*2,100,true,arrival);
                    packet++;
                }
                double sample=head.sample(now,false);
                assertTrue(sample>previous);
                assertEquals(-100+20.0*i/hz,sample,1e-5);
                previous=sample;
            }
        }
    }

    @Test void jitterPauseSeekAndPhotoSwitch() {
        var h=new PhotoPlayhead();
        var id=UUID.randomUUID();
        h.accept(id,-4,80,true,0);
        var first=h.sample(108000000,false);
        h.accept(id,-2,80,true,110000000);
        assertTrue(h.sample(111000000,false)>first);
        h.accept(id,0,80,false,200000000);
        assertEquals(0,h.sample(900000000,false));
        h.accept(id,-300,80,true,1000000000);
        assertEquals(-299,h.sample(1050000000,false));
        assertEquals(-299,h.sample(5050000000L,true));
        h.accept(UUID.randomUUID(),10,11,true,5100000000L);
        assertEquals(11,h.sample(5500000000L,false));
    }

    @Test void lidAndSwingAreTimeBased() {
        assertEquals(.5625,PhotoPlayhead.openness(0xff<<12,4.5),1e-6);
        assertEquals(.75,PhotoPlayhead.openness(0xff<<8,6),1e-6);
        assertEquals(0,PhotoPlayhead.openness(0,4));
        assertEquals(.95,PhotoPlayhead.swing(.9f,.1f,.25f),1e-6);
        assertEquals(.05,PhotoPlayhead.swing(.9f,.1f,.75f),1e-6);
    }
}

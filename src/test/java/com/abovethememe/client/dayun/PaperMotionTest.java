package com.abovethememe.client.dayun;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static com.abovethememe.client.dayun.PaperMotion.*;

class PaperMotionTest {
    @Test void boatCanInterruptAnUnfinishedFlightWithoutACut() {
        var t=new Track();
        assertEquals(1,t.sample(FLAT,20).sheet());
        t.sample(PLANE,22);
        var before=t.sample(PLANE,24.5);
        assertTrue(before.plane()>0 && before.plane()<1);
        assertEquals(before,t.sample(BOAT,24.5));
        double previous=0;
        for(double tick=24.5;tick<=30;tick+=.25) {
            var shape=t.sample(BOAT,tick);
            assertTrue(shape.boat()>=previous);
            previous=shape.boat();
            assertEquals(1,shape.boat()+shape.plane()+shape.sheet(),1e-8);
            fold(shape,(a,b,c,d,u,v,x,y)->{
                for (var p:List.of(a,b,c,d)) assertTrue(Double.isFinite(p.lengthSqr()) && p.length()<3);
            });
        }
        assertEquals(1,previous);
        t.sample(FLAT,31);
        assertEquals(1,t.sample(FLAT,38).sheet(),1e-7);
    }

    @Test void overlapSelectionSticksToTheChosenIdentityAndIncludesTheUnderlyingBlock() {
        var ids=List.of(42,8,-1);
        assertEquals(8,SurfaceCursor.choose(ids,42,1));
        assertEquals(8,SurfaceCursor.choose(List.of(8,42,-1),8,0));
        assertEquals(-1,SurfaceCursor.choose(ids,8,1));
        assertEquals(42,SurfaceCursor.choose(ids,-1,1));
        assertEquals(42,SurfaceCursor.choose(ids,7,0));
    }
}

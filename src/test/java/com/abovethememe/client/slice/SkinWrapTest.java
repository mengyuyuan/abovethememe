package com.abovethememe.client.slice;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class SkinWrapTest {
    private record Region(Direction side,SkinPattern part,float x0,float x1,float y0,float y1) {
        double area() { return (x1-x0)*(y1-y0); }
        boolean overlaps(Region other) {
            return Math.max(x0,other.x0)<Math.min(x1,other.x1)
                    && Math.max(y0,other.y0)<Math.min(y1,other.y1);
        }
    }

    @Test void everyFaceIsTiledExactlyOnce() {
        for (boolean tall : new boolean[]{false,true}) for (boolean slim : new boolean[]{false,true}) {
            var regions=new ArrayList<Region>();
            SkinWrap.layout(tall,slim,(side,part,x0,x1,y0,y1) -> regions.add(new Region(side,part,x0,x1,y0,y1)));
            for (var side : Direction.values()) {
                var panels=regions.stream().filter(p -> p.side==side).toList();
                for (var p : panels) {
                    assertTrue(0<=p.x0 && p.x0<p.x1 && p.x1<=1 && 0<=p.y0 && p.y0<p.y1 && p.y1<=1);
                    for (var q : panels) if (p!=q) assertFalse(p.overlaps(q));
                }
                assertEquals(1,panels.stream().mapToDouble(Region::area).sum(),1e-6);
            }
            var heads=regions.stream().filter(p -> p.part==SkinPattern.FACE).toList();
            assertEquals(1,heads.size());
            var face=heads.get(0);
            assertEquals(Direction.SOUTH,face.side);
            assertEquals(0,face.x0);
            assertEquals(1,face.x1);
            assertEquals(0,face.y0);
        }
    }

    @Test void slimArmsUseThreeTexelsAndShiftTheBackAndOutside() {
        for (var arm : new SkinPattern[]{SkinPattern.LEFT,SkinPattern.RIGHT,SkinPattern.LEFT_BACK,SkinPattern.RIGHT_BACK}) {
            for(boolean outer : new boolean[]{false,true}) {
                assertEquals(2.94f,64*(arm.u(outer,true,1)-arm.u(outer,true,0)),.001f);
                assertEquals(3.94f,64*(arm.u(outer,false,1)-arm.u(outer,false,0)),.001f);
            }
        }
        assertEquals(43.03f,SkinPattern.LEFT_BACK.u(false,true,0)*64,.001f);
        assertEquals(59.03f,SkinPattern.LEFT_BACK.u(true,true,0)*64,.001f);
        assertEquals(51.03f,SkinPattern.RIGHT_BACK.u(false,true,0)*64,.001f);
        assertEquals(55.03f,SkinPattern.LEFT_SIDE.u(true,true,0)*64,.001f);
    }

    @Test void allIslandsStayInsideTheTextureIncludingOuterLayers() {
        for (var patch : SkinPattern.values()) for (boolean extra : new boolean[]{false,true}) {
            assertTrue(patch.v(extra,-.1f)>0 && patch.v(extra,1.1f)<1);
            for(boolean slim : new boolean[]{false,true}) {
                float start=patch.u(extra,slim,-.1f),end=patch.u(extra,slim,1.1f);
                assertTrue(start>0 && end<1 && start<end);
            }
        }
    }
}

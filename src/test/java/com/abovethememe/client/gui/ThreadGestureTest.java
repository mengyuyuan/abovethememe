package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptBranch;
import org.junit.jupiter.api.Test;

import static com.abovethememe.core.conceptknife.ConceptBranch.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static org.junit.jupiter.api.Assertions.*;

class ThreadGestureTest {
    @Test
    void fastSwipeHitsTheDrawnCurveOnEitherSide() {
        for (int side : new int[] {-1, 1}) {
            var path = new ThreadCanvas.Silk(100, 70, 100 + side * 60, 50, 6, .75f);
            float x = path.atX(.5f), y = path.atY(.5f);
            assertEquals(.25f, path.crossing(x, y - 10, 0, 40), .005f);
            assertEquals(.75f, path.crossing(x, y + 30, 0, -40), .005f);
            assertEquals(.5f, path.crossing(x - 8 * side, y - 20, 16 * side, 40), .005f);
        }
    }

    @Test
    void browsingTheThreadAndReadingTheLabelDoNotCut() {
        var path = new ThreadCanvas.Silk(40, 60, 100, 60, 0);
        assertFalse(Float.isFinite(path.crossing(60, 60, 0, 0)));
        assertFalse(Float.isFinite(path.crossing(40, 58, 60, 4)));
        assertFalse(Float.isFinite(path.crossing(43, 40, 0, 40)));
        assertFalse(Float.isFinite(path.crossing(99, 40, 0, 40)));
        assertFalse(Float.isFinite(path.crossing(125, 40, 0, 40)));
        assertFalse(Float.isFinite(path.crossing(70, 40, 0, 18)));
    }

    @Test
    void floatingNodesLeaveSpaceForEachLabelAtDifferentScales() {
        int mask = (1 << ConceptBranch.values().length) - 1;
        for (int[] size : new int[][] {{320,240}, {455,256}, {534,300}, {960,540}}) {
            int w = size[0], h = size[1];
            var anchor = new ThreadSight.Anchor(w / 2f, h / 2f, 25);
            ConceptThreads.Layout last = null;
            for (float time : new float[] {1f, 3.4f, 6.5f}) {
                var layout = new ConceptThreads.Layout(w, h, mask, anchor, last, time, 1000, .016f, w * .4f, h * .45f);
                float left = 0, right = 0;
                for (var kind : ConceptBranch.values()) {
                    var node = layout.node(kind);
                    assertTrue(node.y() - (node.side() < 0 ? left : right) > 12, kind.label);
                    if (node.side() < 0) left = node.y();
                    else right = node.y();
                    layout.unfold(node, layout.rows(), 500, w / 2f, h / 2f);
                    float y = 0;
                    for (var wire : layout.wires) {
                        assertTrue(wire.v() - y > 11, kind.label);
                        assertTrue(wire.v() < h - 55);
                        assertTrue((wire.u() - wire.x()) * node.side() > 12);
                        assertTrue(wire.u() >= layout.leafWidth() && wire.u() <= w - layout.leafWidth());
                        y = wire.v();
                    }
                }
                last = layout;
            }
        }
    }

    @Test
    void nativePartsStayDiscoverableWithoutClaimingTheyWereGrafted() {
        var furnace = new TraitEntry(KIND_RULE, 0, "part:time", "[熔炼] 时间", "", false);
        assertNotEquals(0, classify(furnace, MODE_BLOCK) & TRAIT.bit());
        assertEquals(0, classify(furnace, MODE_BLOCK) & GRAFT.bit());
        assertEquals(0, classify(furnace, MODE_OFFHAND_ITEM) & GRAFT.bit());
        assertNotEquals(0, classify(furnace, MODE_ENTITY) & GRAFT.bit());
        var piston = new TraitEntry(KIND_RULE, 0, "piston:pull", "[活塞] 拉回", "", false);
        var borrowed = new TraitEntry(KIND_RULE, 0, "piston:pull", "[已嫁接] 拉回", "", false);
        assertEquals(0, classify(piston, MODE_BLOCK) & GRAFT.bit());
        assertNotEquals(0, classify(borrowed, MODE_BLOCK) & GRAFT.bit());
        assertNotEquals(0, classify(borrowed, MODE_BLOCK) & LAW.bit());
    }
}

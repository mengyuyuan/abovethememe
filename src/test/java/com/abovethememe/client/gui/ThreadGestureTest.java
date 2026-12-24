package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptBranch;
import org.junit.jupiter.api.Test;
import org.joml.Vector3f;

import static com.abovethememe.core.conceptknife.ConceptBranch.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static org.junit.jupiter.api.Assertions.*;

class ThreadGestureTest {
    @Test
    void openLiveStatesFirstThenInstalledGraftsOnTheirHosts() {
        for (int mode : new int[]{MODE_SELF, MODE_ENTITY}) {
            assertSame(INFECTION, ConceptThreads.openingBranch(mode, INFECTION.bit() | GRAFT.bit() | TRAIT.bit()));
            assertSame(GRAFT, ConceptThreads.openingBranch(mode, GRAFT.bit() | TRAIT.bit()));
            assertNull(ConceptThreads.openingBranch(mode, TRAIT.bit()));
        }
        assertSame(GRAFT, ConceptThreads.openingBranch(MODE_BLOCK, GRAFT.bit() | LAW.bit()));
        assertSame(LAW, ConceptThreads.openingBranch(MODE_WORLD, LAW.bit()));
        assertNull(ConceptThreads.openingBranch(MODE_CONTAINER_SLOT, GRAFT.bit()));
    }

    @Test
    void cameraProjectsBothViewDirectionsWithoutFallingBackToTheCentre() {
        var up = new Vector3f(0, 1, 0);
        for (int facing : new int[]{-1, 1}) {
            var front = new Vector3f(0, 0, facing);
            var point = ThreadMesh.project(new Vector3f(-facing, 1, 4*facing), front, up, 90, 320, 240);
            assertNotNull(point);
            assertEquals(190, point.x, .001f);
            assertEquals(90, point.y, .001f);
            assertNull(ThreadMesh.project(new Vector3f(0,0,-facing), front, up, 90, 320, 240));
            assertEquals(new Vector3f(0,0,facing), front);
        }
    }

    @Test
    void missingAndExpandedBranchesDoNotMoveTheOtherCategories() {
        int all = (1 << ConceptBranch.values().length) - 1;
        var anchor = new ThreadSight.Anchor(267,150,26,16);
        var full = new ConceptThreads.Layout(534,300,all,anchor,null,2.5f,900,.1f,271,148,null);
        assertEquals(-1,full.node(SKILL).side());
        assertEquals(1,full.node(SOUND).side());
        for (var keep : ConceptBranch.values()) {
            var one = new ConceptThreads.Layout(534,300,keep.bit(),anchor,null,2.5f,900,.1f,271,148,null);
            assertEquals(full.node(keep),one.node(keep));
            var open = new ConceptThreads.Layout(534,300,all,anchor,null,2.5f,900,.1f,271,148,keep);
            open.unfold(open.node(keep),open.rows(),900,271,148);
            for (var other : ConceptBranch.values()) if (other!=keep)
                assertEquals(full.node(other),open.node(other));
        }
    }

    @Test
    void openingAnOuterBranchLeavesAnUnobstructedLaneForEveryStrand() {
        int mask = (1 << ConceptBranch.values().length) - 1;
        for (int w : new int[]{320, 454, 534, 960}) {
            int h=Math.max(240,w*9/16);
            var anchor=new ThreadSight.Anchor(w*.48f,h*.53f,26,16);
            for (var open : ConceptBranch.values()) {
                var layout = new ConceptThreads.Layout(w,h,mask,anchor,null,2.7f,1000,.04f,0,0,open);
                var hub = layout.node(open);
                layout.unfold(hub,layout.rows(),550,0,0);
                for (var n : layout.nodes) if (n!=hub && n.side()==hub.side()) {
                    assertTrue((layout.wires[0].x()-n.x())*n.side()>=15.99f, open.label);
                }
                for (int i=1; i<layout.wires.length; i++) {
                    var first=layout.wires[i-1];
                    var next=layout.wires[i];
                    for (float fraction : new float[]{.25f,.5f,.75f}) {
                        float x=first.atX(fraction);
                        assertTrue(first.atY(fraction)<next.atY(next.at(x)),open.label);
                    }
                }
            }
        }
    }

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
            var anchor = new ThreadSight.Anchor(w / 2f, h / 2f, 25, 14);
            ConceptThreads.Layout last = null;
            for (float time : new float[] {1f, 3.4f, 6.5f}) {
                var layout = new ConceptThreads.Layout(w, h, mask, anchor, last, time, 1000, .016f, w * .4f, h * .45f, SOUND);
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
    void browsingOutwardAcrossTheFanIsDistinctFromCuttingAThread() {
        for (int side : new int[]{-1,1}) {
            var wire = new ThreadCanvas.Silk(100,80,100+side*82,69,8);
            var knot = new ConceptThreads.Node(100,80,side,.4f,1,0,wire);
            float x=wire.atX(.68f), y=wire.atY(.68f);
            assertTrue(ConceptThreads.towardNames(knot,x,y,side*6,0));
            assertTrue(ConceptThreads.towardNames(knot,x,y,x-knot.x(),y-knot.y()));
            assertFalse(ConceptThreads.towardNames(knot,x,y+8,0,16));
            assertTrue(Float.isFinite(wire.crossing(x,y-8,0,16)));
            assertFalse(ConceptThreads.towardNames(knot,x,y,-side*6,0));
        }
    }

    @Test
    void playerBarsStayTogetherAfterGraftsWhenCreativeImmunityDisappears() {
        var attached = new TraitEntry(KIND_SELF_BORROWED,1,"bit:1","嫁接","",false);
        var immunity = new TraitEntry(KIND_BIO_PASSIVE,0,"bio:immunity","免疫","",false);
        var mode = new TraitEntry(KIND_HUD_TRAIT,0,"hud:gamemode","创造模式","",false);
        var bag = new TraitEntry(KIND_HUD_TRAIT,0,"hud:backpack","主背包","",false);
        var rows = new java.util.ArrayList<>(java.util.List.of(immunity,mode,bag,attached));
        ConceptThreads.prioritizePlayerRows(rows,java.util.List.of(attached));
        assertEquals(java.util.List.of(attached,mode,bag,immunity),rows);
        rows.remove(immunity);
        ConceptThreads.prioritizePlayerRows(rows,java.util.List.of(attached));
        assertEquals(java.util.List.of(attached,mode,bag),rows);
    }

    @Test
    void playerFootstepsUseTheSoundBranchInBothViews() {
        var steps = new TraitEntry(KIND_HUD_TRAIT,0,"bio:silent_footsteps","脚步与振动","",false);
        assertEquals(SOUND.bit(),classify(steps,MODE_SELF));
        assertEquals(SOUND.bit(),classify(steps,MODE_ENTITY));
    }

    @Test
    void infectionIsFoundByKeyEvenInTranslationAndIsDistinctFromAnInfectiousGraft() {
        for (var key : new String[]{"kindness_meme","madubiao_meme","bitter_melancholy","impostor_meme"}) {
            var self = new TraitEntry(KIND_SELF_BORROWED,0,key+":self","100%","",false);
            String passive=key.equals("impostor_meme")?"bio:impostor_mimicry":"bio:"+key;
            var other = new TraitEntry(KIND_BIO_PASSIVE,0,passive,"100%","",false);
            assertEquals(INFECTION.bit(),classify(self,MODE_SELF));
            assertEquals(INFECTION.bit(),classify(other,MODE_ENTITY));
            var graft = new TraitEntry(KIND_SELF_BORROWED,0,"bio:"+passive,"MEME-001","",false);
            assertEquals(0,classify(graft,MODE_SELF)&INFECTION.bit());
            assertEquals(0,classify(other,MODE_OFFHAND_ITEM)&INFECTION.bit());
        }
        var full = new TraitEntry(KIND_BIO_PASSIVE,0,"locked:impostor_irreversible","100%","",true);
        assertEquals(INFECTION.bit(),classify(full,MODE_ENTITY));
        var law = new TraitEntry(KIND_WORLD_TRAIT,0,"time","昼夜","",false);
        assertEquals(LAW.bit(),classify(law,MODE_WORLD));
    }

    @Test
    void lawAndGraftLookUpTheSamePaperOnDifferentCarriers() {
        for (var key : new String[]{"bio:bio:rule_natural_regen","bio:rule:keep_inventory","bit:4","self:cloud",
                "bio:bio:rule_contagion:rule:meme_contagion","block_sp:fire_burn"}) {
            var entry = new TraitEntry(KIND_SELF_BORROWED,0,key,"","",false);
            for (var mode : new int[]{MODE_SELF,MODE_ENTITY}) {
                assertTrue(graftedLaw(classify(entry,mode)));
                assertEquals(GRAFT.bit()|LAW.bit(),classify(entry,mode)&(GRAFT.bit()|LAW.bit()));
                assertEquals(0,classify(entry,mode)&INFECTION.bit());
            }
        }
        var law = new TraitEntry(KIND_ITEM_SPECIAL,3,"ungraft:3","[已嫁接法则] 防火","",false);
        var food = new TraitEntry(KIND_ITEM_SPECIAL,2,"ungraft:2","食性","",false);
        var physical = new TraitEntry(KIND_BLOCK_TRAIT,0,"physical:8:8fe2","重力","",false);
        var nativeRule = new TraitEntry(KIND_WORLD_TRAIT,0,"world:open","天穹","",false);
        for (int mode : new int[]{MODE_ITEM_ENTITY,MODE_OFFHAND_ITEM,MODE_CONTAINER_SLOT}) {
            assertTrue(graftedLaw(classify(law,mode)));
            assertEquals(GRAFT.bit()|LAW.bit(),classify(law,mode)&(GRAFT.bit()|LAW.bit()));
            assertNotEquals(0,classify(food,mode)&GRAFT.bit());
            assertFalse(graftedLaw(classify(food,mode)));
        }
        assertEquals(GRAFT.bit()|LAW.bit(),classify(physical,MODE_BLOCK)&(GRAFT.bit()|LAW.bit()));
        assertEquals(0,classify(nativeRule,MODE_SELF)&GRAFT.bit());
        assertNotEquals(0,classify(nativeRule,MODE_SELF)&LAW.bit());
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
        assertTrue(graftedLaw(classify(borrowed, MODE_BLOCK)));
        assertFalse(graftedLaw(classify(piston, MODE_BLOCK)));
        assertFalse(graftedLaw(classify(furnace, MODE_BLOCK)));
        assertTrue(graftedLaw(classify(furnace, MODE_ENTITY)));
    }
}

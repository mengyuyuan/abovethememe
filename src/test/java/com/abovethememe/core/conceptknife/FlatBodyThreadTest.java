package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.flat2d.Flat2dCapabilityImpl;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.core.conceptknife.ConceptBranch.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static org.junit.jupiter.api.Assertions.*;

class FlatBodyThreadTest {
    @Test
    void oneLiveRowPerBodyWithBothRoutesAndTheOriginalAction() {
        var cap = new Flat2dCapabilityImpl();
        cap.set2d(true);
        cap.setSurfaceMode(SurfaceMode.SURFACE_CLING);
        for (boolean self : new boolean[]{true, false}) {
            var rows = new ArrayList<TraitEntry>();
            MemeInfections.appendFlatBody(rows, cap, self);
            assertEquals(1, rows.size());
            var row = rows.get(0);
            assertEquals(self ? KIND_SELF_BORROWED : KIND_BIO_PASSIVE, row.kind());
            assertEquals(self ? "flat2d_meme:self" : "bio:flat_2d_morphology", row.keyId());
            assertTrue(row.title().contains("二维化 · 贴面"));
            assertTrue(row.detail().contains("二维纸片态"));
            assertFalse(row.severed());
            assertFalse(TraitOrder.attached(row));
            int mode = self ? MODE_SELF : MODE_ENTITY;
            assertEquals(INFECTION.bit() | TRAIT.bit(), classify(row, mode));
            var directory = new ConceptDirectory(rows);
            assertTrue(directory.matches(row, "形态"));
            assertTrue(directory.matches(row, "物理"));
            rows.add(0, new TraitEntry(KIND_HUD_TRAIT, 0, "hud:air", "", "", false));
            TraitOrder.sort(mode, rows, null);
            assertSame(row, rows.get(0));
        }
    }

    @Test
    void threeDimensionalBodiesAndStoredPapersHaveNoLiveThread() {
        var cap = new Flat2dCapabilityImpl();
        var rows = new ArrayList<TraitEntry>();
        MemeInfections.appendFlatBody(rows, null, false);
        MemeInfections.appendFlatBody(rows, cap, true);
        cap.set2d(true);
        cap.resetTo3d();
        MemeInfections.appendFlatBody(rows, cap, false);
        assertTrue(rows.isEmpty());
        for (var row : List.of(
                new TraitEntry(KIND_SELF_BORROWED, 0, "bio:bio:flat_2d_morphology", "", "", false),
                new TraitEntry(KIND_ITEM_SPECIAL, 0, "bio:flat_2d_morphology", "", "", false),
                new TraitEntry(KIND_BIO_PASSIVE, 0, "flat2d_meme:self", "", "", false))) {
            assertFalse(infection(row));
        }
    }

    @Test
    void shapeComesFromTheBodyEvenWhenStandingUp() {
        var cap = new Flat2dCapabilityImpl();
        cap.set2d(true);
        cap.setFreeRoam(true);
        for (int shape = 0; shape <= 2; shape++) {
            cap.setOrigami(shape);
            var rows = new ArrayList<TraitEntry>();
            MemeInfections.appendFlatBody(rows, cap, true);
            assertTrue(rows.get(0).title().endsWith(List.of("自由行动", "纸船", "纸飞机").get(shape)));
        }
    }
}

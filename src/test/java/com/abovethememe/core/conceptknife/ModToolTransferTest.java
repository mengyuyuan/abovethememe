package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static org.junit.jupiter.api.Assertions.*;

class ModToolTransferTest {
    private static CompoundTag paper() {
        var paper = new CompoundTag();
        paper.putString(TAG_PAPER_KIND, KIND_ITEM_SPECIAL);
        paper.putString(TAG_SOURCE_ITEM_ID, "sample:wand");
        paper.putString(TAG_KEY_ID, "item_power:sample:wand");
        var stamp = new CompoundTag();
        stamp.putString("kind", KIND_ITEM_SPECIAL);
        stamp.putString("id", "item_power:sample:wand");
        stamp.putString("item", "sample:wand");
        stamp.putLong("cut", 2345L);
        stamp.putString("other", "not part of a cut");
        paper.put(CutOrigin.ROOT, stamp);
        return paper;
    }

    private static CompoundTag transit(CompoundTag paper) {
        var copy = paper.copy();
        copy.remove(CutOrigin.ROOT);
        ActionCustody.copyOrigin(paper, copy);
        return copy;
    }

    @Test void exactCutSurvivesSeveralHostsWithoutCopyingExtraFields() {
        var clean = transit(transit(paper()));
        var mark = CutOrigin.read(clean);
        assertNotNull(mark);
        assertEquals(2345L, mark.getLong("cut"));
        assertFalse(mark.contains("other"));
        assertEquals("sample:wand", mark.getString("item"));
    }

    @Test void editingTheSkillOrDonorDoesNotMintAValidOrigin() {
        var changed = paper();
        changed.putString(TAG_KEY_ID, "item_power:sample:other");
        assertNull(CutOrigin.read(transit(changed)));
        changed = paper();
        changed.putString(TAG_SOURCE_ITEM_ID, "sample:other");
        assertNull(CutOrigin.read(transit(changed)));
        changed = paper();
        changed.putInt(TAG_TRAIT_BIT, 2);
        assertNull(CutOrigin.read(transit(changed)));
    }

    @Test void replayKeepsOnlyRelativeSpellTimes() {
        for (String time : new String[]{"Warmup", "WAIT_TIME", "Delay", "WarmUpDelayTicks", "lifetime"})
            assertTrue(HitSpawns.timing(time), time);
        for (String time : new String[]{"WorldTime", "LastCast", "Age", "Owner", "caster_uuid", "command", "DelayAt"})
            assertFalse(HitSpawns.timing(time), time);
    }
}

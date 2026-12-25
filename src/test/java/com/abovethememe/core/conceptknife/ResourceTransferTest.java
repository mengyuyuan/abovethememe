package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ResourceTransferTest {
    @Test void splitsAWithdrawalAndRequiresExactCounterChanges() {
        var amount = new AtomicInteger(384001);
        assertTrue(TransferBatches.possible(amount.get(),2000));
        assertTrue(new TransferBatches().drain(amount.get(),amount::get,n -> {
            int take = Math.min(n,2000);
            amount.addAndGet(-take);
            return take;
        }));
        assertEquals(0,amount.get());
        assertFalse(new TransferBatches().drain(20,() -> 20,n -> 1));
        assertFalse(new TransferBatches().drain(20,() -> 0,n -> 21));
        assertFalse(new TransferBatches().drain(20,() -> 0,n -> 0));
        assertFalse(TransferBatches.possible(Integer.MAX_VALUE,1));
        assertTrue(TransferBatches.possible(Integer.MAX_VALUE,Integer.MAX_VALUE));
        assertFalse(TransferBatches.possible(1000,0));
    }

    @Test void aLazyCellNeedsAPersistedLocalBalanceAndAMatchingRestore() {
        var full = new CompoundTag();
        full.putLong("energy_stored_local",96000);
        var empty = new CompoundTag();
        empty.putLong("energy_stored_local",0);
        empty.putLong("energy_capacity_local",96000);
        assertTrue(TransferBatches.localCharge(full,full.copy(),96000));
        assertFalse(TransferBatches.localCharge(full,full.copy(),95999));
        assertFalse(TransferBatches.localCharge(full,empty,96000));
        assertTrue(TransferBatches.balancesMatch(full, () -> empty,true));
        assertFalse(TransferBatches.balancesMatch(full, () -> empty,false));
        assertFalse(TransferBatches.balancesMatch(full, () -> full.copy(),true));
    }

    @Test void infiniteFlatModifiersUseTheFullFiniteRangeOnly() {
        var attr = new RangedAttribute("fixture.test",1,-10,40);
        assertEquals(50,AttributeAmounts.transferable(attr,0,Double.POSITIVE_INFINITY));
        assertEquals(-50,AttributeAmounts.transferable(attr,0,Double.NEGATIVE_INFINITY));
        assertTrue(Double.isNaN(AttributeAmounts.transferable(attr,2,Double.POSITIVE_INFINITY)));
        assertTrue(Double.isNaN(AttributeAmounts.transferable(attr,0,Double.NaN)));
        assertTrue(Double.isNaN(AttributeAmounts.transferable(null,0,Double.POSITIVE_INFINITY)));
        assertEquals(.25,AttributeAmounts.transferable(attr,2,.25));
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

/** A per-cut budget for ports with a transfer limit. A provider may stall, lie about
 * progress, or share a per-tick limit. Its caller still owns the rollback snapshot. */
final class TransferBatches {
    private static final int MAX_EXTRA_CALLS = 4095;
    private int remainingCalls = MAX_EXTRA_CALLS;

    static boolean possible(int total, int first) {
        return first > 0 && first <= total && (long) first * (MAX_EXTRA_CALLS + 1) >= total;
    }

    // Some cells initialise capacity on their first world tick. A detached trial
    // then exposes zero through the port while still serialising the local charge.
    // Never tick a trial, infer charge from capacity, or prime a real network.
    static boolean localCharge(CompoundTag before, CompoundTag roundTrip, int amount) {
        if (amount <= 0) return false;
        for (String key : before.getAllKeys()) {
            if (balance(before,key) == amount && balance(roundTrip,key) == amount) return true;
        }
        return false;
    }

    static boolean balancesMatch(CompoundTag source, java.util.function.Supplier<CompoundTag> encode, boolean empty) {
        CompoundTag after = null;
        for (String key : source.getAllKeys()) {
            long n = balance(source,key);
            if (n <= 0) continue;
            if (after == null) after = encode.get();
            if (balance(after,key) != (empty ? 0 : n)) return false;
        }
        return true;
    }

    private static long balance(CompoundTag data, String key) {
        if (!data.contains(key,Tag.TAG_LONG) && !data.contains(key,Tag.TAG_INT)) return 0;
        String name = key.toLowerCase(java.util.Locale.ROOT);
        return name.equals("storedenergy") || name.equals("energystored") || name.equals("stored_energy")
                || name.equals("energy_stored") || name.startsWith("energy_stored_") ? data.getLong(key) : 0;
    }

    boolean drain(int total, IntSupplier stored, IntUnaryOperator extract) {
        int left = total;
        while (left > 0) {
            int taken = extract.applyAsInt(left);
            if (taken <= 0 || taken > left || stored.getAsInt() != left - taken) return false;
            left -= taken;
            if (left > 0 && --remainingCalls < 0) return false;
        }
        return left == 0;
    }
}

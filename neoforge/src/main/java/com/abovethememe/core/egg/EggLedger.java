package com.abovethememe.core.egg;

import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** Exactly two independent, rotating bearer tokens per save. Copying a stack cannot fork a live link. */
public final class EggLedger extends SavedData {
    private static final String ID = "abovethememe_quantum_eggs";
    static final String SEAL = "abovethememe:shell";
    final CompoundTag[] seats = {new CompoundTag(), new CompoundTag()};
    final EggBond.Session session = new EggBond.Session();

    public static EggLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(EggLedger::new, (tag, provider) -> EggLedger.load(tag)), ID);
    }

    public static EggLedger load(CompoundTag tag) {
        var ledger = new EggLedger();
        for (int i = 0; i < 2; i++) ledger.seats[i] = tag.getCompound("shell" + i).copy();
        return ledger;
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        for (int i = 0; i < 2; i++) tag.put("shell" + i, seats[i].copy());
        return tag;
    }

    static CompoundTag pack(ItemStack stack) {
        return com.abovethememe.port.StackData.serializeNBT(stack);
    }

    static ItemStack unpack(CompoundTag stored) {
        return com.abovethememe.port.StackData.load(stored);
    }

    static CompoundTag meta(ItemStack stack, boolean create) {
        return create ? com.abovethememe.port.StackData.getOrCreateTag(stack) : com.abovethememe.port.StackData.getTag(stack);
    }

    int free(ItemStack shell) {
        if (shell.getCount() != 1 || !shell.is(ModItems.QUANTUM_EGG.get())) return -1;
        CompoundTag tag = meta(shell, false);
        if (tag!=null && tag.getBoolean("abovethememe:egg_imprint")) return -1;
        for (int i = 0; i < 2; i++) {
            var seat = seats[i];
            if (seat.hasUUID("host") || seat.hasUUID(EggBond.CASE)) continue;
            if (tag != null && tag.hasUUID(SEAL)) {
                if (seat.hasUUID("seal") && seat.getUUID("seal").equals(tag.getUUID(SEAL))) return i;
            } else if (!seat.hasUUID("seal")) return i;
        }
        return -1;
    }

    ItemStack issue(int i, ItemStack original) {
        var stack = original.is(ModItems.QUANTUM_EGG.get()) ? original.copyWithCount(1)
                : new ItemStack(ModItems.QUANTUM_EGG.get());
        var id = UUID.randomUUID();
        seats[i] = new CompoundTag();
        seats[i].putUUID("seal", id);
        meta(stack, true).putUUID(SEAL, id);
        setDirty();
        return stack;
    }

    int index(UUID owner) {
        for (int i = 0; i < 2; i++)
            if (seats[i].hasUUID("host") && owner.equals(seats[i].getUUID("host"))) return i;
        return -1;
    }

    public boolean locked() {
        return seats[0].getBoolean("bound") && seats[1].getBoolean("bound");
    }

    public boolean occupied(UUID id) { return index(id) >= 0; }
}

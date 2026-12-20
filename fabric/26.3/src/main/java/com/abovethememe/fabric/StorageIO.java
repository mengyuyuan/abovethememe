package com.abovethememe.fabric;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** ValueInput/Output bridge for mod-owned NBT and interactive entity snapshots.
 * Only access the two mod keys during ordinary vanilla entity and chunk saves. */
public final class StorageIO {
    private StorageIO() {}
    private static final MapCodec<CompoundTag> FIELDS = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);
    private static final String[] KEYS = {Memory.DATA, Memory.TRAITS, "ForgeData", "ForgeCaps",
                                          "NeoForgeData", "neoforge:attachments"};

    public static CompoundTag fields(ValueInput in) {
        return in.read(FIELDS).orElseGet(CompoundTag::new);
    }

    public static void fields(ValueOutput out, CompoundTag values) {
        if (!values.isEmpty()) out.store(FIELDS, values);
    }

    public static Memory readMemory(ValueInput in) {
        CompoundTag root = null;
        for (String key : KEYS) {
            var data = in.read(key, CompoundTag.CODEC);
            if (data.isPresent()) {
                if (root == null) root = new CompoundTag();
                root.put(key, data.get());
            }
        }
        return root == null ? null : Memory.load(root);
    }

    public static void writeMemory(ValueOutput out, Memory memory) {
        if (memory == null) return;
        CompoundTag data = new CompoundTag();
        memory.save(data);
        fields(out, data);
    }

    public static ValueInput input(CompoundTag raw, HolderLookup.Provider registries) {
        return TagValueInput.create(ProblemReporter.DISCARDING, registries, raw);
    }

    public static void load(Entity entity, CompoundTag raw) {
        entity.load(input(raw, entity.registryAccess()));
    }

    public static CompoundTag save(Entity entity, CompoundTag target) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(out);
        return target.merge(out.buildResult());
    }

    public static boolean saveWithId(Entity entity, CompoundTag target, boolean passenger) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        if (!(passenger ? entity.saveAsPassenger(out) : entity.save(out))) return false;
        target.merge(out.buildResult());
        return true;
    }
}

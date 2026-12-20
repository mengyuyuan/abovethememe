package com.abovethememe.core.conceptknife;

import com.abovethememe.port.StackData;
import com.abovethememe.port.Port;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.component.Tool;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** The paper carries only deviations from the item prototype. Use the mod's
 * persistent component codecs so mutable modes and spell/configuration data
 * survive a virtual hand, another use and a transfer back to the donor. */
final class PowerComponents {
    private static final String RATING="above$sourceTool";
    private static final String WEAR="above$sourceDamage";

    static final String EXTRA="above$sourceComponents";

    private static boolean external(DataComponentType<?> type) {
        var id=BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
        return id!=null && type.codec()!=null && !id.getNamespace().equals("minecraft")
                && !id.getNamespace().equals("abovethememe");
    }

    private static void capture(ItemStack source,CompoundTag state) {
        state.remove(EXTRA);
        var changes=source.getComponentsPatch();
        if (changes.isEmpty()) return;
        var extra=changes.forget(type -> !external(type));
        if (extra.isEmpty()) return;
        try {
            var ops=Port.registries().createSerializationContext(NbtOps.INSTANCE);
            var encoded=DataComponentPatch.CODEC.encodeStart(ops,extra).result().orElse(null);
            if (!(encoded instanceof CompoundTag data)) return;
            // Keep unrelated bindings or containers on the original. A non-portable
            // attachment must not prevent a separate, portable mode from travelling.
            for (String name:java.util.Set.copyOf(data.getAllKeys())) {
                var test=new CompoundTag();
                test.put(name,data.get(name));
                if (!ItemPowerActivation.portable(test)) data.remove(name);
            }
            if (!data.isEmpty()) state.put(EXTRA,data);
        } catch (RuntimeException | LinkageError unavailable) {
            // A missing optional codec must not break unrelated inventory callbacks.
        }
    }

    private static DataComponentPatch read(CompoundTag state) {
        if (!state.contains(EXTRA)) return DataComponentPatch.EMPTY;
        if (!state.contains(EXTRA,Tag.TAG_COMPOUND) || !ItemPowerActivation.portable(state.getCompound(EXTRA)))
            return null;
        try {
            var ops=Port.registries().createSerializationContext(NbtOps.INSTANCE);
            return DataComponentPatch.CODEC.parse(ops,state.get(EXTRA)).result()
                    .map(patch -> patch.forget(type -> !external(type))).orElse(null);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    static CompoundTag snapshot(ItemStack source) {
        var custom=StackData.getTag(source);
        CompoundTag state=custom==null ? new CompoundTag() : custom.copy();
        state.remove(WEAR);
        state.remove(RATING);
        capture(source,state);
        var tool=source.get(DataComponents.TOOL);
        // Registry defaults are reconstructed from the id. Only per-stack changes travel.
        if (!java.util.Objects.equals(tool,source.getItem().components().get(DataComponents.TOOL))) {
            if (tool==null) state.putBoolean(RATING,false);
            else state.put(RATING,Tool.CODEC.encodeStart(Port.registries().createSerializationContext(NbtOps.INSTANCE),tool).getOrThrow());
        }
        if (source.has(DataComponents.DAMAGE) && source.getDamageValue()>0)
            state.putInt(WEAR,source.getDamageValue());
        return state.isEmpty() ? null : state;
    }

    static boolean restore(ItemStack proxy,CompoundTag input) {
        var patch=read(input);
        if (patch==null) return false;
        var state=input.copy();
        if (!patch.isEmpty()) proxy.applyComponents(patch);
        state.remove(EXTRA);
        if (state.contains(RATING,Tag.TAG_COMPOUND)) {
            Tool.CODEC.parse(Port.registries().createSerializationContext(NbtOps.INSTANCE),state.get(RATING))
                    .result().ifPresent(tool->proxy.set(DataComponents.TOOL,tool));
        } else if (state.contains(RATING,Tag.TAG_BYTE)) proxy.remove(DataComponents.TOOL);
        state.remove(RATING);
        if (proxy.has(DataComponents.DAMAGE)) {
            // Pre-port Forge papers used the vanilla Damage field.
            String field=state.contains(WEAR,Tag.TAG_INT) ? WEAR : "Damage";
            if (state.contains(field,Tag.TAG_INT)) {
                proxy.setDamageValue(state.getInt(field));
                state.remove(field);
            }
        }
        state.remove(WEAR);
        StackData.setTag(proxy,state);
        return true;
    }

    // A consumed or cleared component vanishes from the patch. Only reset keys
    // that this particular cut carried, never other changes made to the donor.
    static boolean rejoin(ItemStack item,CompoundTag initial,CompoundTag state) {
        var patch=read(state);
        if (patch==null) return false;
        for (String name:initial.getAllKeys()) {
            var id=ResourceLocation.tryParse(name.startsWith("!") ? name.substring(1) : name);
            if (id==null) continue;
            var type=BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(id).orElse(null);
            if (type!=null && external(type)) reset(item,type);
        }
        if (!patch.isEmpty()) item.applyComponents(patch);
        if (item.has(DataComponents.DAMAGE) && state.contains(WEAR,Tag.TAG_INT))
            item.setDamageValue(Math.max(item.getDamageValue(),state.getInt(WEAR)));
        return true;
    }

    private static <T> void reset(ItemStack item,DataComponentType<T> type) {
        var original=item.getItem().components().get(type);
        if (original==null) item.remove(type);
        else item.set(type,original);
    }

    private PowerComponents() {}
}

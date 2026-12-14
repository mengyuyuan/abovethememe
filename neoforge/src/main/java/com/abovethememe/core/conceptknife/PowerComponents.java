package com.abovethememe.core.conceptknife;

import com.abovethememe.port.StackData;
import com.abovethememe.port.Port;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.component.Tool;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** In 1.21, damage is a component outside CUSTOM_DATA. Carry it inside the
 * existing bounded source payload only while the real item is off the stack. */
final class PowerComponents {
    private static final String RATING="above$sourceTool";
    private static final String WEAR="above$sourceDamage";

    static CompoundTag snapshot(ItemStack source) {
        var custom=StackData.getTag(source);
        CompoundTag state=custom==null ? new CompoundTag() : custom.copy();
        state.remove(WEAR);
        state.remove(RATING);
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

    static void restore(ItemStack proxy,CompoundTag input) {
        var state=input.copy();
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
    }

    private PowerComponents() {}
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.port.StackData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** In 1.21, damage is a component outside CUSTOM_DATA. Carry it inside the
 * existing bounded source payload only while the real item is off the stack. */
final class PowerComponents {
    private static final String WEAR="above$sourceDamage";

    static CompoundTag snapshot(ItemStack source) {
        var custom=StackData.getTag(source);
        CompoundTag state=custom==null ? new CompoundTag() : custom.copy();
        state.remove(WEAR);
        if (source.has(DataComponents.DAMAGE) && source.getDamageValue()>0)
            state.putInt(WEAR,source.getDamageValue());
        return state.isEmpty() ? null : state;
    }

    static void restore(ItemStack proxy,CompoundTag input) {
        var state=input.copy();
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

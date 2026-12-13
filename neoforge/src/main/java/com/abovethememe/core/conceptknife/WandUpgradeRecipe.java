package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.core.NonNullList;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Construction Wand decides eligibility and writes its own upgrade data against a detached input view. */
public final class WandUpgradeRecipe {
    private WandUpgradeRecipe() {}

    public static CraftingInput project(CraftingInput grid) {
        int size = grid.size();
        int carrierSlot = -1;
        ItemStack core = ItemStack.EMPTY;
        for (int slot = 0; slot < size; ++slot) {
            var host = grid.getItem(slot);
            if (!StackData.hasTag(host) || (!UpgradePart.has(host) && !UpgradePart.cut(host))) continue;
            var part = UpgradePart.effective(host);
            if (!UpgradePart.wand(part)) {
                // A wand carrying an unrelated component must remain a wand.
                if (!UpgradePart.cut(host) || !UpgradePart.wand(host)) continue;
                // Hiding just the severed core could let an extra input be consumed.
                return view(grid, -1, ItemStack.EMPTY);
            }
            if (host.getCount() != 1 || carrierSlot >= 0) return view(grid, -1, ItemStack.EMPTY);
            carrierSlot = slot;
            core = part;
        }
        return carrierSlot < 0 ? grid : view(grid, carrierSlot, core);
    }

    private static CraftingInput view(CraftingInput grid, int carrierSlot, ItemStack core) {
        var inputs = new ItemStack[grid.size()];
        for (int i = 0; i < inputs.length; ++i) {
            inputs[i] = carrierSlot < 0 ? ItemStack.EMPTY : (i == carrierSlot ? core : grid.getItem(i)).copy();
        }
        return CraftingInput.of(grid.width(), grid.height(), List.of(inputs));
    }

    public static void returnCarriers(CraftingInput grid, CraftingInput view, NonNullList<ItemStack> remaining) {
        if (view == grid || view.isEmpty()) return;
        int slot = -1;
        for (int i=0;i<grid.size();i++) if (UpgradePart.has(grid.getItem(i))) { slot=i;break; }
        if (slot<0 || slot>=remaining.size()) return;
        var carrier = UpgradePart.remainder(grid.getItem(slot));
        if (!carrier.isEmpty()) remaining.set(slot, carrier);
    }

}

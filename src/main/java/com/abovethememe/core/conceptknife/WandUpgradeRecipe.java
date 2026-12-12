package com.abovethememe.core.conceptknife;

import net.minecraft.core.NonNullList;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Construction Wand decides eligibility and writes its own upgrade data against a detached input view. */
public final class WandUpgradeRecipe {
    private WandUpgradeRecipe() {}

    public static CraftingContainer project(CraftingContainer grid) {
        if (grid instanceof Projected) return grid;
        int size = grid.getContainerSize();
        int carrierSlot = -1;
        ItemStack core = ItemStack.EMPTY;
        for (int slot = 0; slot < size; ++slot) {
            var host = grid.getItem(slot);
            if (!host.hasTag() || (!UpgradePart.has(host) && !UpgradePart.cut(host))) continue;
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

    private static CraftingContainer view(CraftingContainer grid, int carrierSlot, ItemStack core) {
        var inputs = new ItemStack[grid.getContainerSize()];
        for (int i = 0; i < inputs.length; ++i) {
            inputs[i] = carrierSlot < 0 ? ItemStack.EMPTY : (i == carrierSlot ? core : grid.getItem(i)).copy();
        }
        return new Projected(grid, carrierSlot, inputs);
    }

    public static void returnCarriers(CraftingContainer grid, CraftingContainer view, NonNullList<ItemStack> remaining) {
        if (!(view instanceof Projected projected) || projected.carrierSlot < 0) return;
        int slot = projected.carrierSlot;
        var carrier = UpgradePart.remainder(grid.getItem(slot));
        if (!carrier.isEmpty()) remaining.set(slot, carrier);
    }

    private static final class Projected extends SimpleContainer implements CraftingContainer {
        private final int width, height, carrierSlot;
        private final List<ItemStack> items;

        Projected(CraftingContainer grid, int carrierSlot, ItemStack[] inputs) {
            super(inputs);
            width = grid.getWidth();
            height = grid.getHeight();
            this.carrierSlot = carrierSlot;
            items = List.of(inputs);
        }

        @Override public int getWidth() { return width; }
        @Override public int getHeight() { return height; }
        @Override public List<ItemStack> getItems() { return items; }
    }
}

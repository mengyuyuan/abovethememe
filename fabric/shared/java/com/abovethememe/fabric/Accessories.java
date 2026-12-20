package com.abovethememe.fabric;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Read real Trinkets slots without requiring Trinkets, Cardinal Components or Curios. */
public final class Accessories {
    private static final String API="dev.emi.trinkets.api.";
    private record Access(Method component,Method stacks) {
        static Access load() {
            try {
                return new Access(Class.forName(API+"TrinketsApi").getMethod("getTrinketComponent",LivingEntity.class),
                    Class.forName(API+"TrinketComponent").getMethod("getAllEquipped"));
            } catch (ReflectiveOperationException | LinkageError absent) { return null; }
        }
    }
    private static final Access ACCESS=Access.load();
    public static IItemHandler equipped(LivingEntity wearer) {
        if (wearer==null || ACCESS==null) return null;
        try {
            var opt=(Optional<?>)ACCESS.component.invoke(null,wearer);
            if (opt.isEmpty()) return null;
            var list=new ArrayList<ItemStack>();
            for (Object pair:(List<?>)ACCESS.stacks.invoke(opt.get())) {
                if (pair instanceof com.mojang.datafixers.util.Pair<?,?> p && p.getSecond() instanceof ItemStack stack)
                    list.add(stack);
            }
            return list.isEmpty()?null:new View(list);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException unavailable) { return null; }
    }
    private record View(List<ItemStack> stacks) implements IItemHandler {
        public int getSlots() { return stacks.size(); }
        public ItemStack getStackInSlot(int slot) { return stacks.get(slot); }
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
        public ItemStack extractItem(int slot, int n, boolean simulate) { return ItemStack.EMPTY; }
    }
    private Accessories() {}
}

package com.abovethememe.fabric.client;

import net.minecraft.world.item.ItemStack;

/** Only wraps actual item tooltips. A recipe book or chat tooltip must not borrow a hovered item. */
public final class TooltipContext {
    private static final ThreadLocal<ItemStack> ITEM=new ThreadLocal<>();
    public static void show(ItemStack stack,Runnable render) {
        var previous=ITEM.get();
        ITEM.set(stack);
        try { render.run(); }
        finally {
            if(previous==null) ITEM.remove();
            else ITEM.set(previous);
        }
    }
    public static ItemStack current() {
        var item=ITEM.get();
        return item==null?ItemStack.EMPTY:item;
    }
    private TooltipContext() {}
}

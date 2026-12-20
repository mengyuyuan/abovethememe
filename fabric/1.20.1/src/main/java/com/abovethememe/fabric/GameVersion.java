package com.abovethememe.fabric;

public final class GameVersion {
    public static final boolean MODERN=false;
    public static final String DRAG_CALLBACK="method_1602";
    private GameVersion() {}
    public static int duration(net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.LivingEntity user) {
        return stack.getUseDuration();
    }
}

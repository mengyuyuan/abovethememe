package com.abovethememe.fabric;

import net.minecraft.resources.ResourceLocation;

public enum VanillaGuiOverlay {
    VIGNETTE, CROSSHAIR, HOTBAR, FOOD_LEVEL, EXPERIENCE_BAR, AIR_LEVEL, RECORD_OVERLAY, CHAT_PANEL, PLAYER_LIST;
    private final ResourceLocation id=ResourceLocation.tryBuild("minecraft",name().toLowerCase(java.util.Locale.ROOT));
    public ResourceLocation id() { return id; }
}

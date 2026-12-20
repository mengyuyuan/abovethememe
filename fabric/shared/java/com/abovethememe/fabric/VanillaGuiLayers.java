package com.abovethememe.fabric;

import net.minecraft.resources.ResourceLocation;
import static com.abovethememe.fabric.VanillaGuiOverlay.*;

public final class VanillaGuiLayers {
    private VanillaGuiLayers() {}
    public static final ResourceLocation AIR_LEVEL=VanillaGuiOverlay.AIR_LEVEL.id(),
            CAMERA_OVERLAYS=VIGNETTE.id(), CHAT=CHAT_PANEL.id(), CROSSHAIR=VanillaGuiOverlay.CROSSHAIR.id(),
            EXPERIENCE_BAR=VanillaGuiOverlay.EXPERIENCE_BAR.id(), FOOD_LEVEL=VanillaGuiOverlay.FOOD_LEVEL.id(),
            HOTBAR=VanillaGuiOverlay.HOTBAR.id(), OVERLAY_MESSAGE=RECORD_OVERLAY.id(), TAB_LIST=PLAYER_LIST.id();
}

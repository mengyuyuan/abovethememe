package com.abovethememe.fabric.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.VanillaGuiOverlay;
import net.minecraft.client.gui.GuiGraphics;

public final class Hud {
    private Hud() {}
    public static boolean hidden(GuiGraphics gui,VanillaGuiOverlay layer) {
        return Platform.EVENT_BUS.post(new ClientEvents.RenderGuiOverlayEvent.Pre(gui,ClientVersion.frameTime(),layer));
    }
    public static void done(GuiGraphics gui,VanillaGuiOverlay layer) {
        Platform.EVENT_BUS.post(new ClientEvents.RenderGuiOverlayEvent.Post(gui,ClientVersion.frameTime(),layer));
    }
}

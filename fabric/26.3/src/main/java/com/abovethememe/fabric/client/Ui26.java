package com.abovethememe.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/** Converts SDL mouse IDs at the event boundary. Shared screens use 0/1/2 for left/right/middle. */
public final class Ui26 {
    private Ui26() {}
    public static int button(int raw) {
        return switch (raw) {
            case InputConstants.MOUSE_BUTTON_LEFT -> 0;
            case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> 2;
            default -> raw - 1;
        };
    }

    public static boolean pressed(int button) {
        var mouse=Minecraft.getInstance().mouseHandler;
        return switch(button) {
            case InputConstants.MOUSE_BUTTON_LEFT -> mouse.isLeftPressed();
            case InputConstants.MOUSE_BUTTON_RIGHT -> mouse.isRightPressed();
            case InputConstants.MOUSE_BUTTON_MIDDLE -> mouse.isMiddlePressed();
            default -> (org.lwjgl.sdl.SDLMouse.SDL_GetMouseState((java.nio.FloatBuffer)null,(java.nio.FloatBuffer)null) & (1<<(button-1)))!=0;
        };
    }
    public static int ink(int color) {
        return (color & 0xfc000000)==0 ? color | 0xff000000 : color;
    }

    public static java.util.function.Function<net.minecraft.resources.Identifier,
            net.minecraft.client.renderer.texture.TextureAtlasSprite> sprites(net.minecraft.resources.Identifier texture) {
        var mc=Minecraft.getInstance();
        if (mc.getTextureManager().getTexture(texture) instanceof net.minecraft.client.renderer.texture.TextureAtlas atlas)
            return atlas::getSprite;
        return mc.getAtlasManager().getAtlasOrThrow(texture)::getSprite;
    }
}

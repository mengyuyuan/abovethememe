package com.abovethememe.fabric.client;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;

public final class Controls {
    private Controls() {}
    /** Update both vectors used by movement and the button record that gets sent to the server. */
    public static void stop(ClientInput input,boolean keepShift) {
        var keys=input.keyPresses;
        input.moveVector=Vec2.ZERO;
        input.keyPresses=new Input(false,false,false,false,false,keepShift&&keys.shift(),keys.sprint());
    }
    public static void noJump(ClientInput input,float scale) {
        var k=input.keyPresses;
        input.moveVector=input.getMoveVector().scale(scale);
        input.keyPresses=new Input(k.forward(),k.backward(),k.left(),k.right(),false,k.shift(),k.sprint());
    }
    public static void holdForward(ClientInput input) {
        var k=input.keyPresses;
        input.moveVector=new Vec2(input.getMoveVector().x,0);
        input.keyPresses=new Input(false,k.backward(),k.left(),k.right(),k.jump(),k.shift(),k.sprint());
    }
    public static long hwnd(long window) {
        if (window==0) return 0;
        return SDLProperties.SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(window),
                SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER,0L);
    }
}

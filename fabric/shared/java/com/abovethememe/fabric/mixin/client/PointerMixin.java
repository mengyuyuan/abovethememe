package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

@Mixin(MouseHandler.class)
abstract class PointerMixin {
    @Inject(method="onPress",at=@At("HEAD"),cancellable=true)
    private void oob$press(long window,int button,int action,int mods,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new InputEvent.MouseButton.Pre(button,action))) ci.cancel();
    }

    @Inject(method="onScroll",at=@At("HEAD"),cancellable=true)
    private void oob$scroll(long window,double x,double y,CallbackInfo ci) {
        if(Minecraft.getInstance().screen==null && Platform.EVENT_BUS.post(new InputEvent.MouseScrollingEvent(y))) ci.cancel();
    }

    @WrapOperation(method=com.abovethememe.fabric.GameVersion.DRAG_CALLBACK,at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;mouseDragged(DDIDD)Z"))
    private boolean oob$drag(Screen screen,double x,double y,int button,double dx,double dy,Operation<Boolean> next) {
        return Platform.EVENT_BUS.post(new ScreenEvent.MouseDragged.Pre(screen,x,y,button)) || next.call(screen,x,y,button,dx,dy);
    }
}

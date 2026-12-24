package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoView;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;

@Mixin(MouseHandler.class)
abstract class PhotoInputMixin {
    @WrapOperation(method="turnPlayer",at=@At(value="INVOKE",target="Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void above$orbit(LocalPlayer player,double dx,double dy,Operation<Void> original) {
        if (!PhotoView.turn(dx,dy) && !com.abovethememe.client.dayun.SurfaceCursor.turn(player,dx,dy))
            original.call(player,dx,dy);
    }
    @Inject(method="onScroll",at=@At("HEAD"),cancellable=true)
    private void above$zoom(long window,double x,double y,CallbackInfo ci) {
        if (PhotoView.scroll(y)) ci.cancel();
    }
}

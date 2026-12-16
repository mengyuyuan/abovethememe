package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoView;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;

// Vanilla places the terrain render grid around the player, even with a detached camera.
@Mixin(LevelRenderer.class)
abstract class PhotoViewAreaMixin {
    @ModifyExpressionValue(method="setupRender",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/player/LocalPlayer;getX()D",ordinal=0))
    private double above$centerX(double player) {
        return PhotoView.detached()?Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().x:player;
    }
    @ModifyExpressionValue(method="setupRender",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/player/LocalPlayer;getY()D",ordinal=0))
    private double above$centerY(double player) {
        return PhotoView.detached()?Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y:player;
    }
    @ModifyExpressionValue(method="setupRender",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/player/LocalPlayer;getZ()D",ordinal=0))
    private double above$centerZ(double player) {
        return PhotoView.detached()?Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().z:player;
    }
}

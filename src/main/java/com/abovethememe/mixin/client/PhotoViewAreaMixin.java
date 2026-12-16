package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoView;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;

// Vanilla places the terrain render grid around the player, even with a detached camera.
// Sodium and Embeddium replace setupRender and use the camera directly. Their replacement
// has no LocalPlayer coordinates to change. Allow those invocations to be absent.
@Mixin(value=LevelRenderer.class,priority=1100)
abstract class PhotoViewAreaMixin {
    // Custom renderers need not extend LivingEntityRenderer or emit Forge living events.
    // Observe the world pass only, before optional shader passes change its buffers.
    @ModifyVariable(method="renderEntity",at=@At("HEAD"),argsOnly=true,ordinal=0,require=0)
    private net.minecraft.world.entity.Entity above$observed(net.minecraft.world.entity.Entity actor) {
        com.abovethememe.photo.FilmObserver.visible(actor);
        return actor;
    }

    @ModifyExpressionValue(method="setupRender",require=0,at=@At(value="INVOKE",
            target="Lnet/minecraft/client/player/LocalPlayer;getX()D",ordinal=0))
    private double above$centerX(double player) {
        return PhotoView.detached()?Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().x:player;
    }
    @ModifyExpressionValue(method="setupRender",require=0,at=@At(value="INVOKE",
            target="Lnet/minecraft/client/player/LocalPlayer;getY()D",ordinal=0))
    private double above$centerY(double player) {
        return PhotoView.detached()?Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y:player;
    }
    @ModifyExpressionValue(method="setupRender",require=0,at=@At(value="INVOKE",
            target="Lnet/minecraft/client/player/LocalPlayer;getZ()D",ordinal=0))
    private double above$centerZ(double player) {
        return PhotoView.detached()?Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().z:player;
    }
}

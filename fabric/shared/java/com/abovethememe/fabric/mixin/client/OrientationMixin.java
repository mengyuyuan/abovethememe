package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.Camera;

@Mixin(Camera.class)
abstract class OrientationMixin {
    @Shadow protected abstract void setRotation(float yaw,float pitch);

    @Inject(method="setup",at=@At("TAIL"))
    private void oob$tilt(CallbackInfo ci) {
        var view=(Camera)(Object)this;
        var angles=Platform.EVENT_BUS.fire(new ViewportEvent.ComputeCameraAngles(view.getYRot(),view.getXRot()));
        if(view.getYRot()!=angles.getYaw() || view.getXRot()!=angles.getPitch()) setRotation(angles.getYaw(),angles.getPitch());
        if(angles.getRoll()!=0) view.rotation().rotateZ(-(float)Math.toRadians(angles.getRoll()));
    }
}

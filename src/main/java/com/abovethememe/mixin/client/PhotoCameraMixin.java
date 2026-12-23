package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoView;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

@Mixin(Camera.class)
abstract class PhotoCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yaw,float pitch);
    @Shadow private boolean detached;

    @Inject(method="setup",at=@At("TAIL"))
    private void above$oldView(BlockGetter level,Entity entity,boolean third,boolean front,float partial,CallbackInfo ci) {
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
        if (entity!=Minecraft.getInstance().player || (Object)this!=camera) return;
        com.abovethememe.client.dayun.Flat2dView.beginFrame();
        if (!PhotoView.active()) {
            var ritual=third && entity.getVehicle() instanceof com.abovethememe.entity.DragonCarriage
                    ? com.abovethememe.client.longji.SpineLens.coach(entity,front,partial)
                    : com.abovethememe.client.longji.SpineLens.shot(entity,third,partial);
            if (ritual!=null) {
                detached=true;
                setPosition(ritual.point());
                setRotation(ritual.yaw(),ritual.pitch());
                return;
            }
            var walk=com.abovethememe.photo.PhotoCrossing.camera(entity,third,front,camera.getPosition(),
                    camera.getYRot(),camera.getXRot());
            if (walk!=null) {
                setPosition(walk.point());
                setRotation(walk.yaw(),walk.pitch());
            } else {
                var surface=com.abovethememe.client.dayun.Flat2dView.camera(entity,partial);
                if (surface!=null) {
                    detached=true;
                    setPosition(surface.point());
                    setRotation(surface.yaw(),surface.pitch());
                }
            }
            return;
        }
        var shot=PhotoView.camera();
        if (shot!=null) {
            // At the shutter the visitor can occupy the recorded player's exact head position.
            // Vanilla draws the camera entity whenever detached, even from inside its own face.
            detached=!entity.getBoundingBox().inflate(.32).contains(shot.point());
            setPosition(shot.point());
            setRotation(shot.yaw(),shot.pitch());
        }
    }
}

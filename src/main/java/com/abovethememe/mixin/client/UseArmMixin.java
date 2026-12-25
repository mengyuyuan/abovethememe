package com.abovethememe.mixin.client;

import com.abovethememe.client.render.UsePose;
import com.abovethememe.core.conceptknife.ItemLooks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(HumanoidModel.class)
public abstract class UseArmMixin {
    @WrapMethod(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V")
    private void above$arm(LivingEntity actor,float gait,float amount,float age,float yaw,float pitch,Operation<Void> next) {
        var kind=actor.isUsingItem() ? ItemLooks.pose(actor.getUseItem(),actor) : null;
        var model=(HumanoidModel<?>)(Object)this;
        if (kind==null) {
            next.call(actor,gait,amount,age,yaw,pitch);
            if (age>0 && actor instanceof net.minecraft.world.entity.player.Player player)
                com.abovethememe.photo.FingerLayer.arm(model,player,age-actor.tickCount);
            if (actor instanceof net.minecraft.world.entity.player.Player holder &&
                    holder.getMainHandItem().getItem() instanceof com.abovethememe.photo.PhotoPaper)
                com.abovethememe.photo.PhotoPane.hold(model,holder,age-actor.tickCount);
            if (actor.getUseItem().getItem() instanceof com.abovethememe.photo.CameraItem)
                com.abovethememe.photo.Shutter.aim(model,actor,age-actor.tickCount);
            if (actor instanceof net.minecraft.world.entity.player.Player wielder)
                com.abovethememe.client.gui.PaperPalm.hold(model,wielder,age-wielder.tickCount);
            return;
        }
        var left=model.leftArmPose;
        var right=model.rightArmPose;
        try {
            if (UsePose.right(actor)) model.rightArmPose=UsePose.arm(kind);
            else model.leftArmPose=UsePose.arm(kind);
            next.call(actor,gait,amount,age,yaw,pitch);
            UsePose.finish(model,actor,kind,age-actor.tickCount);
        } finally {
            model.leftArmPose=left;
            model.rightArmPose=right;
        }
    }
}

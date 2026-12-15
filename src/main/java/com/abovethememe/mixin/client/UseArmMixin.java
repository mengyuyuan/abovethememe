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
        if (kind==null) { next.call(actor,gait,amount,age,yaw,pitch); return; }
        var model=(HumanoidModel<?>)(Object)this;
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

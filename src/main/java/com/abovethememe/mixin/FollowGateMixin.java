package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.FollowRules;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WrappedGoal.class)
public abstract class FollowGateMixin {
    @Inject(method={"canUse","canContinueToUse"},at=@At("HEAD"),cancellable=true)
    private void above$sense(CallbackInfoReturnable<Boolean> cir) {
        if (FollowRules.blind(((WrappedGoal)(Object)this).getGoal())) cir.setReturnValue(false);
    }

    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void above$walk(CallbackInfo ci) {
        if (FollowRules.lookOnly(((WrappedGoal)(Object)this).getGoal())) ci.cancel();
    }
}

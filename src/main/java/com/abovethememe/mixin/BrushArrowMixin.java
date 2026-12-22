package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.SuspendedInk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
abstract class BrushArrowMixin implements SuspendedInk.Arrow {
    @Shadow protected boolean inGround;
    @Override public boolean above$embedded() { return inGround; }
    @Inject(method="playerTouch",at=@At("HEAD"),cancellable=true)
    private void above$noPickupWhileWriting(Player player,CallbackInfo ci) {
        if (SuspendedInk.held((AbstractArrow)(Object)this)) ci.cancel();
    }
}

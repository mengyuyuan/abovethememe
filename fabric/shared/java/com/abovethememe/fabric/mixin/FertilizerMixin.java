package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResult;

@Mixin(BoneMealItem.class)
abstract class FertilizerMixin {
    @Inject(method="useOn",at=@At("HEAD"),cancellable=true)
    private void oob$apply(UseOnContext use,CallbackInfoReturnable<InteractionResult> cir) {
        if(use.getPlayer()==null) return;
        var event=Platform.EVENT_BUS.fire(new BonemealEvent(use.getPlayer(),use.getClickedPos()));
        if(event.isCanceled() || event.getResult()==com.abovethememe.fabric.Bus.Event.Result.DENY) cir.setReturnValue(InteractionResult.FAIL);
    }
}

package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.Holder;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

@Mixin(ServerLevel.class)
abstract class GameSignalMixin {
    @Inject(method="gameEvent",at=@At("HEAD"),cancellable=true)
    private void oob$signal(Holder<GameEvent> kind,Vec3 pos,GameEvent.Context context,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new VanillaGameEvent((ServerLevel)(Object)this,kind,pos,context.sourceEntity()))) ci.cancel();
    }
}

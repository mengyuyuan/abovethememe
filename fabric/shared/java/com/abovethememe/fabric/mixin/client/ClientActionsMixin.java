package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Events.PlayerInteractEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;

@Mixin(Minecraft.class)
abstract class ClientActionsMixin {
    @Shadow public Screen screen;

    @Inject(method="setScreen",at=@At("HEAD"),cancellable=true)
    private void oob$change(Screen next,CallbackInfo ci) {
        if(screen==next) return;
        if(next!=null && Platform.EVENT_BUS.post(new ScreenEvent.Opening(next))) {
            ci.cancel();
            return;
        }
        if(screen!=null) Platform.EVENT_BUS.post(new ScreenEvent.Closing(screen));
    }

    @Inject(method="startAttack",at=@At("HEAD"),cancellable=true)
    private void oob$attack(CallbackInfoReturnable<Boolean> cir) {
        var mc=(Minecraft)(Object)this;
        if(mc.player==null) return;
        var event=Platform.EVENT_BUS.fire(new InputEvent.InteractionKeyMappingTriggered(true));
        if(event.isCanceled()) {
            if(event.shouldSwing()) mc.player.swing(InteractionHand.MAIN_HAND);
            cir.setReturnValue(false);
        } else if(mc.hitResult==null || mc.hitResult.getType()==HitResult.Type.MISS) {
            Platform.EVENT_BUS.post(new PlayerInteractEvent.LeftClickEmpty(mc.player));
        }
    }

    @Inject(method="startUseItem",at=@At("HEAD"),cancellable=true)
    private void oob$use(CallbackInfo ci) {
        var mc=(Minecraft)(Object)this;
        if(mc.player==null) return;
        var event=Platform.EVENT_BUS.fire(new InputEvent.InteractionKeyMappingTriggered(false));
        if(event.isCanceled()) {
            if(event.shouldSwing()) mc.player.swing(InteractionHand.MAIN_HAND);
            ci.cancel();
        } else if(mc.player.getMainHandItem().isEmpty() &&
                (mc.hitResult==null || mc.hitResult.getType()==HitResult.Type.MISS)) {
            Platform.EVENT_BUS.post(new PlayerInteractEvent.RightClickEmpty(mc.player,InteractionHand.MAIN_HAND));
        }
    }
}

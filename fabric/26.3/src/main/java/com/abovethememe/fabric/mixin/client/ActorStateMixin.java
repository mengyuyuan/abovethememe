package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.client.render.Actors;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class ActorStateMixin {
    @Inject(method="extractRenderState",at=@At("HEAD"))
    private void oob$owner(Entity owner,EntityRenderState state,float partial,CallbackInfo ci) {
        state.setData(Actors.FRAME,new Actors.Frame(owner,partial));
    }
}

package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.Map;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;

@Mixin(EntityRenderDispatcher.class)
abstract class RenderLayersMixin {
    @Shadow private Map<?,? extends EntityRenderer<?>> renderers;
    @Shadow private Map<?,? extends EntityRenderer<?>> playerRenderers;

    @Inject(method="onResourceManagerReload",at=@At("TAIL"))
    private void oob$layers(CallbackInfo ci) {
        Platform.EVENT_BUS.post(new EntityRenderersEvent.AddLayers(renderers,playerRenderers));
    }
}

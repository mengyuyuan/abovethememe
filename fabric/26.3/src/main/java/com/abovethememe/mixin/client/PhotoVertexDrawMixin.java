package com.abovethememe.mixin.client;

import com.abovethememe.photo.FilmCanvas;
import com.abovethememe.photo.FilmDraws;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BufferBuilder.class)
abstract class PhotoVertexDrawMixin implements FilmCanvas.Target {
    @Unique private RenderType above$material;
    @Override public void above$photoMaterial(RenderType type) { above$material=type; }

    @Inject(method="build",at=@At("RETURN"))
    private void above$geometry(CallbackInfoReturnable<MeshData> result) {
        var type=above$material;
        above$material=null;
        var batch=result.getReturnValue();
        if (type==null || batch==null || !FilmDraws.active()) return;
        var state=batch.drawState();
        FilmDraws.pass(type,batch.vertexBuffer(),state.format(),state.primitiveTopology(),state.vertexCount());
    }
}
